package com.ahmetbozkan.fartmap.firebase.map

import com.ahmetbozkan.fartmap.core.domain.fart.FartFetch
import com.ahmetbozkan.fartmap.core.domain.fart.FartPoint
import com.ahmetbozkan.fartmap.core.domain.fart.HiddenReason
import com.ahmetbozkan.fartmap.core.domain.fart.MapArea
import com.ahmetbozkan.fartmap.core.domain.fart.MapFart
import com.ahmetbozkan.fartmap.core.domain.fart.MapFartRepository
import com.ahmetbozkan.fartmap.core.domain.fart.MapFartsUpdate
import com.ahmetbozkan.fartmap.core.domain.fart.MapQuery
import com.ahmetbozkan.fartmap.core.domain.fart.MapSource
import com.ahmetbozkan.fartmap.core.domain.fart.NearbyQuery
import com.ahmetbozkan.fartmap.core.domain.reaction.ReactionType
import com.ahmetbozkan.fartmap.core.domain.visibility.VisibilityMode
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.core.observability.Logger
import com.ahmetbozkan.fartmap.firebase.firestore.FirestoreProvider
import com.ahmetbozkan.fartmap.firebase.firestore.FirestoreWriteErrorMapper
import com.ahmetbozkan.fartmap.firebase.firestore.isSafeDocId
import dev.gitlive.firebase.firestore.Direction
import dev.gitlive.firebase.firestore.DocumentSnapshot
import dev.gitlive.firebase.firestore.Query
import dev.gitlive.firebase.firestore.QuerySnapshot
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlin.coroutines.cancellation.CancellationException

/**
 * The map's read projection of `farts/{id}` (DataContracts.md §3.2): only the fields the map shows, each with a
 * default so a missing field decodes instead of crashing (LocalData.md §6). Undeclared document fields are ignored.
 * The full fart DTO arrives with the write path (EPIC-01-04).
 */
@Serializable
internal data class MapFartDto(
    @SerialName("author_user_id") val authorUserId: String = "",
    @SerialName("public_lat") val publicLat: Double = 0.0,
    @SerialName("public_lng") val publicLng: Double = 0.0,
    @SerialName("flavor_level") val flavorLevel: Int = 1,
    @SerialName("timestamp_epoch_ms") val timestampEpochMs: Long = 0,
    @SerialName("visibility_mode") val visibilityMode: String = "",
    @SerialName("description_text") val descriptionText: String? = null,
    @SerialName("intensity_value") val intensityValue: Double = 0.0,
    @SerialName("reaction_count") val reactionCount: Int = 0,
    @SerialName("reaction_breakdown") val reactionBreakdown: Map<String, Int> = emptyMap(),
    @SerialName("sound_id") val soundId: String? = null,
    @SerialName("avatar_id") val avatarId: String? = null,
    @SerialName("is_official") val isOfficial: Boolean = false,
    // Only own farts can be read while hidden (public reads exclude them); a missing flag is not hidden.
    @SerialName("is_hidden") val isHidden: Boolean = false,
    // Server-only; read for the author's own hidden fart (log-fart decision 19).
    @SerialName("hidden_reason") val hiddenReason: String? = null,
)

/**
 * The moderation flags of `farts/{id}`, read only for a deep link's eligibility (STORY-01-08-04). The defaults fail
 * closed: a doc without them counts as hidden and removed (the rules require both on create).
 */
@Serializable
internal data class FartFlagsDto(
    @SerialName("is_hidden") val isHidden: Boolean = true,
    @SerialName("is_removed") val isRemoved: Boolean = true,
)

/**
 * The read side of `farts/{id}/private/location` (DataContracts.md §3.2.1): only the point. A missing field decodes
 * as null, so a malformed doc gives no point rather than a wrong one. Never prints the point.
 */
@Serializable
internal data class OwnPointDto(
    @SerialName("lat") val lat: Double? = null,
    @SerialName("lng") val lng: Double? = null,
) {
    override fun toString(): String = "OwnPointDto(hidden)"
}

/** One cell listener's latest snapshot; [isTruncated] when it returned as many docs as its limit. */
internal data class CellResult(val farts: List<MapFart>, val isFromCache: Boolean, val isTruncated: Boolean)

/**
 * The document id is the fart id; an unknown visibility reads as PRIVATE. [isPending] comes from the snapshot's
 * `hasPendingWrites` (the doc carries no such field, DataContracts.md).
 */
internal fun MapFartDto.toDomain(id: String, isPending: Boolean = false) = MapFart(
    id = id,
    authorUid = authorUserId,
    lat = publicLat,
    lng = publicLng,
    flavorLevel = flavorLevel,
    timestampEpochMs = timestampEpochMs,
    visibility = VisibilityMode.fromWire(visibilityMode),
    isPending = isPending,
    description = descriptionText?.takeIf { it.isNotBlank() },
    intensity = intensityValue.coerceIn(0.0, 1.0),
    reactionCount = reactionCount.coerceAtLeast(0),
    reactionBreakdown = reactionBreakdown.mapNotNull { (key, count) ->
        val type = ReactionType.fromWire(key) ?: return@mapNotNull null
        type to count.coerceAtLeast(0)
    }.toMap(),
    soundId = soundId?.takeIf { it.isNotBlank() },
    avatarId = avatarId?.takeIf { it.isNotBlank() },
    // Both the flag and the reserved author, so a doc can't dress up as official by one field alone (fail closed).
    isOfficial = isOfficial && authorUserId == MapFart.OFFICIAL_AUTHOR_UID,
    isHidden = isHidden,
    hiddenReason = HiddenReason.fromWire(hiddenReason).takeIf { isHidden },
)

/**
 * Live map markers from Firestore (STORY-01-03-03). Each query has exactly a shape the rules allow for lists
 * (`backend/firestore.rules`, DataContracts §5.2): PUBLIC + not hidden + not removed, or the caller's own farts.
 * One listener per geohash prefix (range on `coarse_location_key`, composite indexes in `firestore.indexes.json`), or
 * one world listener. Reads public documents only, so only fuzzed coordinates are ever seen (ADR-0019).
 */
class FirestoreMapFartRepository(
    private val firestore: FirestoreProvider,
    private val logger: Logger,
) : MapFartRepository {

    override fun observeMapFarts(query: MapQuery): Flow<MapFartsUpdate> {
        val listeners = listeners(query)
        if (listeners.isEmpty()) return flowOf(merge(emptyList()))
        return combine(listeners) { cells -> merge(cells.toList()) }
            .failAsUpdate(operation = "observe_map", event = "map_listen_failed")
    }

    private fun listeners(query: MapQuery): List<Flow<CellResult>> {
        // The Friends list sits under the caller's uid: a bad one reads nothing rather than throwing on the path.
        val source = query.source
        if (source is MapSource.Friends && !isSafeDocId(source.uid)) return emptyList()
        val base = baseQuery(source)
        return when (val area = query.area) {
            MapArea.World -> {
                // The Friends list is per user: its world view is its newest copies.
                val world = if (source is MapSource.Friends) {
                    base.orderBy("timestamp_epoch_ms", Direction.DESCENDING)
                } else {
                    base
                }
                listOf(listen(world.limit(WORLD_LIMIT), WORLD_LIMIT))
            }
            is MapArea.Cells -> area.prefixes.map { prefix ->
                listen(
                    base.where { "coarse_location_key" greaterThanOrEqualTo prefix }
                        .where { "coarse_location_key" lessThan prefix + RANGE_END }
                        .orderBy("coarse_location_key")
                        .limit(CELL_LIMIT),
                    CELL_LIMIT,
                )
            }
        }
    }

    /**
     * One live listener over the user's geohash-6 cell and its neighbours (STORY-01-07-06): PUBLIC, not hidden, not
     * removed, newest first. Never filtered on the client; the rules admit exactly this shape. No cells or content are
     * logged.
     */
    override fun observeNearbyFarts(query: NearbyQuery): Flow<MapFartsUpdate> {
        if (query.cells.isEmpty()) return flowOf(MapFartsUpdate.Loaded(emptyList(), isFromCache = false))
        return listen(
            baseQuery(MapSource.Public)
                .where { "coarse_location_key" inArray query.cells }
                .orderBy("timestamp_epoch_ms", Direction.DESCENDING)
                .limit(query.limit),
            query.limit,
            operation = "observe_nearby",
        )
            .map { result -> MapFartsUpdate.Loaded(result.farts, result.isFromCache, result.isTruncated) }
            .failAsUpdate(operation = "observe_nearby", event = "nearby_listen_failed")
    }

    /**
     * One read of the public doc for a deep link (STORY-01-08-04): server first, the cache when offline. Only the public
     * doc is read, so only fuzzed coordinates are seen (ADR-0019). A denied read is [FartFetch.Missing], so it looks
     * the same as a fart that doesn't exist. The caller passes a validated id; the id is never logged.
     */
    override suspend fun fetchFart(fartId: String): FartFetch = try {
        val snapshot = firestore.get().document("farts/$fartId").get()
        if (!snapshot.exists) FartFetch.Missing else snapshot.toFartFetch()
    } catch (failure: CancellationException) {
        throw failure
    } catch (
        @Suppress("TooGenericExceptionCaught") // platform SDK exceptions; mapped to a typed result below
        failure: Throwable,
    ) {
        val error = FirestoreWriteErrorMapper.map(failure)
        if (error == AppError.PermissionDenied) FartFetch.Missing else fetchFailed(error, failure)
    }

    /**
     * One read of the owner-only precise point (rules: the fart's author only). Server first, the cache when offline;
     * the private doc is in the cache from the fart's own create batch. Neither the id nor the point is logged.
     */
    override suspend fun ownFartPoint(fartId: String): FartPoint? = try {
        val snapshot = firestore.get().document("farts/$fartId/private/location").get()
        if (!snapshot.exists) {
            null
        } else {
            val dto = snapshot.data(OwnPointDto.serializer())
            val lat = dto.lat
            val lng = dto.lng
            if (lat == null || lng == null) null else FartPoint(lat, lng)
        }
    } catch (failure: CancellationException) {
        throw failure
    } catch (
        @Suppress("TooGenericExceptionCaught") // platform SDK and decoding exceptions; logged and mapped to no point
        failure: Throwable,
    ) {
        logger.warn(
            feature = FEATURE,
            operation = "own_point",
            event = "own_point_read_failed",
            error = FirestoreWriteErrorMapper.map(failure),
            attributes = mapOf("exception" to (failure::class.simpleName ?: "unknown")),
        )
        null
    }

    private fun DocumentSnapshot.toFartFetch(): FartFetch = try {
        val flags = data(FartFlagsDto.serializer())
        FartFetch.Found(
            fart = data(MapFartDto.serializer()).toDomain(id, isPending = metadata.hasPendingWrites),
            isHidden = flags.isHidden,
            isRemoved = flags.isRemoved,
        )
    } catch (failure: SerializationException) {
        skipped(failure, FETCH_OPERATION)
        FartFetch.Failed(AppError.ValidationFailed("fart"))
    } catch (failure: IllegalArgumentException) {
        skipped(failure, FETCH_OPERATION)
        FartFetch.Failed(AppError.ValidationFailed("fart"))
    }

    // The throwable isn't forwarded: SDK messages can name the document path, and the fart id must never be logged.
    private fun fetchFailed(error: AppError, failure: Throwable): FartFetch {
        logger.error(
            feature = FEATURE,
            operation = FETCH_OPERATION,
            event = "fart_fetch_failed",
            error = error,
            attributes = mapOf("exception" to (failure::class.simpleName ?: "unknown")),
        )
        return FartFetch.Failed(error)
    }

    private fun Flow<MapFartsUpdate>.failAsUpdate(operation: String, event: String): Flow<MapFartsUpdate> =
        catch { failure ->
            if (failure is CancellationException) throw failure
            val error = FirestoreWriteErrorMapper.map(failure)
            logger.error(
                feature = FEATURE,
                operation = operation,
                event = event,
                error = error,
                throwable = failure,
            )
            emit(MapFartsUpdate.Failed(error))
        }

    private fun baseQuery(source: MapSource): Query {
        val db = firestore.get()
        return when (source) {
            MapSource.Public ->
                db.collection("farts")
                    .where { "visibility_mode" equalTo VisibilityMode.PUBLIC.wireName }
                    .where { "is_hidden" equalTo false }
                    .where { "is_removed" equalTo false }
            is MapSource.Mine ->
                db.collection("farts")
                    .where { "author_user_id" equalTo source.uid }
                    .where { "is_removed" equalTo false }
            // The caller's own Friends list (owner-read, server-written): every copy is already eligible and fuzzed.
            is MapSource.Friends -> db.collection("users").document(source.uid).collection("friend_farts")
        }
    }

    private fun listen(query: Query, limit: Int, operation: String = "observe_map"): Flow<CellResult> =
        query.snapshots(includeMetadataChanges = true).map { snapshot -> snapshot.toCellResult(limit, operation) }

    private fun QuerySnapshot.toCellResult(limit: Int, operation: String) = CellResult(
        farts = documents.mapNotNull { it.toMapFart(operation) },
        isFromCache = metadata.isFromCache,
        isTruncated = documents.size >= limit,
    )

    // A malformed document is skipped, not fatal: one bad doc must not blank the whole map. No content is logged.
    private fun DocumentSnapshot.toMapFart(operation: String): MapFart? = try {
        data(MapFartDto.serializer()).toDomain(id, isPending = metadata.hasPendingWrites)
    } catch (failure: SerializationException) {
        skipped(failure, operation)
    } catch (failure: IllegalArgumentException) {
        skipped(failure, operation)
    }

    private fun skipped(failure: Exception, operation: String): MapFart? {
        logger.warn(
            feature = FEATURE,
            operation = operation,
            event = "map_doc_skipped",
            error = AppError.ValidationFailed("fart"),
            attributes = mapOf("exception" to (failure::class.simpleName ?: "unknown")),
        )
        return null
    }

    internal companion object {
        /**
         * Joins the latest result of every cell listener: farts de-duplicated by id, cached if any cell is, truncated if
         * any cell hit its limit (the map then says "zoom in" instead of "nothing here").
         */
        fun merge(cells: List<CellResult>): MapFartsUpdate = MapFartsUpdate.Loaded(
            farts = cells.flatMap { it.farts }.distinctBy { it.id },
            isFromCache = cells.any { it.isFromCache },
            isTruncated = cells.any { it.isTruncated },
        )

        const val CELL_LIMIT = 50
        const val WORLD_LIMIT = 200

        /** Sorts after every geohash character, so `[prefix, prefix + "~")` is exactly the prefix's cells. */
        const val RANGE_END = "~"
        private const val FEATURE = "map"
        private const val FETCH_OPERATION = "fetch_fart"
    }
}
