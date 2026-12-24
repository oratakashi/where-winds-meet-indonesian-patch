package com.oratakashi.wwm.guard.presentation.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.viewmodel.navigation3.rememberViewModelStoreNavEntryDecorator
import androidx.navigation3.runtime.NavEntry
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.rememberDecoratedNavEntries
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.runtime.rememberSaveableStateHolderNavEntryDecorator

/** Each page of the menu keeps its own back stack; back leads to Home before it leaves the app. */
class Navigator(private val stacks: List<MutableList<NavKey>>, page: MutableState<Int>) {
    var page by page
        private set

    val current: NavKey get() = stacks[page].last()

    /** The stacks on screen, bottom first. Home is always below the others. */
    val visible: List<Int> get() = if (page == HOME) listOf(HOME) else listOf(HOME, page)

    fun select(route: Route) {
        val to = PAGES.indexOf(route)
        // Selected again: back to where the page begins.
        if (to == page) stacks[to].removeAfterFirst()
        page = to
    }

    fun open(route: Route) {
        if (current != route) stacks[page].add(route)
    }

    /** From a notification: the event on top of Home, wherever the user was. */
    fun openEvent(route: Route.EventDetail) {
        page = HOME
        stacks[HOME].removeAfterFirst()
        stacks[HOME].add(route)
    }

    fun back() {
        if (stacks[page].size > 1) stacks[page].removeAt(stacks[page].lastIndex) else page = HOME
    }

    private fun MutableList<NavKey>.removeAfterFirst() {
        while (size > 1) removeAt(lastIndex)
    }

    companion object {
        val PAGES = listOf<Route>(Route.Home, Route.History, Route.Settings)
        private const val HOME = 0
    }
}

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

val LocalNavigator = staticCompositionLocalOf<Navigator> { error("no navigator") }
