package com.oratakashi.wwm.guard.theme

import androidx.compose.animation.core.CubicBezierEasing

/** Fluent 2 motion tokens: `durationFast`, `durationGentle`, `durationSlower` and their curves. */
object Motion {
    /** A press, or something leaving. */
    const val FAST = 150

    /** Something appears. */
    const val NORMAL = 250

    /** A way across the picture. */
    const val SLOW = 400

    /** `curveDecelerateMax` */
    val Enter = CubicBezierEasing(0.1f, 0.9f, 0.2f, 1f)

    /** `curveAccelerateMax` */
    val Exit = CubicBezierEasing(0.9f, 0.1f, 1f, 0.2f)

    /** `curveEasyEase` */
    val Move = CubicBezierEasing(0.33f, 0f, 0.67f, 1f)
}
