package com.ahmetbozkan.fartmap.core.fakes

import com.ahmetbozkan.fartmap.core.domain.share.ShareTarget
import com.ahmetbozkan.fartmap.core.observability.AppResult
import com.ahmetbozkan.fartmap.core.platform.ShareSheet
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow

/** Records what was shared or saved; [shareResult] and [saveResult] script the outcome, [complete] reports a target. */
class FakeShareSheet : ShareSheet {
    val shared = mutableListOf<Pair<ByteArray, String>>()
    val saved = mutableListOf<ByteArray>()
    var shareResult: AppResult<Unit> = AppResult.Success(Unit)
    var saveResult: AppResult<Unit> = AppResult.Success(Unit)

    /** When set, opening the sheet waits for it, as the real one does until the sheet is up. */
    var shareGate: CompletableDeferred<Unit>? = null

    /** When set, a save waits for it, so a test can see the saving state. */
    var saveGate: CompletableDeferred<Unit>? = null
    private val targets = MutableSharedFlow<ShareTarget>(extraBufferCapacity = 8)

    override val completions: Flow<ShareTarget> = targets

    override suspend fun share(png: ByteArray, text: String): AppResult<Unit> {
        shared += png to text
        shareGate?.await()
        return shareResult
    }

    override suspend fun saveToGallery(png: ByteArray): AppResult<Unit> {
        saved += png
        saveGate?.await()
        return saveResult
    }

    fun complete(target: ShareTarget) {
        targets.tryEmit(target)
    }
}
