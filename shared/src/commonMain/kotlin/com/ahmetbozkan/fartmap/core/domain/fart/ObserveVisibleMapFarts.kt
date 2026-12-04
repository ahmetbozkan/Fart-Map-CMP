package com.ahmetbozkan.fartmap.core.domain.fart

import com.ahmetbozkan.fartmap.core.domain.safety.SafetyRepository
import com.ahmetbozkan.fartmap.core.domain.visibility.VisibilityMode
import com.ahmetbozkan.fartmap.core.observability.AppError
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.concurrent.Volatile
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds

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

    /**
     * Whether the linked fart [fartId] can be shown to [uid] (STORY-01-08-04), with the map's eligibility: the caller's
     * own fart unless removed; someone else's only when PUBLIC, not hidden, not removed and not by a blocked author.
     * A block list that ends without a value fails closed; its first snapshot (possibly cached) counts. Gives up with
     * [AppError.Timeout] after [LOOKUP_TIMEOUT].
     */
    suspend fun lookUp(fartId: String, uid: String): FartLookup =
        withTimeoutOrNull(LOOKUP_TIMEOUT) { resolve(fartId, uid) } ?: FartLookup.Failed(AppError.Timeout)

    /** Whether the last block list this instance saw for [uid] has [authorUid]; never true for the caller. */
    fun isKnownBlocked(authorUid: String, uid: String): Boolean =
        authorUid != uid && lastKnown?.takeIf { it.first == uid }?.second?.contains(authorUid) == true

    private suspend fun resolve(fartId: String, uid: String): FartLookup =
        when (val fetched = farts.fetchFart(fartId)) {
            FartFetch.Missing -> FartLookup.Unavailable
            is FartFetch.Failed -> FartLookup.Failed(fetched.error)
            is FartFetch.Found -> eligibility(fetched, uid)
        }

    private suspend fun eligibility(found: FartFetch.Found, uid: String): FartLookup {
        val fart = found.fart
        val isOwn = fart.authorUid == uid
        val othersCanSee = !found.isHidden && fart.visibility == VisibilityMode.PUBLIC
        return when {
            found.isRemoved -> FartLookup.Unavailable
            isOwn -> FartLookup.Visible(fart, found.isHidden)
            !othersCanSee || isBlocked(fart.authorUid, uid) -> FartLookup.Unavailable
            else -> FartLookup.Visible(fart, isHidden = false)
        }
    }

    /** A block list that ended without a value counts as blocked: the user chose not to see blocked authors. */
    private suspend fun isBlocked(authorUid: String, uid: String): Boolean {
        val blocked = lastKnown?.takeIf { it.first == uid }?.second
            ?: safety.observeBlockedUids(uid).firstOrNull()
            ?: return true
        return authorUid in blocked
    }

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

    companion object {
        /** How long a deep link open waits for the fart (and, in the map, for a signed-in uid) before failing. */
        val LOOKUP_TIMEOUT: Duration = 10.seconds
    }
}
