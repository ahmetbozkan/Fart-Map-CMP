package com.ahmetbozkan.fartmap.firebase.map

import com.ahmetbozkan.fartmap.core.domain.fart.MapArea
import com.ahmetbozkan.fartmap.core.domain.map.RegionCount
import com.ahmetbozkan.fartmap.core.domain.map.RegionCountRepository
import com.ahmetbozkan.fartmap.core.domain.map.RegionCounts
import com.ahmetbozkan.fartmap.core.domain.map.RegionCountsUpdate
import com.ahmetbozkan.fartmap.core.domain.map.RegionQuery
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.core.observability.Logger
import com.ahmetbozkan.fartmap.firebase.firestore.FirestoreProvider
import com.ahmetbozkan.fartmap.firebase.firestore.FirestoreWriteErrorMapper
import dev.gitlive.firebase.firestore.DocumentSnapshot
import dev.gitlive.firebase.firestore.Query
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlin.coroutines.cancellation.CancellationException

/**
 * `region_counts/{cell}` as the server writes it (DataContracts §3.19). `updated_at` is bookkeeping and not read.
 * Every field defaults, so a partial doc decodes; [toDomainOrNull] then drops what can't be drawn.
 */
@Serializable
internal data class RegionCountDto(
    @SerialName("level") val level: Int = 0,
    @SerialName("cell") val cell: String = "",
    @SerialName("center_lat") val centerLat: Double = Double.NaN,
    @SerialName("center_lng") val centerLng: Double = Double.NaN,
    @SerialName("days") val days: Map<String, Int> = emptyMap(),
)

/**
 * The doc id is the cell. A doc whose level isn't 3 or 4 or doesn't match its id's length, or whose centre isn't a real point, is
 * dropped (null): a bubble must never be drawn somewhere made up.
 */
internal fun RegionCountDto.toDomainOrNull(id: String): RegionCount? {
    val valid = level in RegionCounts.COARSE_LEVEL..RegionCounts.FINE_LEVEL && level == id.length &&
        centerLat.isFinite() && centerLat in -MAX_LAT..MAX_LAT &&
        centerLng.isFinite() && centerLng in -MAX_LNG..MAX_LNG
    return if (valid) {
        RegionCount(
            cell = id,
            level = level,
            centerLat = centerLat,
            centerLng = centerLng,
            days = days
        )
    } else {
        null
    }
}

private const val MAX_LAT = 90.0
private const val MAX_LNG = 180.0

/**
 * Live regional counts for the zoomed-out map (explore-map decision 13). One listener per cover prefix: `level ==`
 * plus a range on `cell` (composite index in `firestore.indexes.json`), or one world listener for the level. The docs
 * carry no uids and nothing finer than a cell centre. Nothing about the query is logged.
 */
class FirestoreRegionCountRepository(
    private val firestore: FirestoreProvider,
    private val logger: Logger,
) : RegionCountRepository {

    override fun observeRegionCounts(query: RegionQuery): Flow<RegionCountsUpdate> {
        val base = firestore.get().collection(COLLECTION).where { "level" equalTo query.level }
        val listeners = when (val area = query.area) {
            MapArea.World -> listOf(listen(base.limit(WORLD_LIMIT), WORLD_LIMIT))
            is MapArea.Cells -> area.prefixes.map { prefix ->
                listen(
                    base.where { "cell" greaterThanOrEqualTo prefix }
                        .where { "cell" lessThan prefix + FirestoreMapFartRepository.RANGE_END }
                        .orderBy("cell")
                        .limit(CELL_LIMIT),
                    CELL_LIMIT,
                )
            }
        }
        if (listeners.isEmpty()) return flowOf(RegionCountsUpdate.Loaded(emptyList(), isFromCache = false))
        val merged: Flow<RegionCountsUpdate> = flow {
            var warned = false
            combine(listeners) { parts -> merge(parts.toList()) }.collect { update ->
                // A full prefix drops far bubbles silently on screen; say so once per subscription, without the cells.
                if (update.isTruncated && !warned) {
                    warned = true
                    logger.warn(
                        feature = FEATURE,
                        operation = OPERATION,
                        event = "region_counts_truncated",
                        error = AppError.ValidationFailed("region_counts_limit"),
                        attributes = mapOf("level" to query.level.toString()),
                    )
                }
                emit(update)
            }
        }
        return merged
            .catch { failure ->
                if (failure is CancellationException) throw failure
                val error = FirestoreWriteErrorMapper.map(failure)
                logger.error(
                    feature = FEATURE,
                    operation = OPERATION,
                    event = "region_counts_listen_failed",
                    error = error,
                    attributes = mapOf("exception" to (failure::class.simpleName ?: "unknown")),
                )
                emit(RegionCountsUpdate.Failed(error))
            }
    }

    private fun listen(query: Query, limit: Int): Flow<RegionCountsUpdate.Loaded> =
        query.snapshots(includeMetadataChanges = true).map { snapshot ->
            RegionCountsUpdate.Loaded(
                counts = snapshot.documents.mapNotNull { it.toRegionCount() },
                isFromCache = snapshot.metadata.isFromCache,
                isTruncated = snapshot.documents.size >= limit,
            )
        }

    // A malformed doc is skipped, not fatal: one bad bucket must not blank the zoomed-out map.
    private fun DocumentSnapshot.toRegionCount(): RegionCount? = try {
        data(RegionCountDto.serializer()).toDomainOrNull(id) ?: skipped(null)
    } catch (failure: SerializationException) {
        skipped(failure)
    } catch (failure: IllegalArgumentException) {
        skipped(failure)
    }

    private fun skipped(failure: Exception?): RegionCount? {
        logger.warn(
            feature = FEATURE,
            operation = OPERATION,
            event = "region_count_skipped",
            error = AppError.ValidationFailed("region_count"),
            attributes = mapOf("exception" to (failure?.let { it::class.simpleName } ?: "invalid")),
        )
        return null
    }

    internal companion object {
        /** Cells de-duplicated (prefixes don't overlap, but a world and a cell listener never share a result either). */
        fun merge(parts: List<RegionCountsUpdate.Loaded>) = RegionCountsUpdate.Loaded(
            counts = parts.flatMap { it.counts }.distinctBy { it.cell },
            isFromCache = parts.any { it.isFromCache },
            isTruncated = parts.any { it.isTruncated },
        )

        /** A cover prefix holds at most 32 cells of the next level down (and 1024 two down, never asked for). */
        const val CELL_LIMIT = 100
        const val WORLD_LIMIT = 300
        private const val COLLECTION = "region_counts"
        private const val FEATURE = "map"
        private const val OPERATION = "observe_region_counts"
    }
}
