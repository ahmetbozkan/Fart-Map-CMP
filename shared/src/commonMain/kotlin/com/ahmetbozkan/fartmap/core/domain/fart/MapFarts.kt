package com.ahmetbozkan.fartmap.core.domain.fart

import com.ahmetbozkan.fartmap.core.domain.reaction.ReactionType
import com.ahmetbozkan.fartmap.core.domain.visibility.VisibilityMode
import com.ahmetbozkan.fartmap.core.observability.AppError
import kotlinx.coroutines.flow.Flow

/**
 * A fart as the map shows it: the public document's fuzzed coordinates only (ADR-0019), never the precise point.
 * [timestampEpochMs] is the event time; [flavorLevel] is 1..5. [isPending]: the user's own write hasn't reached the
 * server yet (`hasPendingWrites`, LocalData.md §4); never stored, only read from snapshot metadata.
 */
data class MapFart(
    val id: String,
    val authorUid: String,
    val lat: Double,
    val lng: Double,
    val flavorLevel: Int,
    val timestampEpochMs: Long,
    val visibility: VisibilityMode,
    val isPending: Boolean = false,
    /** The author's words (`description_text`), null when none were written (STORY-01-05-01). */
    val description: String? = null,
    /** Author-declared magnitude, 0.0..1.0 (`intensity_value`). */
    val intensity: Double = 0.0,
    /** All reactions on the fart, from the parent doc's `reaction_count` (maintained by the trigger, never the client). */
    val reactionCount: Int = 0,
    /** Per-type counts from `reaction_breakdown`; unknown keys are dropped by the mapper. */
    val reactionBreakdown: Map<ReactionType, Int> = emptyMap(),
    /** The chosen sound's cosmetic id (`sound_id`), null when none; played on marker tap (STORY-01-05-04). */
    val soundId: String? = null,
    /** The fart's avatar cosmetic id (`avatar_id`), null when none; drawn inside the map marker. */
    val avatarId: String? = null,
    /**
     * A "Fart Map Official" landmark (`is_official`, explore-map decision 12): an exact place, never a person. True only
     * when the doc carries the flag and the reserved author [OFFICIAL_AUTHOR_UID]; the server alone writes both.
     */
    val isOfficial: Boolean = false,
    /**
     * Auto-hidden after reports (`is_hidden`, set only by the server). Public reads never return a hidden fart, so only
     * the author's own farts can carry true; the sheet then shows the hidden banner (fart-detail decision 9).
     */
    val isHidden: Boolean = false,
    /** Why the server hid it (`hidden_reason`, server-only); null when not hidden or when the doc doesn't say. */
    val hiddenReason: HiddenReason? = null,
) {
    companion object {
        /** The reserved author of official landmark markers; no account stands behind it (DataContracts §3.2). */
        const val OFFICIAL_AUTHOR_UID = "fart_map_official"
    }
}

/** `hidden_reason` (DataContracts.md §3.2): the banned-term check (log-fart decision 19), or anything else. */
enum class HiddenReason(val wireName: String) {
    BANNED_TERM("BANNED_TERM"),

    /** Any other or unknown value: the report wording applies. */
    OTHER("OTHER"),
    ;

    companion object {
        fun fromWire(raw: String?): HiddenReason? = when {
            raw.isNullOrBlank() -> null
            raw == BANNED_TERM.wireName -> BANNED_TERM
            else -> OTHER
        }
    }
}

/**
 * Whose farts a map query reads: the public, visible ones, the caller's own, or the caller's Friends list (the
 * PUBLIC / FOLLOWERS farts of people they follow, follow-graph decision 9). Friends markers carry no reaction counts
 * (the copies leave them out, DataContracts §3.5b); the detail sheet reads the live fart.
 */
sealed interface MapSource {
    data object Public : MapSource

    data class Mine(val uid: String) : MapSource

    data class Friends(val uid: String) : MapSource
}

/** Where a map query reads: geohash cell prefixes of the viewport, or the whole world (no cover fits). */
sealed interface MapArea {
    data class Cells(val prefixes: List<String>) : MapArea

    data object World : MapArea
}

data class MapQuery(val source: MapSource, val area: MapArea)

/** Nearby PUBLIC, not hidden, not removed farts in [cells] (geohash-6, at most 30), newest first, at most [limit]. */
data class NearbyQuery(val cells: List<String>, val limit: Int) {
    init {
        require(limit > 0) { "limit must be positive" }
        require(cells.size <= MAX_CELLS) { "at most $MAX_CELLS cells" }
    }

    companion object {
        const val MAX_CELLS = 30
    }
}

/**
 * One result of a live map query. [Failed] ends the flow; the caller re-subscribes to retry. [Loaded.isTruncated]: a
 * listener hit its document limit, so more farts may exist in the area than were returned.
 */
sealed interface MapFartsUpdate {
    data class Loaded(
        val farts: List<MapFart>,
        val isFromCache: Boolean,
        val isTruncated: Boolean = false,
    ) : MapFartsUpdate

    data class Failed(val error: AppError) : MapFartsUpdate
}

/**
 * One fart read by id for a deep link (STORY-01-08-04). [Missing]: no such doc, or the rules deny the read.
 * [Found.isHidden] and [Found.isRemoved] default to true when the doc lacks them (fail closed).
 */
sealed interface FartFetch {
    data class Found(val fart: MapFart, val isHidden: Boolean, val isRemoved: Boolean) : FartFetch

    data object Missing : FartFetch

    data class Failed(val error: AppError) : FartFetch
}

/** Live map data (Firestore in `firebaseData`). Never throws: failures arrive as [MapFartsUpdate.Failed]. */
interface MapFartRepository {
    fun observeMapFarts(query: MapQuery): Flow<MapFartsUpdate>

    /**
     * The public doc `farts/[fartId]`, server first and the cache when offline; never throws. The caller passes an
     * already validated id (`DeepLinkParser.isValidFartId`).
     */
    suspend fun fetchFart(fartId: String): FartFetch

    /**
     * The Social tab's live list, newest first. [MapFartsUpdate.Loaded.isTruncated] means the listener returned
     * `limit` documents, so more may exist; [MapFartsUpdate.Failed] ends the flow.
     */
    fun observeNearbyFarts(query: NearbyQuery): Flow<MapFartsUpdate>

    /**
     * The precise point of the caller's own fart [fartId] (`farts/{id}/private/location`, owner-only, ADR-0019), server
     * first and the cache when offline; null when it can't be read. It is written once and never changes. Never throws.
     */
    suspend fun ownFartPoint(fartId: String): FartPoint?
}

/** A fart's precise point, for its owner's own map only. Never logged; [toString] hides it. */
class FartPoint(val lat: Double, val lng: Double) {
    override fun toString(): String = "FartPoint(hidden)"
}
