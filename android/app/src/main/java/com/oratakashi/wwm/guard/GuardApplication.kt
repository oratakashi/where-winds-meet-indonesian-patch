package com.oratakashi.wwm.guard

import android.app.Application
import com.oratakashi.wwm.guard.background.InstallCheckWorker
import com.oratakashi.wwm.guard.di.appModules
import kotlin.concurrent.thread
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
        // Opens a database, which the first frame should not wait for.
        thread { InstallCheckWorker.schedule(this) }
    }
}
