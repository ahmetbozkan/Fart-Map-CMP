package com.ahmetbozkan.fartmap.feature.settings

import com.ahmetbozkan.fartmap.core.domain.profile.PublicProfile
import com.ahmetbozkan.fartmap.core.fakes.FakeProfileRepository
import com.ahmetbozkan.fartmap.core.fakes.FakeSafetyRepository
import com.ahmetbozkan.fartmap.feature.settings.domain.BlockedPeopleUpdate
import com.ahmetbozkan.fartmap.feature.settings.domain.BlockedPerson
import com.ahmetbozkan.fartmap.feature.settings.domain.ObserveBlockedPeople
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** STORY-01-07-02 acceptance 2–3: the block list joined with names, and a failed blocks listener. */
@OptIn(ExperimentalCoroutinesApi::class)
class ObserveBlockedPeopleTest {
    private val safety = FakeSafetyRepository()
    private val profiles = FakeProfileRepository()
    private val observe = ObserveBlockedPeople(safety, profiles)

    private fun TestScope.collecting(): List<BlockedPeopleUpdate> {
        val updates = mutableListOf<BlockedPeopleUpdate>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { observe("me").toList(updates) }
        return updates
    }

    @Test
    fun nothingIsEmittedBeforeTheFirstBlocksSnapshotAndNoBlocksIsAnEmptyList() = runTest {
        val updates = collecting()
        assertTrue(updates.isEmpty())

        safety.emitBlocked()

        assertEquals(listOf<BlockedPeopleUpdate>(BlockedPeopleUpdate.Loaded(emptyList())), updates)
    }

    @Test
    fun profilesAreJoinedAndTheBlockOrderStays() = runTest {
        profiles.publicProfiles.value = mapOf(
            "z" to PublicProfile("Zesty Tuba 12", "avatar_king"),
            "b" to PublicProfile("breezy Bean 40"),
            "gone" to null,
        )
        val updates = collecting()

        safety.emitBlocked("z", "gone", "b", "pending")

        assertEquals(
            BlockedPeopleUpdate.Loaded(
                listOf(
                    BlockedPerson("z", "Zesty Tuba 12", "avatar_king"),
                    BlockedPerson("gone", null),
                    BlockedPerson("b", "breezy Bean 40"),
                    BlockedPerson("pending", null),
                ),
            ),
            updates.last(),
        )
    }

    @Test
    fun aRowNeverWaitsForItsNameAndUpdatesWhenItArrives() = runTest {
        val updates = collecting()

        safety.emitBlocked("b")
        assertEquals(BlockedPeopleUpdate.Loaded(listOf(BlockedPerson("b", null))), updates.last())

        profiles.publicProfiles.value = mapOf("b" to PublicProfile("Breezy Bean 40"))
        assertEquals(BlockedPeopleUpdate.Loaded(listOf(BlockedPerson("b", "Breezy Bean 40"))), updates.last())
    }

    @Test
    fun aChangedBlockSetIsJoinedAgain() = runTest {
        profiles.publicProfiles.value = mapOf(
            "b" to PublicProfile("Breezy Bean 40"),
            "z" to PublicProfile("Zesty Tuba 12"),
        )
        val updates = collecting()

        safety.emitBlocked("b", "z")
        safety.emitBlocked("z")

        assertEquals(BlockedPeopleUpdate.Loaded(listOf(BlockedPerson("z", "Zesty Tuba 12"))), updates.last())
        safety.emitBlocked()
        assertEquals(BlockedPeopleUpdate.Loaded(emptyList()), updates.last())
    }

    @Test
    fun knownNamesDontBlinkToTheFallbackWhenTheSetChanges() = runTest {
        profiles.publicProfiles.value = mapOf(
            "b" to PublicProfile("Breezy Bean 40"),
            "z" to PublicProfile("Zesty Tuba 12"),
        )
        val updates = collecting()
        safety.emitBlocked("b", "z")
        val before = updates.size
        // The re-started listener for "z" hasn't heard back yet (absent = no snapshot): only the seed can name it.
        profiles.publicProfiles.value = mapOf("b" to PublicProfile("Breezy Bean 40"))

        safety.emitBlocked("z", "n")

        val after = updates.drop(before).filterIsInstance<BlockedPeopleUpdate.Loaded>()
        assertTrue(after.isNotEmpty())
        after.forEach { update ->
            assertEquals("Zesty Tuba 12", update.people.first { it.uid == "z" }.displayName, "never back to null")
        }
        assertEquals(
            BlockedPeopleUpdate.Loaded(listOf(BlockedPerson("z", "Zesty Tuba 12"), BlockedPerson("n", null))),
            updates.last(),
        )
    }

    @Test
    fun aListFromThePhoneSaysSo() = runTest {
        val updates = collecting()

        safety.emitCachedBlocked()
        safety.emitCachedBlocked("b")

        assertEquals(
            listOf<BlockedPeopleUpdate>(
                BlockedPeopleUpdate.Loaded(emptyList(), fromCache = true),
                BlockedPeopleUpdate.Loaded(listOf(BlockedPerson("b", null)), fromCache = true),
            ),
            listOf(updates.first(), updates.last()),
        )
    }

    @Test
    fun theBlocksFlowEndingIsAFailure() = runTest {
        profiles.publicProfiles.value = mapOf("b" to PublicProfile("Breezy Bean 40"))
        val updates = collecting()
        safety.emitBlocked("b")

        safety.failBlocked()

        assertEquals(BlockedPeopleUpdate.Failed, updates.last())
    }

    @Test
    fun aFailureBeforeAnySnapshotIsAFailureToo() = runTest {
        val updates = collecting()

        safety.failBlocked()

        assertEquals(listOf<BlockedPeopleUpdate>(BlockedPeopleUpdate.Failed), updates)
    }
}
