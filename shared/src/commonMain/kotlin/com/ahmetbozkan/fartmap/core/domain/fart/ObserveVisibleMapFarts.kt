package com.ahmetbozkan.fartmap.core.domain.fart

import com.ahmetbozkan.fartmap.core.domain.safety.SafetyRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlin.concurrent.Volatile

/**
 * The map's and the Social tab's farts minus those by users the caller blocked (MOD-01, STORY-01-05-03). Rules don't filter PUBLIC reads
 * by blocks (DataContracts §5.2), so the client hides blocked authors.
 * - The map never waits on the block list: the list starts from the last set this instance saw for the user (empty at
 *   first), so a re-subscription after a pan doesn't flash a blocked author's markers.
 * - The caller's own farts are never dropped. Failures pass through unchanged.
 * - The block list ending (a failed read, logged by the repository) keeps its last set; `combine` holds it.
 */
class ObserveVisibleMapFarts(
    private val farts: MapFartRepository,
    private val safety: SafetyRepository,
) {
    // One instance per map ViewModel (Koin factory). Last write wins; each value is a complete set, so a race between
    // two quick re-subscriptions can only pick one of two valid sets.
    @Volatile
    private var lastKnown: Pair<String, Set<String>>? = null

    operator fun invoke(query: MapQuery, uid: String): Flow<MapFartsUpdate> =
        hideBlocked(farts.observeMapFarts(query), uid)

    /** The Social tab's nearby farts, with the same blocked-author hiding. */
    fun nearby(query: NearbyQuery, uid: String): Flow<MapFartsUpdate> =
        hideBlocked(farts.observeNearbyFarts(query), uid)

    private fun hideBlocked(updates: Flow<MapFartsUpdate>, uid: String): Flow<MapFartsUpdate> {
        val start = lastKnown?.takeIf { it.first == uid }?.second.orEmpty()
        val blocked = safety.observeBlockedUids(uid)
            .onEach { lastKnown = uid to it }
            .onStart { emit(start) }
            .distinctUntilChanged()
        return combine(updates, blocked) { update, hidden ->
            when (update) {
                is MapFartsUpdate.Failed -> update
                is MapFartsUpdate.Loaded -> if (hidden.isEmpty()) {
                    update
                } else {
                    update.copy(farts = update.farts.filter { it.authorUid == uid || it.authorUid !in hidden })
                }
            }
        }
    }
}
