package com.oratakashi.wwm.guard.presentation

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.ui.NavDisplay
import com.oratakashi.wwm.guard.R
import com.oratakashi.wwm.guard.presentation.navigation.LocalNavigator
import com.oratakashi.wwm.guard.presentation.navigation.Navigator
import com.oratakashi.wwm.guard.presentation.navigation.Route
import com.oratakashi.wwm.guard.presentation.navigation.rememberNavigator
import com.oratakashi.wwm.guard.text.AppLink
import com.oratakashi.wwm.guard.theme.GuardIcons
import com.oratakashi.wwm.guard.theme.GuardTheme
import com.oratakashi.wwm.guard.theme.component.FluentNavigation
import com.oratakashi.wwm.guard.theme.component.NavigationItem
import org.koin.compose.navigation3.koinEntryProvider
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.annotation.KoinExperimentalAPI

class MainActivity : ComponentActivity() {
    /** Where a notification wants to go, until we are there. */
    private var target by mutableStateOf<AppLink.Target?>(null)

    @OptIn(KoinExperimentalAPI::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // After a rotation the old intent was already followed.
        if (savedInstanceState == null) target = AppLink.read(intent)
        setContent {
            GuardTheme {
                Box(Modifier.fillMaxSize().background(GuardTheme.colors.background).safeDrawingPadding()) {
                    // Nothing for the moment it takes to read the setting.
                    val paired by koinViewModel<RootViewModel>().paired.collectAsStateWithLifecycle()
                    val provider: (NavKey) -> NavEntry<NavKey> = koinEntryProvider()
                    when (paired) {
                        null -> {}
                        // Replaces everything, and leaves nothing to go back to.
                        false -> NavDisplay(listOf<NavKey>(Route.Setup), onBack = {}, entryProvider = provider)
                        true -> Pages(provider)
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        AppLink.read(intent)?.let { target = it }
    }

    @Composable
    private fun Pages(provider: (NavKey) -> NavEntry<NavKey>) {
        val state = rememberNavigator()
        val navigator = state.navigator
        LaunchedEffect(target) {
            target?.let { navigator.openEvent(Route.EventDetail(it.incident, it.closeGame)) }
            target = null
        }
        CompositionLocalProvider(LocalNavigator provides navigator) {
            FluentNavigation(stringResource(R.string.app_name), items(navigator)) {
                NavDisplay(entries = state.entries(provider), onBack = navigator::back)
            }
        }
    }

    @Composable
    private fun items(navigator: Navigator) = listOf(
        Triple(R.string.nav_home, GuardIcons.Home, Route.Home),
        Triple(R.string.nav_history, GuardIcons.History, Route.History),
        Triple(R.string.nav_settings, GuardIcons.Settings, Route.Settings),
    ).map { (label, icon, route) ->
        NavigationItem(stringResource(label), icon, Navigator.PAGES[navigator.page] == route) { navigator.select(route) }
    }
}
