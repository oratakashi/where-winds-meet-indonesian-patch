package com.oratakashi.wwm.guard.presentation.navigation

import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.navigation3.runtime.NavKey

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

val LocalNavigator = staticCompositionLocalOf<Navigator> { error("no navigator") }
