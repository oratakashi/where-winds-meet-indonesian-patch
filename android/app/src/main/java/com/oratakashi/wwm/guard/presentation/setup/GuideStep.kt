package com.oratakashi.wwm.guard.presentation.setup

import com.oratakashi.wwm.guard.domain.models.DeviceReadiness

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
