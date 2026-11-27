package com.voiceagent.minichat.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** Accent colors used by the orb, waveform and Siri-style glow (same in light and dark). */
object Palette {
    val Violet = Color(0xFFBF5AF2)
    val Indigo = Color(0xFF5E5CE6)
    val Cyan = Color(0xFF64D2FF)
    val Pink = Color(0xFFFF375F)
    val Lilac = Color(0xFFC4B5FD)
    val Night = Color(0xFF000000)
}

/** iOS system colors, light and dark. */
@Immutable
data class Ios(
    val dark: Boolean,
    val background: Color,
    val bar: Color,               // translucent navigation / input bar
    val hairline: Color,
    val label: Color,
    val secondaryLabel: Color,
    val tertiaryLabel: Color,
    val blue: Color,
    val green: Color,
    val red: Color,
    val bubbleBot: Color,
    val field: Color,
    val fieldBorder: Color,
    val fill: Color,              // gray capsules (suggestion chips, round buttons)
    val groupedBackground: Color, // settings sheet page
    val groupedRow: Color,        // settings rows
    val switchOff: Color,
)

private val LightIos = Ios(
    dark = false,
    background = Color(0xFFFFFFFF),
    bar = Color(0xEBF9F9F9),
    hairline = Color(0x4D3C3C43),
    label = Color(0xFF000000),
    secondaryLabel = Color(0x993C3C43),
    tertiaryLabel = Color(0x4D3C3C43),
    blue = Color(0xFF007AFF),
    green = Color(0xFF34C759),
    red = Color(0xFFFF3B30),
    bubbleBot = Color(0xFFE9E9EB),
    field = Color(0xFFFFFFFF),
    fieldBorder = Color(0xFFC6C6C8),
    fill = Color(0x1F767680),
    groupedBackground = Color(0xFFF2F2F7),
    groupedRow = Color(0xFFFFFFFF),
    switchOff = Color(0xFFE9E9EA),
)

private val DarkIos = Ios(
    dark = true,
    background = Color(0xFF000000),
    bar = Color(0xEB161618),
    hairline = Color(0x99545458),
    label = Color(0xFFFFFFFF),
    secondaryLabel = Color(0x99EBEBF5),
    tertiaryLabel = Color(0x4DEBEBF5),
    blue = Color(0xFF0A84FF),
    green = Color(0xFF30D158),
    red = Color(0xFFFF453A),
    bubbleBot = Color(0xFF262629),
    field = Color(0xFF1C1C1E),
    fieldBorder = Color(0xFF3A3A3C),
    fill = Color(0x3D767680),
    groupedBackground = Color(0xFF1C1C1E),
    groupedRow = Color(0xFF2C2C2E),
    switchOff = Color(0xFF39393D),
)

val LocalIos = staticCompositionLocalOf { LightIos }

@Composable
fun MiniTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val ios = if (dark) DarkIos else LightIos
    CompositionLocalProvider(LocalIos provides ios) {
        MaterialTheme(
            colorScheme = if (dark) darkColorScheme(primary = ios.blue, background = ios.background, surface = ios.background)
            else lightColorScheme(primary = ios.blue, background = ios.background, surface = ios.background),
            content = content,
        )
    }
}
