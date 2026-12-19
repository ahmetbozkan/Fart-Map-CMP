package com.ahmetbozkan.fartmap.core.platform

import com.ahmetbozkan.fartmap.core.domain.share.ShareTarget
import com.ahmetbozkan.fartmap.core.observability.AppResult
import kotlinx.coroutines.flow.Flow

/**
 * The OS share sheet and the gallery, for the share card (`share-fart` epic decisions 4, 10; ADR-0008).
 * Android: a FileProvider URI through the chooser, MediaStore for saving. iOS: `UIActivityViewController`, Photos.
 * Never throws: failures come back as an [AppResult.Failure].
 */
interface ShareSheet {
    /**
     * Opens the system share sheet with [png] (the card) and [text]. Success means the sheet opened; what the user
     * picked arrives later on [completions], and a cancelled sheet sends nothing.
     */
    suspend fun share(png: ByteArray, text: String): AppResult<Unit>

    /**
     * One value per share that reached a target, bucketed (never a raw package or activity id). iOS reports a
     * completed share; Android can only report the app picked in the chooser, not whether the post went out.
     */
    val completions: Flow<ShareTarget>

    /**
     * Saves [png] to the gallery (Android `Pictures/Fart Map`, iOS Photos). Asks for access in context where the OS
     * needs it (iOS add-only Photos, Android 9 and older storage); a refusal is
     * [com.ahmetbozkan.fartmap.core.observability.AppError.PermissionDenied].
     */
    suspend fun saveToGallery(png: ByteArray): AppResult<Unit>
}
