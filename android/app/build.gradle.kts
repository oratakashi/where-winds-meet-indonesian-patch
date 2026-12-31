import javax.inject.Inject
import org.gradle.process.ExecOperations

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

/** Tells the app whether the running daemon is the one it came with. */
val daemonVersion: String = providers
    .fileContents(layout.projectDirectory.file("../../app/crates/guardd/Cargo.toml"))
    .asText.get().lines().first { it.startsWith("version = ") }.split('"')[1]

android {
    namespace = "com.oratakashi.wwm.guard"
    compileSdk = 37

    defaultConfig {
        // The daemon looks the app up under this name (`APP_PACKAGE` in guardd).
        applicationId = "com.oratakashi.wwm.guard"
        minSdk = 24
        // 37 would need ACCESS_LOCAL_NETWORK to find the device's own ADB service.
        targetSdk = 36
        versionCode = 13
        versionName = "0.6.6-beta"
        // The only ABI the daemon is built for.
        ndk { abiFilters += "arm64-v8a" }
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField("String", "DAEMON_VERSION", "\"$daemonVersion\"")
    }

    buildTypes {
        // The emulator of the instrumented tests is x86_64 (`-PtestAbi=x86_64`). The daemon is
        // not built for it, so no other build should carry that ABI.
        debug { providers.gradleProperty("testAbi").orNull?.let { ndk.abiFilters += it } }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    packaging {
        // The daemon is an executable, not a library: Android has to unpack it to a real file
        // that `shell` can run.
        jniLibs.useLegacyPackaging = true
        resources.excludes += setOf("META-INF/versions/**", "META-INF/LICENSE*", "META-INF/NOTICE*", "org/bouncycastle/**")
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    // `Log` does nothing in unit tests.
    testOptions.unitTests.isReturnDefaultValues = true

    // Downloaded and started by Gradle for `api30DebugAndroidTest`: Android 11, the oldest that pairs over ADB.
    testOptions.managedDevices.localDevices.create("api30") {
        device = "Pixel 2"
        apiLevel = 30
        // Not `aosp-atd`: its licence is one the CI runner has not accepted.
        systemImageSource = "aosp"
        // What `-PtestAbi` puts in the APK. AGP 10 would otherwise ask for `arm64-v8a`.
        testedAbi = "x86_64"
    }
}

/** Builds `wwm-guardd` and lays it out as a native library, the only place an APK can carry it. */
abstract class BuildGuardd : DefaultTask() {
    @get:Inject abstract val exec: ExecOperations

    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val sources: ConfigurableFileCollection

    @get:Internal abstract val repo: DirectoryProperty

    @get:OutputDirectory abstract val out: DirectoryProperty

    @TaskAction
    fun build() {
        val root = repo.get().asFile
        // On Windows a plain `sh` may be WSL's: take the one of Git.
        val git = File("C:/Program Files/Git/bin/sh.exe")
        val sh = if (File.separatorChar == '\\' && git.isFile) git.path else "sh"
        exec.exec {
            workingDir = root
            commandLine(sh, "tools/build_guardd.sh", "--release", "--locked")
        }
        root.resolve("app/target/aarch64-linux-android/release/wwm-guardd")
            .copyTo(out.get().file("arm64-v8a/libwwmguardd.so").asFile, overwrite = true)
    }
}

val buildGuardd = tasks.register<BuildGuardd>("buildGuardd") {
    val root = rootDir.parentFile
    repo.set(root)
    sources.from(
        fileTree(root.resolve("app/crates")),
        fileTree(root.resolve("app/locales")),
        fileTree(root.resolve("app/signing")),
        root.resolve("app/Cargo.toml"),
        root.resolve("app/Cargo.lock"),
        root.resolve("tools/build_guardd.sh"),
        root.resolve("rust-toolchain.toml"),
    )
}

androidComponents {
    onVariants { it.sources.jniLibs?.addGeneratedSourceDirectory(buildGuardd, BuildGuardd::out) }
}

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.foundation)
    implementation(libs.compose.ui)
    implementation(libs.androidx.core)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.navigation3)
    implementation(libs.androidx.navigation3.runtime)
    implementation(libs.androidx.navigation3.ui)
    implementation(libs.androidx.work.runtime)

    implementation(platform(libs.koin.bom))
    implementation(libs.koin.android)
    implementation(libs.koin.androidx.workmanager)
    implementation(libs.koin.compose.viewmodel)
    implementation(libs.koin.compose.navigation3)

    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)

    implementation(libs.libadb)
    implementation(libs.conscrypt)
    implementation(libs.bouncycastle)

    testImplementation(libs.junit)
    testImplementation(libs.koin.test)
    testImplementation(libs.kotlinx.coroutines.test)

    androidTestImplementation(libs.junit)
    androidTestImplementation(libs.androidx.test.runner)
}

// Read by ContractTest, ThemeTokensTest and ArchitectureTest, outside the usual inputs.
tasks.withType<Test>().configureEach {
    // The report stays on the CI machine: say in the log which check failed.
    testLogging.exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    inputs.file(rootDir.parentFile.resolve("app/crates/guardd/testdata/contract.json"))
    inputs.file(rootDir.parentFile.resolve("app/src/fluent/theme.rs"))
    inputs.dir("src/main")
}
