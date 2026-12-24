package com.oratakashi.wwm.guard.presentation.setup

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** How far the example on [page] has come. A new one starts from the beginning. */
class SceneState(val page: SetupPage) {
    var taps by mutableIntStateOf(0)
        private set

    /** The page behind the row was opened. */
    var opened by mutableStateOf(false)
        private set

    /** The system asks before it turns the switch on. */
    var asking by mutableStateOf(false)
        private set
    var on by mutableStateOf(false)
        private set
    var codeShown by mutableStateOf(false)
        private set
    var replying by mutableStateOf(false)
        private set
    var typed by mutableStateOf("")
        private set
    var sent by mutableStateOf(false)
        private set

    /** The one thing to tap now, `null` at the end. */
    val hot: Spot?
        get() = when (page) {
            SetupPage.Developer -> Spot.Build.takeIf { taps < TAPS }
            SetupPage.Usb, SetupPage.Wireless -> when {
                on -> null
                asking -> Spot.Allow
                else -> Spot.Toggle
            }
            SetupPage.Pair -> when {
                !opened -> Spot.Wireless
                !codeShown -> Spot.Pair
                !replying -> Spot.Reply
                !sent -> Spot.Send
                else -> null
            }
            SetupPage.Usage -> when {
                !opened -> Spot.App
                !on -> Spot.Toggle
                else -> null
            }
            else -> null
        }

    /** Taps [hot]. */
    fun tap() {
        when (hot) {
            Spot.Build -> taps++
            Spot.App, Spot.Wireless -> opened = true
            Spot.Toggle -> if (page == SetupPage.Usage) on = true else asking = true
            Spot.Allow -> {
                asking = false
                on = true
            }
            Spot.Pair -> codeShown = true
            Spot.Reply -> replying = true
            Spot.Send -> sent = true
            null -> {}
        }
    }

    /** One more digit. Whether the code was already complete. */
    fun typeNext(): Boolean {
        if (typed == CODE) return true
        typed = CODE.take(typed.length + 1)
        return false
    }

    companion object {
        const val TAPS = 7
        const val CODE = "482913"

        /** One picture for all of [page]: right before the tap that matters. */
        fun still(page: SetupPage) = SceneState(page).apply {
            while (hot == Spot.App || hot == Spot.Wireless || hot == Spot.Pair) tap()
        }
    }
}
