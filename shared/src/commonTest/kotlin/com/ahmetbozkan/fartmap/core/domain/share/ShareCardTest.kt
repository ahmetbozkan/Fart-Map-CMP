package com.ahmetbozkan.fartmap.core.domain.share

import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ShareCardTest {

    // 2026-12-19T23:30:00Z
    private val lateEveningUtc = 1_797_723_000_000L

    private fun card(
        description: String? = "Elevator.",
        streak: Int = 3,
        intensity: Double = 0.72,
        flavor: Int = 4,
        timeZone: TimeZone = TimeZone.UTC,
    ) = ShareCardContent.of(
        avatarId = "avatar_free_bean",
        flavorStep = flavor,
        intensity = intensity,
        description = description,
        displayName = "GassyRaccoon",
        streakDays = streak,
        loggedAtEpochMs = lateEveningUtc,
        timeZone = timeZone,
    )

    @Test
    fun `blank or missing caption falls back to the no-words line`() {
        assertNull(card(description = null).caption)
        assertNull(card(description = "   ").caption)
        assertEquals("Elevator.", card(description = "  Elevator.  ").caption)
    }

    @Test
    fun `streak shows from two days`() {
        assertFalse(card(streak = 0).showStreak)
        assertFalse(card(streak = 1).showStreak)
        assertTrue(card(streak = 2).showStreak)
        assertEquals(0, card(streak = -4).streakDays)
    }

    @Test
    fun `day is the local date in the given zone and never finer`() {
        assertEquals(LocalDate(2026, 12, 19), card().day)
        assertEquals(LocalDate(2026, 12, 20), card(timeZone = TimeZone.of("Europe/Berlin")).day)
    }

    @Test
    fun `intensity and flavor are clamped into range`() {
        assertEquals(72, card().intensityPercent)
        assertEquals(100, card(intensity = 1.4).intensityPercent)
        assertEquals(0, card(intensity = -0.2).intensityPercent)
        assertEquals(5, card(flavor = 9).flavorStep)
        assertEquals(1, card(flavor = 0).flavorStep)
    }

    @Test
    fun `share text has the lead then each store link on its own line`() {
        val withBoth = ShareText.build("Just dropped a Rattler", StoreLinks.appStoreUrl("123"))
        assertEquals(
            "Just dropped a Rattler\nhttps://apps.apple.com/app/id123\n${StoreLinks.PLAY_STORE_URL}",
            withBoth,
        )
        val playOnly = ShareText.build("Just dropped a Rattler", StoreLinks.appStoreUrl(null))
        assertEquals("Just dropped a Rattler\n${StoreLinks.PLAY_STORE_URL}", playOnly)
    }

    @Test
    fun `play link points at the prod package`() {
        assertTrue(StoreLinks.PLAY_STORE_URL.endsWith("id=com.ahmetbozkan.fartmap"))
    }

    @Test
    fun `targets are bucketed and never raw`() {
        assertEquals(ShareTarget.INSTAGRAM, ShareTarget.fromIdentifier("com.instagram.android"))
        assertEquals(ShareTarget.INSTAGRAM, ShareTarget.fromIdentifier("com.burbn.instagram.shareextension"))
        assertEquals(ShareTarget.TIKTOK, ShareTarget.fromIdentifier("com.zhiliaoapp.musically"))
        assertEquals(ShareTarget.TIKTOK, ShareTarget.fromIdentifier("com.ss.android.ugc.trill"))
        assertEquals(ShareTarget.SNAPCHAT, ShareTarget.fromIdentifier("com.snapchat.android"))
        assertEquals(ShareTarget.WHATSAPP, ShareTarget.fromIdentifier("net.whatsapp.WhatsApp.ShareExtension"))
        assertEquals(ShareTarget.MESSAGES, ShareTarget.fromIdentifier("com.google.android.apps.messaging"))
        assertEquals(ShareTarget.MESSAGES, ShareTarget.fromIdentifier("com.apple.UIKit.activity.Message"))
        assertEquals(ShareTarget.OTHER, ShareTarget.fromIdentifier("com.apple.UIKit.activity.SaveToCameraRoll"))
        assertEquals(ShareTarget.OTHER, ShareTarget.fromIdentifier(null))
    }
}
