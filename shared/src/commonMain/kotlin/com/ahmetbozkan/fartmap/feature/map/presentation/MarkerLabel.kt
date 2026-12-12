package com.ahmetbozkan.fartmap.feature.map.presentation

import androidx.compose.runtime.Composable
import com.ahmetbozkan.fartmap.core.design.components.BubbleSize
import com.ahmetbozkan.fartmap.core.design.components.OFFICIAL_MARKER_GLYPH
import com.ahmetbozkan.fartmap.core.design.components.avatarGlyph
import com.ahmetbozkan.fartmap.core.domain.fart.MapFart
import com.ahmetbozkan.fartmap.core.domain.location.DeviceLocation
import com.ahmetbozkan.fartmap.core.domain.map.RegionBubble
import com.ahmetbozkan.fartmap.core.platform.MapMarker
import com.ahmetbozkan.fartmap.core.platform.MarkerStyle
import com.ahmetbozkan.fartmap.core.presentation.fart.AgeUnit
import com.ahmetbozkan.fartmap.core.presentation.fart.agoText
import com.ahmetbozkan.fartmap.core.presentation.fart.fartAge
import com.ahmetbozkan.fartmap.feature.map.domain.FartCluster
import com.ahmetbozkan.fartmap.resources.Res
import com.ahmetbozkan.fartmap.resources.map_age_within_hour
import com.ahmetbozkan.fartmap.resources.map_count_thousands
import com.ahmetbozkan.fartmap.resources.map_marker_label
import com.ahmetbozkan.fartmap.resources.map_marker_label_own
import com.ahmetbozkan.fartmap.resources.map_marker_official
import com.ahmetbozkan.fartmap.resources.map_marker_official_plain
import org.jetbrains.compose.resources.stringResource

/**
 * The marker the host draws for [this] fart: same id and (public) point, the pending flag (`MapScreen.md` pending
 * style), and [pendingLabel] (the label with its "posting" state, from a translatable pattern) while pending, so the
 * state isn't carried by opacity alone. An official landmark gets the gold look with [officialTag]; any other fart
 * the author's avatar in its flavor ring, glowing when it is the user's own.
 */
fun MapFart.toMarker(label: String, pendingLabel: String, uid: String?, officialTag: String): MapMarker = MapMarker(
    id = id,
    lat = lat,
    lng = lng,
    contentDescription = if (isPending) pendingLabel else label,
    style = if (isOfficial) {
        MarkerStyle.Official(glyph = OFFICIAL_MARKER_GLYPH, tag = officialTag)
    } else {
        MarkerStyle.Fart(
            glyph = avatarGlyph(avatarId),
            flavorStep = flavorLevel,
            mine = uid != null && authorUid == uid
        )
    },
    isPending = isPending,
)

/** A cluster's number bubble; [label] is its formatted count, [description] its screen-reader count. */
fun FartCluster.toMarker(label: String, description: String): MapMarker =
    MapMarker(
        id = id,
        lat = lat,
        lng = lng,
        contentDescription = description,
        style = MarkerStyle.Cluster(count, label)
    )

/** A region bubble at its cell centre, sized by its count. */
fun RegionBubble.toMarker(label: String, description: String): MapMarker = MapMarker(
    id = id,
    lat = lat,
    lng = lng,
    contentDescription = description,
    style = MarkerStyle.Region(label, BubbleSize.forCount(count)),
)

/** The you-are-here dot: the user's own fix, shown only to them. Its id can't collide with a fart id. */
fun DeviceLocation.toMeMarker(description: String): MapMarker =
    MapMarker(id = ME_MARKER_ID, lat = lat, lng = lng, contentDescription = description, style = MarkerStyle.Me)

const val ME_MARKER_ID = "you-are-here:"

/**
 * The marker's screen-reader label (`DesignSpecification.md` a11y): flavor and an hour-level age ("less than an hour
 * ago", never "now": ADR-0019, journey decision 6), "Your …" for the user's own; an official landmark reads "Fart Map
 * Official: [its text]". The username joins when the detail sheet loads the author. Never coordinates.
 */
@Composable
fun MapFart.markerLabel(uid: String?, nowEpochMs: Long): String {
    if (isOfficial) {
        val text = description
        return if (text != null) {
            stringResource(Res.string.map_marker_official, text)
        } else {
            stringResource(Res.string.map_marker_official_plain)
        }
    }
    val age = fartAge(nowEpochMs, timestampEpochMs)
    val agoText = if (age.unit == AgeUnit.JUST_NOW || age.unit == AgeUnit.MINUTES) {
        stringResource(Res.string.map_age_within_hour)
    } else {
        age.agoText()
    }
    val label = if (uid != null && authorUid == uid) Res.string.map_marker_label_own else Res.string.map_marker_label
    return stringResource(label, flavorLevel, agoText)
}

/** A count as a bubble shows it: as is below a thousand, then "1.2k" (one decimal, dropped when zero). */
@Composable
fun compactCount(count: Int): String {
    if (count < THOUSAND) return count.toString()
    val tenths = count / (THOUSAND / TENTHS)
    val whole = tenths / TENTHS
    val rest = tenths % TENTHS
    val number = if (rest == 0 || whole >= TENTHS * TENTHS) whole.toString() else "$whole.$rest" // strings-ok: digits
    return stringResource(Res.string.map_count_thousands, number)
}

private const val THOUSAND = 1000
private const val TENTHS = 10
