package com.ahmetbozkan.fartmap.core.design.components

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ComponentMathTest {
    @Test
    fun `the counter goes over only past the limit`() {
        assertFalse(ComponentMath.isOverLimit(280, 280))
        assertTrue(ComponentMath.isOverLimit(281, 280))
        assertFalse(ComponentMath.isOverLimit(10_000, null), "no limit, never over")
    }

    @Test
    fun `positions are one-based and clamped`() {
        assertEquals(1, ComponentMath.position(0, 3))
        assertEquals(3, ComponentMath.position(2, 3))
        assertEquals(3, ComponentMath.position(9, 3))
        assertEquals(1, ComponentMath.position(-1, 3))
        assertEquals(1, ComponentMath.position(0, 0))
    }

    @Test
    fun `flavor steps clamp to one through five`() {
        assertEquals(1, ComponentMath.flavorStep(0))
        assertEquals(3, ComponentMath.flavorStep(3))
        assertEquals(5, ComponentMath.flavorStep(42))
        assertEquals("🧀", flavorEmoji(3))
        assertEquals("💀", flavorEmoji(99))
    }

    @Test
    fun `the meter lights bars from the intensity`() {
        assertEquals(0, ComponentMath.litBars(0))
        assertEquals(1, ComponentMath.litBars(1), "any intensity shows at least one bar")
        assertEquals(8, ComponentMath.litBars(75))
        assertEquals(8, ComponentMath.litBars(80))
        assertEquals(10, ComponentMath.litBars(100))
        assertEquals(10, ComponentMath.litBars(250))
    }

    @Test
    fun `played waveform bars follow progress`() {
        assertEquals(0, ComponentMath.playedBars(0f, 30))
        assertEquals(10, ComponentMath.playedBars(0.34f, 30))
        assertEquals(30, ComponentMath.playedBars(1f, 30))
        assertEquals(30, ComponentMath.playedBars(2f, 30))
        assertEquals(0, ComponentMath.playedBars(-1f, 30))
    }
}
