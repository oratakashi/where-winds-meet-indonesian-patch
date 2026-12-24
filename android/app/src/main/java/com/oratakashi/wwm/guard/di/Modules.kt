package com.oratakashi.wwm.guard.di

import android.content.Context
import android.net.nsd.NsdManager
import androidx.compose.ui.platform.LocalContext
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import com.oratakashi.wwm.guard.background.AndroidGuardNotifier
import com.oratakashi.wwm.guard.background.InstallCheckWorker
import com.oratakashi.wwm.guard.background.PairingService
import com.oratakashi.wwm.guard.data.adb.AdbDaemonLauncher
import com.oratakashi.wwm.guard.data.adb.AdbIdentityStore
import com.oratakashi.wwm.guard.data.adb.AdbPairingRepository
import com.oratakashi.wwm.guard.data.adb.AdbServiceFinder
import com.oratakashi.wwm.guard.data.adb.AdbTransport
import com.oratakashi.wwm.guard.data.adb.LibAdbTransport
import com.oratakashi.wwm.guard.data.daemon.AppKey
import com.oratakashi.wwm.guard.data.daemon.DaemonGuardRepository
import com.oratakashi.wwm.guard.data.daemon.KeystoreAppKey
import com.oratakashi.wwm.guard.data.device.AndroidAppInfo
import com.oratakashi.wwm.guard.data.device.AndroidDeviceState
import com.oratakashi.wwm.guard.data.device.AndroidWirelessDebugging
import com.oratakashi.wwm.guard.data.settings.PreferencesStore
import com.oratakashi.wwm.guard.data.settings.SessionStore
import com.oratakashi.wwm.guard.domain.repository.AppInfo
import com.oratakashi.wwm.guard.domain.repository.DaemonLauncher
import com.oratakashi.wwm.guard.domain.repository.DeviceStateRepository
import com.oratakashi.wwm.guard.domain.repository.GuardNotifier
import com.oratakashi.wwm.guard.domain.repository.GuardRepository
import com.oratakashi.wwm.guard.domain.repository.PairingRepository
import com.oratakashi.wwm.guard.domain.repository.PreferencesRepository
import com.oratakashi.wwm.guard.domain.repository.WirelessDebugging
import com.oratakashi.wwm.guard.domain.usecase.ConnectGuard
import com.oratakashi.wwm.guard.domain.usecase.EnsureDaemonRunning
import com.oratakashi.wwm.guard.domain.usecase.PairDevice
import com.oratakashi.wwm.guard.domain.usecase.ReportStatus
import com.oratakashi.wwm.guard.domain.usecase.SyncDaemon
import com.oratakashi.wwm.guard.domain.usecase.VerifyInstallation
import com.oratakashi.wwm.guard.presentation.RootViewModel
import com.oratakashi.wwm.guard.presentation.event.EventScreen
import com.oratakashi.wwm.guard.presentation.event.EventViewModel
import com.oratakashi.wwm.guard.presentation.history.HistoryScreen
import com.oratakashi.wwm.guard.presentation.history.HistoryViewModel
import com.oratakashi.wwm.guard.presentation.home.HomeScreen
import com.oratakashi.wwm.guard.presentation.home.HomeViewModel
import com.oratakashi.wwm.guard.presentation.navigation.LocalNavigator
import com.oratakashi.wwm.guard.presentation.navigation.Route
import com.oratakashi.wwm.guard.presentation.settings.SettingsScreen
import com.oratakashi.wwm.guard.presentation.settings.SettingsViewModel
import com.oratakashi.wwm.guard.presentation.setup.SetupScreen
import com.oratakashi.wwm.guard.presentation.setup.SetupViewModel
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.koin.android.ext.koin.androidContext
import org.koin.androidx.workmanager.dsl.worker
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.annotation.KoinExperimentalAPI
import org.koin.core.module.dsl.factoryOf
import org.koin.core.module.dsl.singleOf
import org.koin.core.module.dsl.viewModel
import org.koin.core.module.dsl.viewModelOf
import org.koin.core.parameter.parametersOf
import org.koin.dsl.module
import org.koin.dsl.navigation3.navigation

val dataModule = module {
    single { CoroutineScope(SupervisorJob() + Dispatchers.Default) }
    single<DataStore<Preferences>> {
        val context = androidContext()
        PreferenceDataStoreFactory.create { context.preferencesDataStoreFile("session") }
    }
    singleOf(::SessionStore)
    single<PreferencesRepository> { PreferencesStore(get()) }
    single<AppInfo> { AndroidAppInfo(androidContext()) }
    single<WirelessDebugging> {
        AndroidWirelessDebugging(androidContext(), get(), get<AdbServiceFinder>().port(AdbServiceFinder.Service.Connect))
    }
    single<AppKey> { KeystoreAppKey() }
    single { AdbIdentityStore(File(androidContext().noBackupFilesDir, "adb-identity")) }
    single<AdbTransport> { LibAdbTransport(get()) }
    single { AdbServiceFinder(androidContext().getSystemService(Context.NSD_SERVICE) as NsdManager) }
    single<DeviceStateRepository> { AndroidDeviceState(androidContext()) }
    single<GuardRepository> { DaemonGuardRepository(get(), get(), get()) }
    single<PairingRepository> { AdbPairingRepository(get(), get(), get(), get(), get()) }
    single<DaemonLauncher> {
        val context = androidContext()
        AdbDaemonLauncher(
            transport = get(),
            connectPort = get<AdbServiceFinder>().port(AdbServiceFinder.Service.Connect),
            session = get(),
            key = get(),
            binary = "${context.applicationInfo.nativeLibraryDir}/libwwmguardd.so",
            language = { get<AppInfo>().language },
        )
    }
}

val domainModule = module {
    singleOf(::EnsureDaemonRunning)
    singleOf(::ConnectGuard)
    singleOf(::ReportStatus)
    singleOf(::SyncDaemon)
    factoryOf(::PairDevice)
    factoryOf(::VerifyInstallation)
}

@OptIn(KoinExperimentalAPI::class)
val presentationModule = module {
    viewModelOf(::RootViewModel)
    viewModelOf(::SetupViewModel)
    viewModelOf(::HomeViewModel)
    viewModelOf(::HistoryViewModel)
    viewModelOf(::SettingsViewModel)
    viewModel { params -> EventViewModel(params.get(), get(), get()) }
    navigation<Route.Setup> {
        val context = LocalContext.current
        SetupScreen(koinViewModel(), startPairing = { PairingService.start(context) })
    }
    navigation<Route.Home> {
        val navigator = LocalNavigator.current
        HomeScreen(koinViewModel()) { navigator.open(Route.EventDetail(it)) }
    }
    navigation<Route.History> { HistoryScreen(koinViewModel()) }
    navigation<Route.Settings> { SettingsScreen(koinViewModel()) }
    navigation<Route.EventDetail> { route ->
        val navigator = LocalNavigator.current
        EventScreen(koinViewModel { parametersOf(route.incident) }, route.closeGame, navigator::back)
    }
}

val backgroundModule = module {
    single<GuardNotifier> { AndroidGuardNotifier(androidContext()) }
    // Koin hands over the parameters only, not the context.
    worker { params -> InstallCheckWorker(androidContext(), params.get(), get(), get()) }
}

val appModules = listOf(dataModule, domainModule, presentationModule, backgroundModule)
