package com.oratakashi.wwm.guard

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.oratakashi.wwm.guard.theme.DarkColors
import com.oratakashi.wwm.guard.theme.FluentColors
import com.oratakashi.wwm.guard.theme.LightColors
import com.oratakashi.wwm.guard.theme.withAccent
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Test

/** The desktop theme is the source of the colours. */
class ThemeTokensTest {
    private val source = File("../../app/src/fluent/theme.rs").readText()

    private fun tokens(block: String): Map<String, Long> =
        Regex("""(\w+): (ca?)\(0x([0-9a-f]+)\)""").findAll(block).associate { m ->
            val (name, kind, hex) = m.destructured
            val v = hex.toLong(16)
            name to if (kind == "c") 0xff000000 or v else ((v and 0xff) shl 24) or (v shr 8)
        }

    private fun check(c: FluentColors, desktop: Map<String, Long>) {
        val pairs = mapOf(
            "background" to c.background, "layer" to c.layer, "foreground" to c.foreground, "muted_fg" to c.mutedForeground,
            "card" to c.card, "border" to c.border, "control" to c.control, "control_pressed" to c.controlPressed,
            "control_border" to c.controlBorder, "accent_fg" to c.accentForeground,
            "destructive" to c.destructive, "destructive_bg" to c.destructiveBackground,
            "success" to c.success, "success_bg" to c.successBackground,
            "warning" to c.warning, "warning_bg" to c.warningBackground,
            "info" to c.info, "info_bg" to c.infoBackground,
        )
        for ((name, color) in pairs) assertEquals(name, desktop.getValue(name).toInt(), color.toArgb())
    }

    @Test
    fun coloursMatchTheDesktop() {
        val body = source.substringAfter("let mut t = if dark {").substringBefore("if mica {")
        val (dark, light) = body.split("} else {").also { assertEquals(2, it.size) }
        check(DarkColors, tokens(dark))
        check(LightColors, tokens(light))
    }

    @Test
    fun anUnreadableSystemAccentIsNotUsed() {
        val blue = Color(0xff00458f)
        assertEquals(blue, LightColors.withAccent(blue).accent)
        assertEquals(LightColors, LightColors.withAccent(Color(0xffffe000)))
        assertEquals(DarkColors, DarkColors.withAccent(blue))
    }

    @Test
    fun fallbackAccentMatchesTheDesktop() {
        fun accents(arm: String) = Regex("""${Regex.escape(arm)} => \(0x(\w+), 0x\w+, 0x(\w+)\)""").find(source)!!
            .destructured.toList().map { Color(0xff000000 or it.toLong(16)) }
        assertEquals(accents("None if dark"), listOf(DarkColors.accent, DarkColors.accentPressed))
        assertEquals(accents("None"), listOf(LightColors.accent, LightColors.accentPressed))
    }
}
