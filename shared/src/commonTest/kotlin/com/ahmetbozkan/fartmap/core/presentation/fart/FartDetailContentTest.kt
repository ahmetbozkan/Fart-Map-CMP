package com.ahmetbozkan.fartmap.core.presentation.fart

import com.ahmetbozkan.fartmap.core.domain.fart.HiddenReason
import com.ahmetbozkan.fartmap.core.domain.fart.MapFart
import com.ahmetbozkan.fartmap.core.domain.location.DeviceLocation
import com.ahmetbozkan.fartmap.core.domain.visibility.VisibilityMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FartDetailContentTest {
    private val now = 1_764_000_000_000L

    private fun fart(
        author: String = "other",
        ageMs: Long = 2 * HOUR_MS,
        description: String? = "Bean soup, again.",
        intensity: Double = 0.7,
    ) = MapFart(
        id = "f1",
        authorUid = author,
        lat = 41.0123,
        lng = 28.9876,
        flavorLevel = 4,
        timestampEpochMs = now - ageMs,
        visibility = VisibilityMode.PUBLIC,
        description = description,
        intensity = intensity,
    )

    /** fart-detail screen decision 4: Whisper < 20 ≤ Toot < 40 ≤ Rumble < 60 ≤ Rattler < 80 ≤ Window-shaker. */
    @Test
    fun intensityWordsStartAtEveryTwentyPercent() {
        val cases = mapOf(
            0 to IntensityWord.WHISPER, 19 to IntensityWord.WHISPER, 20 to IntensityWord.TOOT,
            39 to IntensityWord.TOOT, 40 to IntensityWord.RUMBLE, 60 to IntensityWord.RATTLER,
            79 to IntensityWord.RATTLER, 80 to IntensityWord.WINDOW_SHAKER, 100 to IntensityWord.WINDOW_SHAKER,
        )
        cases.forEach { (percent, word) -> assertEquals(word, IntensityWord.of(percent), "at $percent %") }
        assertEquals(IntensityWord.RATTLER, fart(intensity = 0.72).toDetailContent("me", now).intensityWord)
    }

    /** The hidden banner is the author's only (decision 9); the sound card gets the id only when it can play. */
    @Test
    fun hiddenOnlyOnOwnFartsAndSoundIdOnlyWhenPlayable() {
        assertTrue(fart(author = "me").copy(isHidden = true).toDetailContent("me", now).isHidden)
        assertFalse(fart(author = "other").copy(isHidden = true).toDetailContent("me", now).isHidden)
        val filtered = fart(author = "me").copy(isHidden = true, hiddenReason = HiddenReason.BANNED_TERM)
        assertTrue(filtered.toDetailContent("me", now).hiddenByFilter)
        assertFalse(filtered.toDetailContent("me", now).canAppeal)
        assertTrue(fart(author = "me").copy(isHidden = true).toDetailContent("me", now).canAppeal)
        assertFalse(fart(author = "other").copy(isHidden = true).toDetailContent("me", now).canAppeal)
        assertFalse(fart(author = "me").toDetailContent("me", now).canAppeal)
        assertFalse(filtered.copy(hiddenReason = HiddenReason.OTHER).toDetailContent("me", now).hiddenByFilter)
        assertEquals(
            "sound_free_squeak",
            fart().copy(soundId = "sound_free_squeak").toDetailContent("me", now).soundId,
        )
        assertNull(fart().copy(soundId = "sound_paid_tuba").toDetailContent("me", now).soundId)
    }

    @Test
    fun ownershipComesFromTheUid() {
        assertTrue(fart(author = "me").toDetailContent("me", now).isOwn)
        assertFalse(fart(author = "other").toDetailContent("me", now).isOwn)
        assertFalse(fart(author = "other").toDetailContent(null, now).isOwn)
    }

    @Test
    fun thePlayControlShowsOnlyForABundledSound() {
        assertTrue(fart().copy(soundId = "sound_free_squeak").toDetailContent("me", now).hasSound)
        assertFalse(fart().copy(soundId = "sound_paid_tuba").toDetailContent("me", now).hasSound)
        assertFalse(fart().copy(soundId = null).toDetailContent("me", now).hasSound)
    }

    @Test
    fun otherPeoplesRecentFartsNeverShowFinerThanAnHour() {
        val recent = fart(author = "other", ageMs = 12 * MINUTE_MS).toDetailContent("me", now)

        assertTrue(recent.ageUnderHour)
    }

    @Test
    fun ownRecentFartsKeepTheirExactAge() {
        val own = fart(author = "me", ageMs = 12 * MINUTE_MS).toDetailContent("me", now)

        assertFalse(own.ageUnderHour)
    }

    @Test
    fun anHourOrMoreIsNotCollapsed() {
        assertFalse(fart(author = "other", ageMs = HOUR_MS).toDetailContent("me", now).ageUnderHour)
    }

    @Test
    fun intensityIsAPercentClampedToTheRange() {
        assertEquals(70, fart(intensity = 0.7).toDetailContent("me", now).intensityPercent)
        assertEquals(100, fart(intensity = 1.5).toDetailContent("me", now).intensityPercent)
        assertEquals(0, fart(intensity = -0.2).toDetailContent("me", now).intensityPercent)
    }

    @Test
    fun aBlankDescriptionReadsAsNoWords() {
        assertNull(fart(description = "   ").toDetailContent("me", now).description)
        assertNull(fart(description = null).toDetailContent("me", now).description)
        assertEquals("Bean soup, again.", fart().toDetailContent("me", now).description)
    }

    @Test
    fun theContentCarriesNoCoordinates() {
        val text = fart().toDetailContent("me", now).toString()

        assertFalse(text.contains("41.0123"), "no latitude in the sheet's content")
        assertFalse(text.contains("28.9876"), "no longitude in the sheet's content")
    }

    @Test
    fun distanceIsKnownOnlyWithTheUsersOwnFix() {
        assertNull(fart().toDetailContent("me", now).distance)
        val near = DeviceLocation(41.0123, 28.9876)
        assertEquals(DistanceBucket.UnderOneKm, fart().toDetailContent("me", now, near).distance)
        val far = DeviceLocation(41.0123, 29.0476) // ~5 km east
        assertEquals(DistanceBucket.Km(5), fart().toDetailContent("me", now, far).distance)
    }

    @Test
    fun officialAndAvatarComeFromTheFart() {
        val official = fart(author = MapFart.OFFICIAL_AUTHOR_UID).copy(isOfficial = true, avatarId = "avatar_x")
        val content = official.toDetailContent("me", now)
        assertTrue(content.isOfficial)
        assertEquals("avatar_x", content.avatarId)
        assertFalse(fart().toDetailContent("me", now).isOfficial)
    }

    private companion object {
        const val MINUTE_MS = 60_000L
        const val HOUR_MS = 60 * MINUTE_MS
    }
}
