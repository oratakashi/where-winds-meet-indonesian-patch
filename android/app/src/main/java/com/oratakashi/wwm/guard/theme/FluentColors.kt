package com.oratakashi.wwm.guard.theme

import androidx.compose.ui.graphics.Color

/** Values from `app/src/fluent/theme.rs`, without Mica. `ThemeTokensTest` compares them. */
data class FluentColors(
    val background: Color,
    /** The page, next to a navigation pane. */
    val layer: Color,
    val foreground: Color,
    val mutedForeground: Color,
    val card: Color,
    val border: Color,
    val control: Color,
    val controlPressed: Color,
    val controlBorder: Color,
    val accent: Color,
    val accentPressed: Color,
    val accentForeground: Color,
    val destructive: Color,
    val destructiveBackground: Color,
    val success: Color,
    val successBackground: Color,
    val warning: Color,
    val warningBackground: Color,
    val info: Color,
    val infoBackground: Color,
)

/** `0xRRGGBBAA`, the way the desktop theme writes it. */
private fun rgba(value: Long) = Color(((value and 0xff) shl 24) or (value shr 8))

val LightColors = FluentColors(
    background = Color(0xfff3f3f3),
    layer = rgba(0xffffff80),
    foreground = Color(0xff1a1a1a),
    mutedForeground = Color(0xff5d5d5d),
    card = Color(0xfffbfbfb),
    border = rgba(0x00000014),
    control = Color(0xffffffff),
    controlPressed = Color(0xfff5f5f5),
    controlBorder = rgba(0x0000001a),
    accent = Color(0xff005fb8),
    accentPressed = Color(0xff3380c7),
    accentForeground = Color(0xffffffff),
    destructive = Color(0xffc42b1c),
    destructiveBackground = Color(0xfffde7e9),
    success = Color(0xff0f7b0f),
    successBackground = Color(0xffdff6dd),
    warning = Color(0xff9d5d00),
    warningBackground = Color(0xfffff4ce),
    info = Color(0xff005fb8),
    infoBackground = rgba(0xf6f6f680),
)

val DarkColors = FluentColors(
    background = Color(0xff202020),
    layer = rgba(0x3a3a3a4c),
    foreground = Color(0xffffffff),
    mutedForeground = rgba(0xffffffc5),
    card = Color(0xff2b2b2b),
    border = rgba(0xffffff14),
    control = rgba(0xffffff0f),
    controlPressed = rgba(0xffffff0a),
    controlBorder = rgba(0xffffff17),
    accent = Color(0xff60cdff),
    accentPressed = Color(0xff56a7cf),
    accentForeground = Color(0xff000000),
    destructive = Color(0xffff99a4),
    destructiveBackground = Color(0xff442726),
    success = Color(0xff6ccb5f),
    successBackground = Color(0xff393d1b),
    warning = Color(0xfffce100),
    warningBackground = Color(0xff433519),
    info = Color(0xff60cdff),
    infoBackground = rgba(0xffffff08),
)
