package com.ahmetbozkan.fartmap.core.domain.fart

import com.ahmetbozkan.fartmap.core.domain.visibility.VisibilityMode

/**
 * A fart Log Fart has just handed to the write path, as the map needs it to show the new marker (STORY-01-04-02).
 * [publicLat]/[publicLng] are the fuzzed public point (`LocationFuzzer.project`), where the marker is drawn: the precise
 * point never leaves the Log Fart screen. [queuedOffline]: the device had no connection at hand-off, so the write waits
 * in Firestore's queue. [avatarId] and [flavorStep] (1–5) are what the confirmation's marker drop and card show;
 * with [intensity] (0.0–1.0), [description] and [loggedAtEpochMs] they are what the card's Share draws (share-fart).
 */
data class LoggedFart(
    val fartId: String,
    val publicLat: Double,
    val publicLng: Double,
    val visibility: VisibilityMode,
    val queuedOffline: Boolean,
    val avatarId: String,
    val flavorStep: Int,
    val intensity: Double = 0.0,
    val description: String? = null,
    val loggedAtEpochMs: Long = 0L,
)
