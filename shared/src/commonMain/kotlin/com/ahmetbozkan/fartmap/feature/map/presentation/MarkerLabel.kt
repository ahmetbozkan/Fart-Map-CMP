package com.ahmetbozkan.fartmap.feature.map.presentation

import androidx.compose.runtime.Composable
import com.ahmetbozkan.fartmap.core.domain.fart.MapFart
import com.ahmetbozkan.fartmap.core.platform.MapMarker
import com.ahmetbozkan.fartmap.core.presentation.fart.agoText
import com.ahmetbozkan.fartmap.core.presentation.fart.fartAge
import com.ahmetbozkan.fartmap.resources.Res
import com.ahmetbozkan.fartmap.resources.map_marker_label
import com.ahmetbozkan.fartmap.resources.map_marker_label_own
import org.jetbrains.compose.resources.stringResource

/**
 * The marker the host draws for [this] fart: same id and (public) point, the pending flag (`MapScreen.md` pending
 * style), and [pendingLabel] (the label with its "posting" state, from a translatable pattern) while pending, so the
 * state isn't carried by opacity alone.
 */
fun MapFart.toMarker(label: String, pendingLabel: String): MapMarker = MapMarker(
    id = id,
    lat = lat,
    lng = lng,
    contentDescription = if (isPending) pendingLabel else label,
    isPending = isPending,
)

/**
 * The marker's screen-reader label (`DesignSpecification.md` a11y): flavor and age, "Your …" for the user's own.
 * The username joins when the detail sheet loads the author (EPIC-01-05). Never coordinates.
 */
@Composable
fun MapFart.markerLabel(uid: String?, nowEpochMs: Long): String {
    val agoText = fartAge(nowEpochMs, timestampEpochMs).agoText()
    val label = if (uid != null && authorUid == uid) Res.string.map_marker_label_own else Res.string.map_marker_label
    return stringResource(label, flavorLevel, agoText)
}
