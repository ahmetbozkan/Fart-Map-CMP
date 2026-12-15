package com.ahmetbozkan.fartmap.core.domain.profile

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Edit-profile decisions 2 and 6, matching `nameChangeOk()` / `validRenameGuard()` in firestore.rules. */
class DisplayNameRulesTest {

    @Test
    fun threeToTwentyFourCharactersAfterTrimming() {
        assertNull(DisplayNameRules.validate("Bob"))
        assertNull(DisplayNameRules.validate("  Bob  "))
        assertNull(DisplayNameRules.validate("a".repeat(24)))
        assertEquals(NameProblem.TOO_SHORT, DisplayNameRules.validate("  Bo "))
        assertEquals(NameProblem.TOO_SHORT, DisplayNameRules.validate("   "))
        assertEquals(NameProblem.TOO_LONG, DisplayNameRules.validate("a".repeat(25)))
    }

    @Test
    fun anEmojiCountsOnce() {
        assertEquals(3, DisplayNameRules.length("💨💨💨"))
        assertNull(DisplayNameRules.validate("💨💨💨"))
        assertEquals(NameProblem.TOO_LONG, DisplayNameRules.validate("💨".repeat(25)))
    }

    @Test
    fun lineBreaksAndTabsAreRefused() {
        assertEquals(NameProblem.LINE_BREAK, DisplayNameRules.validate("Gas\nKing"))
        assertEquals(NameProblem.LINE_BREAK, DisplayNameRules.validate("Gas\tKing"))
        assertEquals(NameProblem.LINE_BREAK, DisplayNameRules.validate("Gas\rKing"))
        assertEquals(NameProblem.LINE_BREAK, DisplayNameRules.validate("Gas\u2028King"))
        assertEquals(NameProblem.LINE_BREAK, DisplayNameRules.validate("Gas\u202EKing"))
        assertEquals(NameProblem.LINE_BREAK, DisplayNameRules.validate("Gas\u200BKing"))
        assertEquals(NameProblem.LINE_BREAK, DisplayNameRules.validate("Gas\u007FKing"))
    }

    @Test
    fun theDayIsTheUtcDayIndex() {
        assertEquals(0, DisplayNameRules.dayIndex(86_399_999))
        assertEquals(1, DisplayNameRules.dayIndex(86_400_000))
    }

    @Test
    fun threeRenamesADayThenANewDayStartsOver() {
        assertEquals(3, DisplayNameRules.renamesLeft(null, 10))
        assertEquals(2, DisplayNameRules.renamesLeft(RenameGuard(10, 1), 10))
        assertEquals(0, DisplayNameRules.renamesLeft(RenameGuard(10, 3), 10))
        assertEquals(0, DisplayNameRules.renamesLeft(RenameGuard(10, 9), 10))
        assertEquals(3, DisplayNameRules.renamesLeft(RenameGuard(9, 3), 10))

        assertEquals(RenameGuard(10, 1), DisplayNameRules.nextGuard(null, 10))
        assertEquals(RenameGuard(10, 3), DisplayNameRules.nextGuard(RenameGuard(10, 2), 10))
        assertEquals(RenameGuard(10, 1), DisplayNameRules.nextGuard(RenameGuard(9, 3), 10))
    }

    @Test
    fun everyGeneratedNameFitsTheRules() {
        val random = kotlin.random.Random(7)
        repeat(500) { assertNull(DisplayNameRules.validate(DisplayNameGenerator.generate(random))) }
    }
}
