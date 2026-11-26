package com.ngstudio.crowdrush.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import com.ngstudio.crowdrush.R

/**
 * Dark "night ops" palette: deep navy surfaces, gold as the hero accent (the player team colour),
 * violet reserved for the enemy faction, cyan for info.
 */
object GC {
    // ---- surfaces (darkest → lightest)
    val Night = Color(0xFF060912)
    val Deep = Color(0xFF0C1122)
    val Panel = Color(0xFF141A2E)
    val PanelHi = Color(0xFF1D2541)
    val Line = Color(0xFF2B3557)
    val LineHi = Color(0xFF3D4A78)

    // ---- legacy names kept for icons / ribbons (now indigo, not lavender)
    val Purple = Color(0xFF3B3486)
    val PurpleMid = Color(0xFF232B4A)
    val Violet = Color(0xFF8B3BFF)
    val Lilac = Color(0xFFA3AED0)        // secondary text
    val Muted = Color(0xFF6C7799)        // tertiary text

    // ---- accents
    val Mint = Color(0xFF2EE6C8)
    val MintLight = Color(0xFFB8FFF3)
    val Cyan = Color(0xFF2EE6FF)
    val Pink = Color(0xFFFF4FA3)
    val PinkLight = Color(0xFFFF8CC6)
    val Gold = Color(0xFFFFC21A)
    val GoldDeep = Color(0xFFFF9500)
    val Lime = Color(0xFF7CF25B)
    val Green = Color(0xFF27B84A)
    val Sky = Color(0xFF2EC8FF)
    val Blue = Color(0xFF1E6FE0)
    val Red = Color(0xFFFF4B5C)
    val RedDeep = Color(0xFFC81E3A)
    val Coral = Color(0xFFFF6B4A)
    val Foe = Color(0xFF8B3BFF)
    val FoeGlow = Color(0xFFFF4FD8)

    val Ink = Color(0xFF04060C)
    val Cream = Color(0xFFE8ECF8)
    val CreamDeep = Color(0xFFC9D0E6)
    val White = Color.White
    val Shadow = Color(0x66000000)
}

@OptIn(ExperimentalTextApi::class)
object GF {
    val Display = FontFamily(Font(R.font.lilita_one))
    val Body = FontFamily(
        Font(R.font.fredoka, FontWeight.Medium, variationSettings = FontVariation.Settings(FontVariation.weight(500))),
        Font(R.font.fredoka, FontWeight.SemiBold, variationSettings = FontVariation.Settings(FontVariation.weight(600))),
        Font(R.font.fredoka, FontWeight.Bold, variationSettings = FontVariation.Settings(FontVariation.weight(700))),
    )
}
