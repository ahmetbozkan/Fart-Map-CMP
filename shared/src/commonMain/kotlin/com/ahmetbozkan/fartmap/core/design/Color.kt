package com.ahmetbozkan.fartmap.core.design

import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

// Neon Gas, dark only (ADR-0030; planning/design/DesignSpecification.md §3). Mirrored in docs/breakdown/design/kit.css.

internal val FartMapColors = darkColorScheme(
    primary = Color(0xFF7CFF3A),
    onPrimary = Color(0xFF071300),
    primaryContainer = Color(0xFF1E3A12),
    onPrimaryContainer = Color(0xFFC8FFA8),
    inversePrimary = Color(0xFF2E6B14),
    secondary = Color(0xFFE9FF4A),
    onSecondary = Color(0xFF141600),
    secondaryContainer = Color(0xFF33380F),
    onSecondaryContainer = Color(0xFFF4FFB0),
    tertiary = Color(0xFF5BE4FF),
    onTertiary = Color(0xFF002A33),
    tertiaryContainer = Color(0xFF0B3A44),
    onTertiaryContainer = Color(0xFFBFF4FF),
    background = Color(0xFF08090A),
    onBackground = Color(0xFFEAFBE7),
    surface = Color(0xFF121512),
    onSurface = Color(0xFFEAFBE7),
    surfaceVariant = Color(0xFF1B201B),
    onSurfaceVariant = Color(0xFF83977F),
    surfaceTint = Color(0xFF7CFF3A),
    surfaceDim = Color(0xFF08090A),
    surfaceBright = Color(0xFF252B25),
    surfaceContainerLowest = Color(0xFF08090A),
    surfaceContainerLow = Color(0xFF0E110E),
    surfaceContainer = Color(0xFF121512),
    surfaceContainerHigh = Color(0xFF1B201B),
    surfaceContainerHighest = Color(0xFF252B25),
    outline = Color(0xFF3A5A33),
    outlineVariant = Color(0xFF263026),
    error = Color(0xFFFF5C7A),
    onError = Color(0xFF2A0010),
    errorContainer = Color(0xFF4A0F1E),
    onErrorContainer = Color(0xFFFFD0D9),
    inverseSurface = Color(0xFFEAFBE7),
    inverseOnSurface = Color(0xFF121512),
    scrim = Color(0xFF000000),
)

/** Semantic colors outside the Material scheme (DesignSpecification.md §3 "Semantic Colors"). */
@Immutable
data class SemanticColors(
    val success: Color,
    val onSuccess: Color,
    val warning: Color,
    val onWarning: Color,
    val info: Color,
    val onInfo: Color,
    val neutral: Color,
    val onNeutral: Color,
    /** "Fart Map Official" landmark markers: the gold ring, glow and OFFICIAL tag (explore-map decision 12). */
    val official: Color,
    val onOfficial: Color,
    /** The all-access supporter badge (ADR-0028; fart-detail decision 15): gold outline, so it never reads as OFFICIAL. */
    val supporter: Color,
)

internal val NeonSemanticColors = SemanticColors(
    success = Color(0xFF7CFF3A),
    onSuccess = Color(0xFF071300),
    warning = Color(0xFFFFA530),
    onWarning = Color(0xFF1F1200),
    info = Color(0xFF5BE4FF),
    onInfo = Color(0xFF002A33),
    neutral = Color(0xFF5E6B5B),
    onNeutral = Color(0xFFEAFBE7),
    official = Color(0xFFFFC83D),
    onOfficial = Color(0xFF1A1300),
    supporter = Color(0xFFFFC83D),
)

/**
 * The five-step flavor scale, Fresh → Lethal (DesignSpecification.md §3 "Flavor scale"). Markers, flavor chips and
 * badges use it; a step is never shown by color alone (its label and emoji go with it).
 */
@Immutable
data class FlavorColors(
    val fresh: Color,
    val hmm: Color,
    val stinky: Color,
    val toxic: Color,
    val lethal: Color,
) {
    /** The color of flavor [step], 1 (Fresh) to 5 (Lethal); out-of-range steps clamp to the nearest end. */
    fun forStep(step: Int): Color = when (step.coerceIn(1, FLAVOR_STEPS)) {
        1 -> fresh
        2 -> hmm
        3 -> stinky
        4 -> toxic
        else -> lethal
    }

    companion object {
        const val FLAVOR_STEPS = 5
    }
}

internal val NeonFlavorColors = FlavorColors(
    fresh = Color(0xFF5BE4FF),
    hmm = Color(0xFF7CFF3A),
    stinky = Color(0xFFE9FF4A),
    toxic = Color(0xFFFFA530),
    lethal = Color(0xFFFF3B6B),
)
