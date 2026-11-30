package com.ahmetbozkan.fartmap.core.domain.location

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Where the map last looked, in memory only (a Koin single). The Map tab writes it on every camera idle; the Social
 * tab reads it when there is no device fix (STORY-01-07-07). Null until the map reports a camera. Never logged.
 */
class LastMapCamera {
    private val current = MutableStateFlow<MapCamera?>(null)
    val camera: StateFlow<MapCamera?> = current.asStateFlow()

    fun update(camera: MapCamera) {
        current.value = camera
    }
}
