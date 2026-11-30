package com.jacopo.mygymtracker.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import com.materialkolor.PaletteStyle
import com.materialkolor.material3.dynamicColorScheme

/**
 * The whole palette grown from [seed], as Material Theme Builder makes it.
 * TonalSpot keeps only the seed's hue, so seeds of the same hue give the same palette.
 */
fun seedColorScheme(seed: Color, isDark: Boolean): ColorScheme =
    dynamicColorScheme(seedColor = seed, isDark = isDark, style = PaletteStyle.TonalSpot)
