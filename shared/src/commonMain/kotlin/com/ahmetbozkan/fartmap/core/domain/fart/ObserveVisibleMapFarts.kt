package com.ahmetbozkan.fartmap.core.domain.fart

import com.ahmetbozkan.fartmap.core.domain.safety.SafetyRepository
import com.ahmetbozkan.fartmap.core.domain.visibility.VisibilityMode
import com.ahmetbozkan.fartmap.core.observability.AppError
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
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

    /** Own farts' precise points read so far, by fart id (written once, so never stale). */
    private val ownPoints = MutableStateFlow<Map<String, FartPoint>>(emptyMap())

    operator fun invoke(query: MapQuery, uid: String): Flow<MapFartsUpdate> =
        placeOwn(hideBlocked(farts.observeMapFarts(query), uid), uid)

    /** The Social tab's nearby farts, with the same blocked-author hiding. */
    fun nearby(query: NearbyQuery, uid: String): Flow<MapFartsUpdate> =
        placeOwn(hideBlocked(farts.observeNearbyFarts(query), uid), uid)

    /**
     * The caller's own farts at their precise point, for the caller only (owner test: their pins sat up to ~600 m off).
     * Each update shows at once with the points already known. Own farts without one are read (at most [POINT_READS]
     * per update, only from server answers) in the background, so a newer update doesn't cancel them; the latest update
     * shows again as points land. Within one subscription each fart is asked for once: a point that can't be read
     * leaves the fart at its public point until the next subscription (the next pan).
     */
    private fun placeOwn(updates: Flow<MapFartsUpdate>, uid: String): Flow<MapFartsUpdate> = channelFlow {
        val requested = mutableSetOf<String>() // touched only by the collector below
        val latest = MutableStateFlow<MapFartsUpdate?>(null)
        val reads = Job(coroutineContext[Job])
        val redraws = launch {
            ownPoints.drop(1).collect { points -> latest.value?.let { send(it.placed(uid, points)) } }
        }
        updates.collect { update ->
            latest.value = update
            send(update.placed(uid, ownPoints.value))
            if (update !is MapFartsUpdate.Loaded || update.isFromCache) return@collect
            update.farts
                .filter { it.authorUid == uid && !it.isOfficial && it.id !in ownPoints.value && it.id !in requested }
                .take(POINT_READS)
                .forEach { fart ->
                    requested += fart.id
                    launch(reads) {
                        val point = farts.ownFartPoint(fart.id) ?: return@launch
                        ownPoints.update { it + (fart.id to point) }
                    }
                }
        }
        // The source ended (a failure ends it): stop the redraws and any reads still running.
        reads.cancel()
        redraws.cancel()
    }

    private fun MapFartsUpdate.placed(uid: String, points: Map<String, FartPoint>): MapFartsUpdate {
        if (this !is MapFartsUpdate.Loaded || points.isEmpty()) return this
        return copy(
            farts = farts.map { fart ->
                val point = points[fart.id]?.takeIf { fart.authorUid == uid }
                if (point == null) fart else fart.copy(lat = point.lat, lng = point.lng)
            },
        )
    }

    /**
     * Whether the linked fart [fartId] can be shown to [uid] (STORY-01-08-04), with the map's eligibility: the caller's
     * own fart unless removed; someone else's only when PUBLIC or FOLLOWERS, not hidden, not removed and not by a
     * blocked author. A FOLLOWERS doc reaches the caller only when the rules let them read it (they follow the author);
     * a denied read is [FartFetch.Missing].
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
        val othersCanSee = !found.isHidden &&
            (fart.visibility == VisibilityMode.PUBLIC || fart.visibility == VisibilityMode.FOLLOWERS)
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

        /** The most own-point reads one map update starts (each own fart is read once, ever, per map). */
        const val POINT_READS = 20
    }
}
