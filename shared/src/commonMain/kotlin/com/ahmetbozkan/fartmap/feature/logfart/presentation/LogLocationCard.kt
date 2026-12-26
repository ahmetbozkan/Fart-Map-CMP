package com.ahmetbozkan.fartmap.feature.logfart.presentation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.ahmetbozkan.fartmap.core.design.Spacing
import com.ahmetbozkan.fartmap.core.design.components.ButtonSize
import com.ahmetbozkan.fartmap.core.design.components.ButtonVariant
import com.ahmetbozkan.fartmap.core.design.components.FartButton
import com.ahmetbozkan.fartmap.core.domain.location.DeviceLocation
import com.ahmetbozkan.fartmap.core.domain.location.MapCamera
import com.ahmetbozkan.fartmap.core.platform.MapHost
import com.ahmetbozkan.fartmap.resources.Res
import com.ahmetbozkan.fartmap.resources.ic_pin
import com.ahmetbozkan.fartmap.resources.log_adjust
import com.ahmetbozkan.fartmap.resources.log_loc_approx_body
import com.ahmetbozkan.fartmap.resources.log_loc_approx_title
import com.ahmetbozkan.fartmap.resources.log_loc_ask_body
import com.ahmetbozkan.fartmap.resources.log_loc_ask_title
import com.ahmetbozkan.fartmap.resources.log_loc_blocked_body
import com.ahmetbozkan.fartmap.resources.log_loc_blocked_title
import com.ahmetbozkan.fartmap.resources.log_loc_found_body
import com.ahmetbozkan.fartmap.resources.log_loc_found_title
import com.ahmetbozkan.fartmap.resources.log_loc_locating_body
import com.ahmetbozkan.fartmap.resources.log_loc_locating_title
import com.ahmetbozkan.fartmap.resources.log_loc_moved_body
import com.ahmetbozkan.fartmap.resources.log_loc_moved_title
import com.ahmetbozkan.fartmap.resources.log_loc_services_off_body
import com.ahmetbozkan.fartmap.resources.log_loc_services_off_title
import com.ahmetbozkan.fartmap.resources.log_loc_timeout_body
import com.ahmetbozkan.fartmap.resources.log_loc_timeout_title
import com.ahmetbozkan.fartmap.resources.log_open_settings
import com.ahmetbozkan.fartmap.resources.log_thumbnail
import com.ahmetbozkan.fartmap.resources.log_try_again
import com.ahmetbozkan.fartmap.resources.log_turn_on_precise
import com.ahmetbozkan.fartmap.resources.log_use_my_location
import kotlinx.coroutines.flow.emptyFlow
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

/** What the location card says, and the one button it offers, for each location state. */
private data class LocationCopy(val title: StringResource, val body: StringResource, val button: LocationButton?)

private enum class LocationButton { USE_MY_LOCATION, OPEN_SETTINGS, TRY_AGAIN, ADJUST, TURN_ON_PRECISE }

private fun LogFartState.locationCopy(): LocationCopy = when (val step = location) {
    LocationStep.Locating -> LocationCopy(Res.string.log_loc_locating_title, Res.string.log_loc_locating_body, null)
    is LocationStep.Missing -> when (step.reason) {
        MissingReason.NEEDS_PERMISSION ->
            LocationCopy(Res.string.log_loc_ask_title, Res.string.log_loc_ask_body, LocationButton.USE_MY_LOCATION)
        MissingReason.BLOCKED ->
            LocationCopy(
                Res.string.log_loc_blocked_title,
                Res.string.log_loc_blocked_body,
                LocationButton.OPEN_SETTINGS
            )
        MissingReason.SERVICES_OFF -> LocationCopy(
            Res.string.log_loc_services_off_title,
            Res.string.log_loc_services_off_body,
            LocationButton.OPEN_SETTINGS,
        )
        MissingReason.UNAVAILABLE ->
            LocationCopy(Res.string.log_loc_timeout_title, Res.string.log_loc_timeout_body, LocationButton.TRY_AGAIN)
    }
    is LocationStep.Resolved -> when {
        step.source == LocationSource.PIN ->
            LocationCopy(Res.string.log_loc_moved_title, Res.string.log_loc_moved_body, LocationButton.ADJUST)
        isApproximate -> LocationCopy(
            Res.string.log_loc_approx_title,
            Res.string.log_loc_approx_body,
            LocationButton.TURN_ON_PRECISE,
        )
        else -> LocationCopy(Res.string.log_loc_found_title, Res.string.log_loc_found_body, LocationButton.ADJUST)
    }
}

private val locationButtonText: Map<LocationButton, StringResource> = mapOf(
    LocationButton.USE_MY_LOCATION to Res.string.log_use_my_location,
    LocationButton.OPEN_SETTINGS to Res.string.log_open_settings,
    LocationButton.TRY_AGAIN to Res.string.log_try_again,
    LocationButton.ADJUST to Res.string.log_adjust,
    LocationButton.TURN_ON_PRECISE to Res.string.log_turn_on_precise,
)

private fun LocationButton.action(): LogFartAction = when (this) {
    LocationButton.USE_MY_LOCATION, LocationButton.TRY_AGAIN -> LogFartAction.UseMyLocation
    LocationButton.OPEN_SETTINGS -> LogFartAction.OpenSettings
    LocationButton.ADJUST -> LogFartAction.StartAdjust
    LocationButton.TURN_ON_PRECISE -> LogFartAction.TurnOnPrecise
}

/**
 * The location card (log-sheet decision 2): a non-interactive thumbnail with the pin when there is a point, a status
 * line and one button. Never coordinate text. An approximate fix can still be adjusted from the map once precise is
 * on; until then the card offers "Turn on precise".
 */
@Composable
internal fun LocationCard(state: LogFartState, mapHost: MapHost, onAction: (LogFartAction) -> Unit) {
    val copy = state.locationCopy()
    val point = (state.location as? LocationStep.Resolved)?.point
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.fillMaxWidth()) {
            if (point != null) Thumbnail(point = point, mapHost = mapHost)
            Row(
                modifier = Modifier.fillMaxWidth().padding(Spacing.cardPadding),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = stringResource(copy.title), style = MaterialTheme.typography.titleSmall)
                    Text(
                        text = stringResource(copy.body),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                copy.button?.let { button ->
                    FartButton(
                        text = stringResource(locationButtonText.getValue(button)),
                        onClick = { onAction(button.action()) },
                        variant = ButtonVariant.Secondary,
                        size = ButtonSize.Small,
                        enabled = state.isEditable,
                    )
                }
            }
        }
    }
}

/** The user's own point at neighbourhood zoom, no gestures; the centre pin marks the spot. */
@Composable
private fun Thumbnail(point: DeviceLocation, mapHost: MapHost) {
    val description = stringResource(Res.string.log_thumbnail)
    Box(
        modifier = Modifier.fillMaxWidth().height(Spacing.mapThumbnailHeight)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        key(point) {
            mapHost.Content(
                markers = emptyList(),
                initialCamera = MapCamera(point.lat, point.lng, THUMBNAIL_ZOOM),
                cameraMoves = emptyFlow(),
                onMarkerTap = {},
                onMapTap = {},
                onCameraMove = {},
                onCameraIdle = { _, _ -> },
                interactive = false,
                leash = null,
                modifier = Modifier.fillMaxSize(),
            )
        }
        CenterPin()
    }
}

/** Centred in its parent and lifted by its own height, so the pin's tip (the icon's bottom) marks the centre. */
@Composable
internal fun CenterPin(modifier: Modifier = Modifier) {
    Icon(
        painter = painterResource(Res.drawable.ic_pin),
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
        modifier = modifier.padding(bottom = Spacing.huge).size(Spacing.huge),
    )
}

private const val THUMBNAIL_ZOOM = 15f
