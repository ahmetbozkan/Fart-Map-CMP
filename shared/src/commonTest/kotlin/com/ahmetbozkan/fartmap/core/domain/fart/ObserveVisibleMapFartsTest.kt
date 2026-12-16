package com.ahmetbozkan.fartmap.core.domain.fart

import com.ahmetbozkan.fartmap.core.domain.visibility.VisibilityMode
import com.ahmetbozkan.fartmap.core.fakes.FakeMapFartRepository
import com.ahmetbozkan.fartmap.core.fakes.FakeSafetyRepository
import com.ahmetbozkan.fartmap.core.observability.AppError
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.milliseconds

@OptIn(ExperimentalCoroutinesApi::class)
class ObserveVisibleMapFartsTest {
    private val farts = FakeMapFartRepository()
    private val safety = FakeSafetyRepository()
    private val useCase = ObserveVisibleMapFarts(farts, safety)
    private val query = MapQuery(MapSource.Public, MapArea.World)

    private fun fart(id: String, author: String) =
        MapFart(id, author, 41.0, 29.0, flavorLevel = 3, timestampEpochMs = 0, visibility = VisibilityMode.PUBLIC)

    private val mine = fart("m", "me")
    private val bobs = fart("b", "bob")
    private val carols = fart("c", "carol")

    private fun ids(update: MapFartsUpdate) = (update as MapFartsUpdate.Loaded).farts.map { it.id }

    @Test
    fun theMapIsNotHeldBackByABlockListThatHasNotArrived() = runTest(UnconfinedTestDispatcher()) {
        val seen = mutableListOf<MapFartsUpdate>()
        backgroundScope.launch { useCase(query, "me").toList(seen) }

        farts.emit(MapFartsUpdate.Loaded(listOf(mine, bobs), isFromCache = false))

        assertEquals(listOf("m", "b"), ids(seen.last()))
    }

    @Test
    fun dropsFartsByBlockedUsersAndRefiltersWhenTheListChanges() = runTest(UnconfinedTestDispatcher()) {
        val seen = mutableListOf<MapFartsUpdate>()
        backgroundScope.launch { useCase(query, "me").toList(seen) }
        farts.emit(MapFartsUpdate.Loaded(listOf(mine, bobs, carols), isFromCache = true))

        safety.emitBlocked("bob")
        assertEquals(listOf("m", "c"), ids(seen.last()))
        assertEquals(true, (seen.last() as MapFartsUpdate.Loaded).isFromCache, "metadata is kept")

        safety.emitBlocked("bob", "carol")
        assertEquals(listOf("m"), ids(seen.last()))
    }

    @Test
    fun neverDropsTheCallersOwnFarts() = runTest(UnconfinedTestDispatcher()) {
        val seen = mutableListOf<MapFartsUpdate>()
        backgroundScope.launch { useCase(query, "me").toList(seen) }
        farts.emit(MapFartsUpdate.Loaded(listOf(mine), isFromCache = false))

        safety.emitBlocked("me")

        assertEquals(listOf("m"), ids(seen.last()))
    }

    @Test
    fun aFailedBlockListKeepsTheLastSet() = runTest(UnconfinedTestDispatcher()) {
        val seen = mutableListOf<MapFartsUpdate>()
        backgroundScope.launch { useCase(query, "me").toList(seen) }
        safety.emitBlocked("bob")
        farts.emit(MapFartsUpdate.Loaded(listOf(mine, bobs), isFromCache = false))

        safety.failBlocked()
        farts.emit(MapFartsUpdate.Loaded(listOf(mine, bobs, carols), isFromCache = false))

        assertEquals(listOf("m", "c"), ids(seen.last()))
    }

    @Test
    fun aResubscriptionStartsFromTheLastKnownSetSoNothingFlashes() = runTest(UnconfinedTestDispatcher()) {
        val first = backgroundScope.launch { useCase(query, "me").collect {} }
        safety.emitBlocked("bob")
        first.cancel()
        safety.resetReplay()

        val seen = mutableListOf<MapFartsUpdate>()
        backgroundScope.launch { useCase(query, "me").toList(seen) }
        farts.emit(MapFartsUpdate.Loaded(listOf(mine, bobs), isFromCache = false))

        assertEquals(listOf("m"), ids(seen.single()))
    }

    @Test
    fun theLastKnownSetBelongsToOneUser() = runTest(UnconfinedTestDispatcher()) {
        val first = backgroundScope.launch { useCase(query, "me").collect {} }
        safety.emitBlocked("bob")
        first.cancel()
        safety.resetReplay()

        val seen = mutableListOf<MapFartsUpdate>()
        backgroundScope.launch { useCase(query, "someone-else").toList(seen) }
        farts.emit(MapFartsUpdate.Loaded(listOf(bobs), isFromCache = false))

        assertEquals(listOf("b"), ids(seen.last()))
    }

    @Test
    fun failuresPassThrough() = runTest(UnconfinedTestDispatcher()) {
        val seen = mutableListOf<MapFartsUpdate>()
        backgroundScope.launch { useCase(query, "me").toList(seen) }
        safety.emitBlocked("bob")

        farts.emit(MapFartsUpdate.Failed(AppError.NetworkUnavailable))

        assertEquals(MapFartsUpdate.Failed(AppError.NetworkUnavailable), seen.last())
    }

    private val nearbyQuery = NearbyQuery(cells = listOf("sxk3tz", "sxk3tx"), limit = 20)

    @Test
    fun nearbyPassesTheQueryThrough() = runTest(UnconfinedTestDispatcher()) {
        backgroundScope.launch { useCase.nearby(nearbyQuery, "me").collect {} }

        assertEquals(listOf(nearbyQuery), farts.nearbyQueries)
        assertEquals(emptyList(), farts.queries)
    }

    @Test
    fun nearbyHidesBlockedAuthorsButNotOwn() = runTest(UnconfinedTestDispatcher()) {
        val seen = mutableListOf<MapFartsUpdate>()
        backgroundScope.launch { useCase.nearby(nearbyQuery, "me").toList(seen) }
        farts.emitNearby(MapFartsUpdate.Loaded(listOf(mine, bobs, carols), isFromCache = false, isTruncated = true))

        safety.emitBlocked("bob", "me")

        assertEquals(listOf("m", "c"), ids(seen.last()))
        assertEquals(true, (seen.last() as MapFartsUpdate.Loaded).isTruncated, "metadata is kept")
    }

    @Test
    fun nearbyPassesFailuresThrough() = runTest(UnconfinedTestDispatcher()) {
        val seen = mutableListOf<MapFartsUpdate>()
        backgroundScope.launch { useCase.nearby(nearbyQuery, "me").toList(seen) }
        safety.emitBlocked("bob")

        farts.emitNearby(MapFartsUpdate.Failed(AppError.NetworkUnavailable))

        assertEquals(MapFartsUpdate.Failed(AppError.NetworkUnavailable), seen.last())
    }

    // lookUp (STORY-01-08-04)

    private fun found(
        fart: MapFart,
        visibility: VisibilityMode = VisibilityMode.PUBLIC,
        hidden: Boolean = false,
        removed: Boolean = false,
    ) = FartFetch.Found(fart.copy(visibility = visibility), isHidden = hidden, isRemoved = removed)

    @Test
    fun lookUpShowsTheCallersOwnFartAndItsHiddenFlag() = runTest {
        farts.fetchResults["m"] = found(mine, VisibilityMode.PRIVATE)
        val privateMine = mine.copy(visibility = VisibilityMode.PRIVATE)
        assertEquals(FartLookup.Visible(privateMine, isHidden = false), useCase.lookUp("m", "me"))

        farts.fetchResults["m"] = found(mine, hidden = true)
        assertEquals(FartLookup.Visible(mine, isHidden = true), useCase.lookUp("m", "me"))
    }

    @Test
    fun lookUpHidesARemovedFartEvenTheCallersOwn() = runTest {
        farts.fetchResults["m"] = found(mine, removed = true)

        assertEquals(FartLookup.Unavailable, useCase.lookUp("m", "me"))
    }

    @Test
    fun lookUpShowsSomeoneElsesPublicFart() = runTest {
        safety.emitBlocked("carol")
        farts.fetchResults["b"] = found(bobs)

        assertEquals(FartLookup.Visible(bobs, isHidden = false), useCase.lookUp("b", "me"))
    }

    @Test
    fun lookUpHidesSomeoneElsesHiddenOrPrivateFart() = runTest {
        safety.emitBlocked()
        farts.fetchResults["b"] = found(bobs, hidden = true)
        assertEquals(FartLookup.Unavailable, useCase.lookUp("b", "me"))

        farts.fetchResults["b"] = found(bobs, VisibilityMode.PRIVATE)
        assertEquals(FartLookup.Unavailable, useCase.lookUp("b", "me"))

        farts.fetchResults["b"] = found(bobs, VisibilityMode.FOLLOWERS, hidden = true)
        assertEquals(FartLookup.Unavailable, useCase.lookUp("b", "me"))
    }

    @Test
    fun lookUpShowsAFollowersFartTheRulesLetTheCallerRead() = runTest {
        safety.emitBlocked()
        val followersOnly = bobs.copy(visibility = VisibilityMode.FOLLOWERS)
        farts.fetchResults["b"] = found(followersOnly, VisibilityMode.FOLLOWERS)

        assertEquals(FartLookup.Visible(followersOnly, isHidden = false), useCase.lookUp("b", "me"))
    }

    @Test
    fun lookUpOfAMissingOrDeniedFartIsUnavailable() = runTest {
        assertEquals(FartLookup.Unavailable, useCase.lookUp("nope", "me"))
    }

    @Test
    fun lookUpHidesABlockedAuthor() = runTest {
        safety.emitBlocked("bob")
        farts.fetchResults["b"] = found(bobs)

        assertEquals(FartLookup.Unavailable, useCase.lookUp("b", "me"))
    }

    @Test
    fun lookUpFailsClosedWhenTheBlockListEndsWithoutAValue() = runTest {
        safety.failBlocked()
        farts.fetchResults["b"] = found(bobs)

        assertEquals(FartLookup.Unavailable, useCase.lookUp("b", "me"))
    }

    @Test
    fun lookUpUsesTheLastKnownBlockSetOfTheSameUser() = runTest(UnconfinedTestDispatcher()) {
        val first = backgroundScope.launch { useCase(query, "me").collect {} }
        safety.emitBlocked("bob")
        first.cancel()
        safety.resetReplay()
        farts.fetchResults["b"] = found(bobs)

        // No new block emission: the remembered set answers at once.
        assertEquals(FartLookup.Unavailable, useCase.lookUp("b", "me"))
    }

    @Test
    fun lookUpPassesAFailedReadThrough() = runTest {
        farts.fetchResults["b"] = FartFetch.Failed(AppError.NetworkUnavailable)

        assertEquals(FartLookup.Failed(AppError.NetworkUnavailable), useCase.lookUp("b", "me"))
    }

    @Test
    fun lookUpTimesOutWhenTheReadNeverReturns() = runTest {
        farts.fetchGate = CompletableDeferred()
        farts.fetchResults["m"] = found(mine)

        assertEquals(FartLookup.Failed(AppError.Timeout), useCase.lookUp("m", "me"))
        assertEquals(ObserveVisibleMapFarts.LOOKUP_TIMEOUT, testScheduler.currentTime.milliseconds)
    }

    private fun point(update: MapFartsUpdate, id: String) =
        (update as MapFartsUpdate.Loaded).farts.first { it.id == id }.let { it.lat to it.lng }

    @Test
    fun ownFartsMoveToTheirPrecisePointForTheirOwnerOnly() = runTest(UnconfinedTestDispatcher()) {
        farts.ownPoints["m"] = FartPoint(41.0123, 29.0456)
        farts.ownPoints["b"] = FartPoint(1.0, 2.0) // never asked for: bob's fart isn't the caller's
        val seen = mutableListOf<MapFartsUpdate>()
        backgroundScope.launch { useCase(query, "me").toList(seen) }

        farts.emit(MapFartsUpdate.Loaded(listOf(mine, bobs), isFromCache = false))

        assertEquals(41.0 to 29.0, point(seen.first(), "m"), "shows at once at the public point")
        assertEquals(41.0123 to 29.0456, point(seen.last(), "m"))
        assertEquals(41.0 to 29.0, point(seen.last(), "b"))
        assertEquals(listOf("m"), farts.ownPointCalls)
    }

    @Test
    fun eachOwnPointIsReadOnce() = runTest(UnconfinedTestDispatcher()) {
        farts.ownPoints["m"] = FartPoint(41.0123, 29.0456)
        val seen = mutableListOf<MapFartsUpdate>()
        backgroundScope.launch { useCase(query, "me").toList(seen) }

        farts.emit(MapFartsUpdate.Loaded(listOf(mine), isFromCache = false))
        farts.emit(MapFartsUpdate.Loaded(listOf(mine), isFromCache = false))

        assertEquals(41.0123 to 29.0456, point(seen.last(), "m"))
        assertEquals(listOf("m"), farts.ownPointCalls)
    }

    @Test
    fun anUnreadablePointLeavesThePublicOneUntilTheNextSubscription() = runTest(UnconfinedTestDispatcher()) {
        val seen = mutableListOf<MapFartsUpdate>()
        val first = backgroundScope.launch { useCase(query, "me").toList(seen) }
        farts.emit(MapFartsUpdate.Loaded(listOf(mine), isFromCache = false))
        farts.emit(MapFartsUpdate.Loaded(listOf(mine), isFromCache = false))
        assertEquals(41.0 to 29.0, point(seen.last(), "m"))
        assertEquals(listOf("m"), farts.ownPointCalls, "asked once per subscription")
        first.cancel()

        farts.ownPoints["m"] = FartPoint(41.0123, 29.0456)
        backgroundScope.launch { useCase(query, "me").toList(seen) }
        farts.emit(MapFartsUpdate.Loaded(listOf(mine), isFromCache = false))

        assertEquals(41.0123 to 29.0456, point(seen.last(), "m"))
        assertEquals(listOf("m", "m"), farts.ownPointCalls)
    }

    @Test
    fun aSlowReadLandsEvenWhenNewerUpdatesArrive() = runTest(UnconfinedTestDispatcher()) {
        farts.ownPoints["m"] = FartPoint(41.0123, 29.0456)
        val gate = CompletableDeferred<Unit>()
        farts.ownPointGate = gate
        val seen = mutableListOf<MapFartsUpdate>()
        backgroundScope.launch { useCase(query, "me").toList(seen) }

        farts.emit(MapFartsUpdate.Loaded(listOf(mine), isFromCache = false))
        farts.emit(MapFartsUpdate.Loaded(listOf(mine, bobs), isFromCache = false))
        gate.complete(Unit)

        assertEquals(41.0123 to 29.0456, point(seen.last(), "m"))
        assertEquals(listOf("m", "b"), ids(seen.last()), "the latest update is the one redrawn")
    }

    @Test
    fun cachedAnswersDoNotStartReads() = runTest(UnconfinedTestDispatcher()) {
        farts.ownPoints["m"] = FartPoint(41.0123, 29.0456)
        backgroundScope.launch { useCase(query, "me").toList(mutableListOf()) }

        farts.emit(MapFartsUpdate.Loaded(listOf(mine), isFromCache = true))

        assertEquals(emptyList<String>(), farts.ownPointCalls)
    }
}
