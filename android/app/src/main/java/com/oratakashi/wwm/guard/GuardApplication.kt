package com.oratakashi.wwm.guard

import android.app.Application
import com.oratakashi.wwm.guard.background.GuardService
import com.oratakashi.wwm.guard.background.InstallCheckWorker
import com.oratakashi.wwm.guard.di.appModules
import com.oratakashi.wwm.guard.domain.repository.AppInfo
import com.oratakashi.wwm.guard.domain.repository.PairingRepository
import kotlin.concurrent.thread
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.koin.android.ext.android.get
import org.koin.android.ext.koin.androidContext
import org.koin.androidx.workmanager.koin.workManagerFactory
import org.koin.core.context.startKoin

class GuardApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        startKoin {
            androidContext(this@GuardApplication)
            workManagerFactory()
            modules(appModules)
        }
        // Whatever starts the process, a reboot or an update of the app too, brings the guard back.
        if (get<AppInfo>().daemonInApp) {
            get<CoroutineScope>().launch {
                get<PairingRepository>().paired.collect {
                    if (it) GuardService.start(this@GuardApplication) else GuardService.stop(this@GuardApplication)
                }
            }
        }
        // Opens a database, which the first frame should not wait for.
        thread { InstallCheckWorker.schedule(this) }
    }
}
