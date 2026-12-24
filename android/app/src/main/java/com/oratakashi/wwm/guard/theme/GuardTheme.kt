package com.oratakashi.wwm.guard.theme

import android.content.Context
import android.os.Build
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** WinUI 3 look, the same tokens as the desktop app. No Material. */
object GuardTheme {
    val colors: FluentColors
        @Composable @ReadOnlyComposable get() = LocalColors.current
    val type = FluentType()
}

class FluentType {
    val caption = TextStyle(fontSize = 12.sp, lineHeight = 16.sp)
    val body = TextStyle(fontSize = 14.sp, lineHeight = 20.sp)
    val bodyStrong = body.copy(fontWeight = FontWeight.SemiBold)
    val subtitle = TextStyle(fontSize = 20.sp, lineHeight = 28.sp, fontWeight = FontWeight.SemiBold)
    val title = TextStyle(fontSize = 28.sp, lineHeight = 36.sp, fontWeight = FontWeight.SemiBold)
}

private val LocalColors = staticCompositionLocalOf { LightColors }

@Composable
fun GuardTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val base = if (dark) DarkColors else LightColors
    val colors = systemAccent(LocalContext.current, dark)?.let(base::withAccent) ?: base
    CompositionLocalProvider(
        LocalColors provides colors,
        // Without Material the default is a grey debug overlay that knows no dark theme.
        LocalIndication provides FluentIndication(colors.foreground),
        content = content,
    )
}

/** The accent the user chose for the system, in the shades Windows takes for its own. */
private fun systemAccent(context: Context, dark: Boolean): Color? {
    if (Build.VERSION.SDK_INT < 31) return null
    val id = if (dark) android.R.color.system_accent1_200 else android.R.color.system_accent1_600
    return Color(context.getColor(id))
}

/** With another accent, unless text on it or in it would be hard to read. */
internal fun FluentColors.withAccent(c: Color): FluentColors {
    val readable = listOf(accentForeground, background, card).all { contrast(c, it) >= MIN_CONTRAST }
    return if (readable) copy(accent = c, accentPressed = lerp(c, background, 0.2f)) else this
}

private const val MIN_CONTRAST = 4.5f

internal fun contrast(a: Color, b: Color): Float {
    val (x, y) = a.luminance() to b.luminance()
    return (maxOf(x, y) + 0.05f) / (minOf(x, y) + 0.05f)
}
