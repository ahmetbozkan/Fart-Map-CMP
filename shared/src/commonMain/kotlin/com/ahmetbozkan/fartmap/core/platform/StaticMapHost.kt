package com.ahmetbozkan.fartmap.core.platform

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.ahmetbozkan.fartmap.core.domain.location.MapCamera
import com.ahmetbozkan.fartmap.core.domain.location.MapLeash
import com.ahmetbozkan.fartmap.core.domain.location.MapViewport
import kotlinx.coroutines.flow.Flow

/** A flat stand-in for the native map, for previews and tests: no SDK, no Koin, no callbacks fired. */
object StaticMapHost : MapHost {
    @Composable
    override fun Content(
        markers: List<MapMarker>,
        initialCamera: MapCamera,
        cameraMoves: Flow<MapCamera>,
        onMarkerTap: (markerId: String) -> Unit,
        onMapTap: () -> Unit,
        onCameraMove: () -> Unit,
        onCameraIdle: (viewport: MapViewport, camera: MapCamera) -> Unit,
        interactive: Boolean,
        leash: MapLeash?,
        modifier: Modifier,
    ) {
        Box(modifier.background(MaterialTheme.colorScheme.surfaceVariant))
    }
}
