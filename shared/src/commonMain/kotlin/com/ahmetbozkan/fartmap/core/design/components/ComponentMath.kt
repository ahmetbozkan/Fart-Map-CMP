package com.ahmetbozkan.fartmap.core.design.components

import com.ahmetbozkan.fartmap.core.design.FlavorColors

/** The pure rules behind the components, kept apart so they're unit-tested without a UI. */
internal object ComponentMath {
    /** Bars in an [IntensityMeter]. */
    const val METER_BARS: Int = 10

    /** True when a text field's [length] runs past [maxLength] (no limit when [maxLength] is null). */
    fun isOverLimit(length: Int, maxLength: Int?): Boolean = maxLength != null && length > maxLength

    /** The 1-based "x of n" position of [index] among [count] options, for screen readers. */
    fun position(index: Int, count: Int): Int = (index.coerceIn(0, (count - 1).coerceAtLeast(0))) + 1

    /** A flavor step clamped to 1..5. */
    fun flavorStep(step: Int): Int = step.coerceIn(1, FlavorColors.FLAVOR_STEPS)

    /** Lit bars for an intensity of [percent] (0..100), at least one bar for any non-zero intensity. */
    fun litBars(percent: Int, bars: Int = METER_BARS): Int {
        val p = percent.coerceIn(0, 100)
        if (p == 0) return 0
        return ((p * bars + 99) / 100).coerceIn(1, bars)
    }

    /** Waveform bars already played at [progress] (0..1). */
    fun playedBars(progress: Float, bars: Int): Int = (progress.coerceIn(0f, 1f) * bars).toInt()
}
