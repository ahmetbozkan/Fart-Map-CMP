package com.ahmetbozkan.fartmap.core.design

import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.toUpperCase
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp

// DesignSpecification.md §4, ADR-0030. Three family slots; each is the platform default until the owner picks a
// typeface, and swapping one here restyles every role that uses it.

/** Display slot: Display and Headline roles. Meant for a condensed face; the platform default until one is picked. */
val DisplayFamily: FontFamily = FontFamily.Default

/** Body slot: Title, Body and Label roles. */
val BodyFamily: FontFamily = FontFamily.Default

/** Numeric slot (monospaced digits): streaks, counts, stats, so numbers don't shift as they change. */
val NumericFamily: FontFamily = FontFamily.Monospace

private fun style(family: FontFamily, weight: FontWeight, size: Int, lineHeight: Int, tracking: TextUnit = 0.sp) =
    TextStyle(
        fontFamily = family,
        fontWeight = weight,
        fontSize = size.sp,
        lineHeight = lineHeight.sp,
        letterSpacing = tracking,
    )

internal val FartMapTypography = Typography(
    displayLarge = style(DisplayFamily, FontWeight.Black, 57, 64, (-0.25).sp),
    displayMedium = style(DisplayFamily, FontWeight.Black, 45, 52),
    displaySmall = style(DisplayFamily, FontWeight.ExtraBold, 36, 44),
    headlineLarge = style(DisplayFamily, FontWeight.ExtraBold, 32, 40),
    headlineMedium = style(DisplayFamily, FontWeight.Bold, 28, 36),
    headlineSmall = style(DisplayFamily, FontWeight.Bold, 24, 32),
    titleLarge = style(BodyFamily, FontWeight.Bold, 22, 28),
    titleMedium = style(BodyFamily, FontWeight.SemiBold, 16, 24, 0.15.sp),
    titleSmall = style(BodyFamily, FontWeight.SemiBold, 14, 20, 0.1.sp),
    bodyLarge = style(BodyFamily, FontWeight.Normal, 16, 24, 0.5.sp),
    bodyMedium = style(BodyFamily, FontWeight.Normal, 14, 20, 0.25.sp),
    bodySmall = style(BodyFamily, FontWeight.Normal, 12, 16, 0.4.sp),
    labelLarge = style(BodyFamily, FontWeight.Bold, 14, 20, 0.1.sp),
    labelMedium = style(BodyFamily, FontWeight.SemiBold, 12, 16, 0.5.sp),
    labelSmall = style(BodyFamily, FontWeight.SemiBold, 11, 16, 0.5.sp),
)

/**
 * Uppercases [text] for a short display role (screen title, CTA, badge, stat) with the rules of [locales], so
 * Turkish "i" becomes "İ". Strings stay mixed case in the catalog; only display components call this (ADR-0030).
 */
fun displayCaps(text: String, locales: LocaleList): String = text.toUpperCase(locales)

/** [displayCaps] with the user's current locales. */
@Composable
fun String.displayCaps(): String = displayCaps(this, LocaleList.current)
