package com.ahmetbozkan.fartmap.firebase.map

import com.ahmetbozkan.fartmap.core.domain.map.RegionCount
import com.ahmetbozkan.fartmap.core.domain.map.RegionCountsUpdate
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** DataContracts §3.19: `region_counts/{cell}` as the client reads it. */
class RegionCountDtoTest {
    private val json = Json { ignoreUnknownKeys = true }

    private fun decode(raw: String) = json.decodeFromString(RegionCountDto.serializer(), raw)

    @Test
    fun everyFieldMapsAndServerBookkeepingIsIgnored() {
        val doc = decode(
            """{"level": 4, "cell": "sxk9", "center_lat": 41.04, "center_lng": 28.96,
                "days": {"2026-12-11": 3, "2026-12-12": 5}, "updated_at": {"seconds": 1}}""",
        )

        assertEquals(
            RegionCount("sxk9", 4, 41.04, 28.96, mapOf("2026-12-11" to 3, "2026-12-12" to 5)),
            doc.toDomainOrNull("sxk9"),
        )
    }

    @Test
    fun theDocIdIsTheCell() {
        val doc = decode("""{"level": 3, "cell": "zzz", "center_lat": 41.0, "center_lng": 29.0}""")

        assertEquals("sxk", doc.toDomainOrNull("sxk")?.cell)
        assertEquals(emptyMap(), doc.toDomainOrNull("sxk")?.days)
    }

    @Test
    fun aDocThatCanNotBeDrawnHonestlyIsDropped() {
        // Level doesn't match the id's length.
        assertNull(decode("""{"level": 4, "center_lat": 41.0, "center_lng": 29.0}""").toDomainOrNull("sxk"))
        // A level the map never draws, even when it matches the id.
        assertNull(decode("""{"level": 5, "center_lat": 41.0, "center_lng": 29.0}""").toDomainOrNull("sxk9z"))
        // No centre, or one off the globe.
        assertNull(decode("""{"level": 3}""").toDomainOrNull("sxk"))
        assertNull(decode("""{"level": 3, "center_lat": 91.0, "center_lng": 29.0}""").toDomainOrNull("sxk"))
        assertNull(decode("""{"level": 3, "center_lat": 41.0, "center_lng": 181.0}""").toDomainOrNull("sxk"))
    }

    @Test
    fun listenerResultsMergeByCellCachedOrTruncatedIfAnyIs() {
        val a = RegionCount("sxk9", 4, 41.0, 28.9, emptyMap())
        val b = RegionCount("sxk3", 4, 40.8, 29.1, emptyMap())

        val merged = FirestoreRegionCountRepository.merge(
            listOf(
                RegionCountsUpdate.Loaded(listOf(a), isFromCache = true),
                RegionCountsUpdate.Loaded(listOf(a, b), isFromCache = false, isTruncated = true),
            ),
        )

        assertEquals(RegionCountsUpdate.Loaded(listOf(a, b), isFromCache = true, isTruncated = true), merged)
    }
}
