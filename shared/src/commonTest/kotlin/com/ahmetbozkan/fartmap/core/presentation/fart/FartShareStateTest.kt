package com.ahmetbozkan.fartmap.core.presentation.fart

import com.ahmetbozkan.fartmap.core.domain.fart.MapFart
import com.ahmetbozkan.fartmap.core.domain.visibility.VisibilityMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Share-fart decisions 1–2: Share only on your own fart, never a hidden one or an official marker. */
class FartShareStateTest {
    private fun fart(
        author: String = "me",
        visibility: VisibilityMode = VisibilityMode.PRIVATE,
        hidden: Boolean = false,
        official: Boolean = false,
    ) = MapFart(
        id = "f1",
        authorUid = author,
        lat = 41.0,
        lng = 29.0,
        flavorLevel = 3,
        timestampEpochMs = 0L,
        visibility = visibility,
        isHidden = hidden,
        isOfficial = official,
    )

    @Test
    fun yourOwnFartOfAnyVisibilityIsShareable() {
        VisibilityMode.entries.forEach { mode ->
            assertTrue(fart(visibility = mode).isShareableBy("me"), "$mode")
        }
    }

    @Test
    fun someoneElsesFartIsNot() {
        assertFalse(fart(author = "other", visibility = VisibilityMode.PUBLIC).isShareableBy("me"))
    }

    @Test
    fun withoutASessionNothingIsShareable() {
        assertFalse(fart().isShareableBy(null))
    }

    @Test
    fun aHiddenFartIsNotShareableEvenByItsAuthor() {
        assertFalse(fart(hidden = true).isShareableBy("me"))
    }

    @Test
    fun anOfficialMarkerIsNotShareable() {
        assertFalse(fart(official = true).isShareableBy("me"))
    }

    @Test
    fun shareIsWiredOnlyWhenShareableAndKeepsTheOtherActions() {
        val base = FartSheetActions(onOpenAuthor = {})

        assertNotNull(base.withShare(fart(), "me") {}.onShare)
        assertNull(base.withShare(fart(author = "other"), "me") {}.onShare)
        assertEquals(base.onOpenAuthor, base.withShare(fart(), "me") {}.onOpenAuthor)
    }
}
