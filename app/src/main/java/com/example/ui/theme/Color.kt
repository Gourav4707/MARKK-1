package com.example.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color

@Immutable
data class FridayPalette(
    val isDark: Boolean,
    val voidNavy: Color,
    val deepSpace: Color,
    val bgBottomStop: Color,
    val panelSurface: Color,
    val panelElevated: Color,
    val panelGlass: Color,
    val hairlineSlate: Color,
    val steelBlue: Color,
    val steelDim: Color,
    val electricCyan: Color,
    val cyanGlow: Color,
    val cyanDim: Color,
    val iceBlue: Color,
    val frostText: Color,
    val mutedBlueGrey: Color,
    val dimLabel: Color,
    val verifiedEmerald: Color,
    val amberWarning: Color,
    val crimsonDenied: Color,
    val cobaltInfo: Color,
    val offlineSlate: Color,
    val gridMinorAlpha: Float,
    val gridMajorAlpha: Float
)

/**
 * Luminous Stark Laboratory Light Palette (Alabaster, Pure White Glass, Electric Azure Cyan)
 */
val LightFridayPalette = FridayPalette(
    isDark = false,
    voidNavy = Color(0xFFF3F6FA),
    deepSpace = Color(0xFFE5EDF6),
    bgBottomStop = Color(0xFFE8F0F8),
    panelSurface = Color(0xFFFFFFFF),
    panelElevated = Color(0xFFEDF3FB),
    panelGlass = Color(0xF7FFFFFF),
    hairlineSlate = Color(0xFFCBD8E6),
    steelBlue = Color(0xFF3B526A),
    steelDim = Color(0xFFE1EAF3),
    electricCyan = Color(0xFF007AEB),
    cyanGlow = Color(0xFF0EA5E9),
    cyanDim = Color(0xFFBAE6FD),
    iceBlue = Color(0xFF026AA2),
    frostText = Color(0xFF0F172A),
    mutedBlueGrey = Color(0xFF475569),
    dimLabel = Color(0xFF64748B),
    verifiedEmerald = Color(0xFF059669),
    amberWarning = Color(0xFFD97706),
    crimsonDenied = Color(0xFFDC2626),
    cobaltInfo = Color(0xFF2563EB),
    offlineSlate = Color(0xFF64748B),
    gridMinorAlpha = 0.55f,
    gridMajorAlpha = 0.60f
)

/**
 * Restrained Midnight-Navy Stark Aerospace Tactical Palette
 */
val DarkFridayPalette = FridayPalette(
    isDark = true,
    voidNavy = Color(0xFF030710),
    deepSpace = Color(0xFF060E1B),
    bgBottomStop = Color(0xFF02050B),
    panelSurface = Color(0xFF081322),
    panelElevated = Color(0xFF0D1B2E),
    panelGlass = Color(0xD907111F),
    hairlineSlate = Color(0xFF1A314C),
    steelBlue = Color(0xFF3A5D82),
    steelDim = Color(0xFF14253B),
    electricCyan = Color(0xFF4CE4FF),
    cyanGlow = Color(0xFF91F0FF),
    cyanDim = Color(0xFF166F85),
    iceBlue = Color(0xFFBCEFFF),
    frostText = Color(0xFFE2F1F8),
    mutedBlueGrey = Color(0xFF7B98B5),
    dimLabel = Color(0xFF4B647E),
    verifiedEmerald = Color(0xFF1AD98E),
    amberWarning = Color(0xFFFFB020),
    crimsonDenied = Color(0xFFFF3D47),
    cobaltInfo = Color(0xFF49B6FF),
    offlineSlate = Color(0xFF536B82),
    gridMinorAlpha = 0.34f,
    gridMajorAlpha = 0.30f
)

internal var activeFridayPalette by mutableStateOf(LightFridayPalette)

// Dynamic snapshot-backed tokens: any Composable reading these recomposes immediately on theme change
val VoidNavy: Color get() = activeFridayPalette.voidNavy
val DeepSpace: Color get() = activeFridayPalette.deepSpace
val BgBottomStop: Color get() = activeFridayPalette.bgBottomStop
val PanelSurface: Color get() = activeFridayPalette.panelSurface
val PanelElevated: Color get() = activeFridayPalette.panelElevated
val PanelGlass: Color get() = activeFridayPalette.panelGlass
val HairlineSlate: Color get() = activeFridayPalette.hairlineSlate
val SteelBlue: Color get() = activeFridayPalette.steelBlue
val SteelDim: Color get() = activeFridayPalette.steelDim

val ElectricCyan: Color get() = activeFridayPalette.electricCyan
val CyanGlow: Color get() = activeFridayPalette.cyanGlow
val CyanDim: Color get() = activeFridayPalette.cyanDim
val IceBlue: Color get() = activeFridayPalette.iceBlue
val FrostText: Color get() = activeFridayPalette.frostText
val MutedBlueGrey: Color get() = activeFridayPalette.mutedBlueGrey
val DimLabel: Color get() = activeFridayPalette.dimLabel

val VerifiedEmerald: Color get() = activeFridayPalette.verifiedEmerald
val AmberWarning: Color get() = activeFridayPalette.amberWarning
val CrimsonDenied: Color get() = activeFridayPalette.crimsonDenied
val CobaltInfo: Color get() = activeFridayPalette.cobaltInfo
val OfflineSlate: Color get() = activeFridayPalette.offlineSlate

val GridMinorAlpha: Float get() = activeFridayPalette.gridMinorAlpha
val GridMajorAlpha: Float get() = activeFridayPalette.gridMajorAlpha

// Comic Avatar Holographic Tokens (Matching FRIDAY's authentic comic glow)
val HologramRuby = Color(0xFFE11D48)
val HologramGold = Color(0xFFF59E0B)
val HologramCoral = Color(0xFFFF2A6D)
val ButtonOnAccent = Color(0xFFFFFFFF)
