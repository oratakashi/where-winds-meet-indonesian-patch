package com.oratakashi.wwm.guard.presentation.setup

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.oratakashi.wwm.guard.domain.model.DeviceReadiness

enum class GuideStep {
    Developer, Debugging, Code, Reply, Done;

    companion object {
        /** Where the user really is. */
        fun of(device: DeviceReadiness, dialogOpen: Boolean) = when {
            !device.developerOptions -> Developer
            !device.usbDebugging || !device.wirelessDebugging -> Debugging
            !dialogOpen -> Code
            else -> Reply
        }
    }
}

/** What can be tapped in the illustration. */
enum class Spot { Build, Usb, AllowUsb, Wireless, AllowWireless, Pair, Reply, Send }

/** A toy version of the Settings pages one has to go through. Touches nothing real. */
class GuideState {
    var step by mutableStateOf(GuideStep.Developer)
        private set
    var taps by mutableIntStateOf(0)
        private set
    var usb by mutableStateOf(false)
        private set
    var wireless by mutableStateOf(false)
        private set

    /** The system asks before it turns the switch on. */
    var asking by mutableStateOf(false)
        private set
    var codeShown by mutableStateOf(false)
        private set
    var replying by mutableStateOf(false)
        private set
    var typed by mutableStateOf("")
        private set
    var wrong by mutableStateOf(false)
        private set

    /** The one thing to tap now, `null` when this step is done. */
    val hot: Spot?
        get() = when (step) {
            GuideStep.Developer -> Spot.Build.takeIf { taps < TAPS }
            GuideStep.Debugging -> when {
                !usb -> if (asking) Spot.AllowUsb else Spot.Usb
                !wireless -> if (asking) Spot.AllowWireless else Spot.Wireless
                else -> null
            }
            GuideStep.Code -> Spot.Pair.takeIf { !codeShown }
            GuideStep.Reply -> if (replying) Spot.Send else Spot.Reply
            GuideStep.Done -> null
        }

    /** The user saw the end of this step; the next one may come by itself. */
    val finished get() = hot == null && step != GuideStep.Done

    fun go(to: GuideStep) {
        step = to
        taps = 0
        usb = false
        wireless = false
        asking = false
        codeShown = to == GuideStep.Reply
        replying = false
        typed = ""
        wrong = false
    }

    fun next() = GuideStep.entries.getOrNull(step.ordinal + 1)?.let(::go)

    fun back() = GuideStep.entries.getOrNull(step.ordinal - 1)?.let(::go)

    fun tap(spot: Spot) {
        if (spot != hot) return
        when (spot) {
            Spot.Build -> taps++
            Spot.Usb, Spot.Wireless -> asking = true
            Spot.AllowUsb -> {
                asking = false
                usb = true
            }
            Spot.AllowWireless -> {
                asking = false
                wireless = true
            }
            Spot.Pair -> codeShown = true
            Spot.Reply -> replying = true
            Spot.Send -> if (typed == CODE) go(GuideStep.Done) else wrong = true
        }
    }

    fun type(text: String) {
        typed = text.filter { it in '0'..'9' }.take(CODE.length)
        wrong = false
    }

    /** One more digit for the example. Whether the code was already complete. */
    fun typeNext(): Boolean {
        if (typed == CODE) return true
        type(if (CODE.startsWith(typed)) CODE.take(typed.length + 1) else "")
        return false
    }

    companion object {
        const val TAPS = 7
        const val CODE = "482913"
    }
}
