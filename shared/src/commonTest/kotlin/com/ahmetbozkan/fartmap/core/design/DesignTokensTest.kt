package com.ahmetbozkan.fartmap.core.design

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.intl.LocaleList
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DesignTokensTest {

    private fun contrast(a: Color, b: Color): Float {
        val (hi, lo) = listOf(a.luminance(), b.luminance()).sortedDescending()
        return (hi + 0.05f) / (lo + 0.05f)
    }

    private fun assertReadable(name: String, fg: Color, bg: Color) {
        val ratio = contrast(fg, bg)
        assertTrue(ratio >= MIN_TEXT_CONTRAST, "$name contrast $ratio < $MIN_TEXT_CONTRAST (DesignSpecification §13)")
    }

    @Test
    fun textRolesMeetContrastMinimum() = with(FartMapColors) {
        assertReadable("onBackground/background", onBackground, background)
        assertReadable("onSurface/surface", onSurface, surface)
        assertReadable("onSurface/surfaceContainerHighest", onSurface, surfaceContainerHighest)
        assertReadable("onSurfaceVariant/surface", onSurfaceVariant, surface)
        assertReadable("onPrimary/primary", onPrimary, primary)
        assertReadable("onSecondary/secondary", onSecondary, secondary)
        assertReadable("onTertiary/tertiary", onTertiary, tertiary)
        assertReadable("onError/error", onError, error)
        assertReadable("primary/background", primary, background)
        assertReadable("inverseOnSurface/inverseSurface", inverseOnSurface, inverseSurface)
    }

    @Test
    fun everyFlavorIsReadableOnSurface() {
        (1..FlavorColors.FLAVOR_STEPS).forEach { step ->
            assertReadable("flavor $step/surface", NeonFlavorColors.forStep(step), FartMapColors.surface)
        }
    }

    @Test
    fun flavorScaleHasFiveDistinctStepsAndClamps() {
        val steps = (1..FlavorColors.FLAVOR_STEPS).map(NeonFlavorColors::forStep)
        assertEquals(FlavorColors.FLAVOR_STEPS, steps.toSet().size)
        assertEquals(NeonFlavorColors.fresh, NeonFlavorColors.forStep(0))
        assertEquals(NeonFlavorColors.lethal, NeonFlavorColors.forStep(9))
    }

    @Test
    fun displayCapsUppercases() {
        assertEquals("FART NOW!", displayCaps("Fart now!", LocaleList("en")))
    }

    @Test
    fun displayCapsFollowsTurkishCasing() {
        assertEquals("İZ", displayCaps("iz", LocaleList("tr")))
    }

    private companion object {
        const val MIN_TEXT_CONTRAST = 4.5f
    }
}
