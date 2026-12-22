package com.ahmetbozkan.fartmap.firebase.rewards

import com.ahmetbozkan.fartmap.core.domain.rewards.RewardedUnlocks
import dev.gitlive.firebase.firestore.Timestamp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

@OptIn(ExperimentalCoroutinesApi::class)
class RewardedUnlocksFlowTest {
    private fun row(id: String, expires: Long, consumed: Boolean = false) = TokenRow(id, "king", expires, consumed)

    private fun RewardedUnlocks.usableIds() = tokens.filter { it.isUsable }.map { it.id }

    @Test
    fun aDocNeedsAnItemAndAnExpiry() {
        val expiry = Timestamp(10, 0)
        assertEquals(TokenRow("t", "king", 10_000, false), UnlockTokenDto("king", expiry, null).toRow("t"))
        assertEquals(true, UnlockTokenDto("king", expiry, "fart").toRow("t")?.isConsumed)
        assertNull(UnlockTokenDto("", expiry).toRow("t"))
        assertNull(UnlockTokenDto("king", null).toRow("t"))
    }

    @Test
    fun usedAndSpentTokensStayListedForTheCapButAreNotUsable() {
        val rows = listOf(row("free", 100_000), row("used", 100_000, consumed = true), row("spent", 100_000))
        val unlocks = rows.unlocksAt(nowMillis = 0, spent = setOf("spent"))
        assertEquals(3, unlocks.tokens.size)
        assertEquals(listOf("free"), unlocks.usableIds())
    }

    @Test
    fun aTokenStopsBeingUsableBeforeItExpiresAndThenLeavesTheList() = runTest {
        val seen = mutableListOf<RewardedUnlocks>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            MutableStateFlow(listOf(row("t", EXPIRY_MARGIN_MS + 1_000)))
                .toUnlocks(MutableStateFlow(emptySet())) { currentTime }
                .toList(seen)
        }
        assertEquals(listOf("t"), seen.last().usableIds())
        advanceTimeBy(1_001)
        assertEquals(1 to emptyList(), seen.last().tokens.size to seen.last().usableIds())
        advanceTimeBy(EXPIRY_MARGIN_MS)
        assertEquals(RewardedUnlocks(), seen.last())
        assertEquals(3, seen.size)
    }

    @Test
    fun aRefusedFartGivesItsTokensBackAndASentOneDoesNot() = runTest {
        val spent = SpentUnlockTokens()
        spent.spend(listOf("a", "b", "c"))

        spent.givingBackOnRefusal(listOf("a")) {}
        assertFailsWith<IllegalStateException> { spent.givingBackOnRefusal(listOf("b")) { error("denied") } }
        assertFailsWith<CancellationException> {
            spent.givingBackOnRefusal(listOf("c")) { throw CancellationException() }
        }

        assertEquals(setOf("a", "c"), spent.ids.value)
    }
}
