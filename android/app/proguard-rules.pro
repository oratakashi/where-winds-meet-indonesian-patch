# R8 for release builds: it removes unused code and resources. Names are kept, because the source
# is public (renaming hides nothing), crash reports name the real classes, and WorkManager and Koin
# find a worker by the class name an older version saved. Line numbers are still rewritten: decode
# them with `retrace` and the mapping.txt that android-ci uploads.
-dontobfuscate

# ADB pairing and TLS. These run only against a real device, so no test would catch a class that R8
# removed: keep them whole. libadb and Conscrypt find each other by reflection; spake2 is JNI.
# (conscrypt-android brings the same rule for org.conscrypt itself.)
-keep class org.conscrypt.** { *; }
-keep class io.github.muntashirakon.** { *; }
-keep class org.bouncycastle.** { *; }

# Referenced only by code that cannot run here: Conscrypt's adapters for the platform classes of
# old Android, and BouncyCastle's LDAP certificate stores (Android has no javax.naming).
-dontwarn com.android.org.conscrypt.SSLParametersImpl
-dontwarn org.apache.harmony.xnet.provider.jsse.SSLParametersImpl
-dontwarn javax.naming.**
