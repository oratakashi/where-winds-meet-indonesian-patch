package com.oratakashi.wwm.guard.presentation.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.rememberDecoratedNavEntries
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator

class NavigatorState(val navigator: Navigator, private val stacks: List<List<NavKey>>) {
    @Composable
    fun entries(provider: (NavKey) -> NavEntry<NavKey>): List<NavEntry<NavKey>> {
        // Also the hidden ones, or their pages would forget everything.
        val all = stacks.map { stack ->
            rememberDecoratedNavEntries(
                backStack = stack,
                entryDecorators = listOf(
                    rememberSaveableStateHolderNavEntryDecorator(),
                    rememberViewModelStoreNavEntryDecorator(),
                ),
                entryProvider = provider,
            )
        }
        return navigator.visible.flatMap { all[it] }
    }
}

@Composable
fun rememberNavigator(): NavigatorState {
    val stacks = Navigator.PAGES.map { rememberNavBackStack(it) }
    val page = rememberSaveable { mutableIntStateOf(0) }
    return remember { NavigatorState(Navigator(stacks, page), stacks) }
}
