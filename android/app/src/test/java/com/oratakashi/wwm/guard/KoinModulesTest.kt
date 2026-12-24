package com.oratakashi.wwm.guard

import android.content.Context
import com.oratakashi.wwm.guard.di.appModules
import org.junit.Test
import org.koin.core.annotation.KoinExperimentalAPI
import org.koin.dsl.module
import org.koin.test.verify.verify

class KoinModulesTest {
    @OptIn(KoinExperimentalAPI::class)
    @Test
    fun everyDependencyIsDeclared() {
        module { includes(appModules) }.verify(
            extraTypes = listOf(
                Context::class,
                // Given in place by the definitions.
                Function0::class, Function1::class, Function2::class, Long::class, String::class,
                kotlinx.coroutines.flow.Flow::class, java.io.File::class, android.net.nsd.NsdManager::class,
                androidx.datastore.core.DataStore::class, kotlin.coroutines.CoroutineContext::class,
                androidx.work.WorkerParameters::class,
            ),
        )
    }
}
