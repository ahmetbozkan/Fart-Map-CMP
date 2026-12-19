package com.ahmetbozkan.fartmap.core.presentation.fart

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import com.ahmetbozkan.fartmap.core.design.Spacing
import com.ahmetbozkan.fartmap.core.design.components.FartSnackbar
import com.ahmetbozkan.fartmap.core.domain.fart.MapFart
import com.ahmetbozkan.fartmap.core.domain.share.ShareSubject
import com.ahmetbozkan.fartmap.core.domain.share.ShareSurface
import com.ahmetbozkan.fartmap.core.presentation.share.SharePreviewRoute
import com.ahmetbozkan.fartmap.resources.Res
import com.ahmetbozkan.fartmap.resources.share_shared
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** The fart sheet's share flow (share-fart chunk 3): which fart's preview is open, and where its "shared" line shows. */
@Stable
internal class FartShareState {
    var sharing by mutableStateOf<MapFart?>(null)
    val snackbar = SnackbarHostState()
}

@Composable
internal fun rememberFartShareState(): FartShareState = remember { FartShareState() }

/** Share is offered only on your own fart that isn't hidden, and never on an official marker (decisions 1–2). */
internal fun MapFart.isShareableBy(uid: String?): Boolean {
    val mine = uid != null && authorUid == uid
    return mine && !isHidden && !isOfficial
}

/** The same actions with [Share] wired to [onShare] when [fart] is shareable by [uid]. */
internal fun FartSheetActions.withShare(fart: MapFart, uid: String?, onShare: () -> Unit) =
    if (fart.isShareableBy(uid)) copy(onShare = onShare) else this

/** The "Out in the wild" line after a share, above the strip [bottomInset] covers. */
@Composable
internal fun FartShareSnackbar(state: FartShareState, bottomInset: Dp) {
    SnackbarHost(state.snackbar, modifier = Modifier.padding(bottom = bottomInset)) { data ->
        FartSnackbar(message = data.visuals.message, modifier = Modifier.padding(Spacing.screenEdge))
    }
}

/** The share preview while one is open; a new open is a new composition, so a fresh ViewModel. */
@Composable
internal fun FartSharePreview(state: FartShareState) {
    // Before the early return, so a line launched as the preview closes isn't cancelled with it.
    val scope = rememberCoroutineScope()
    val sharedLine = stringResource(Res.string.share_shared)
    val fart = state.sharing ?: return
    SharePreviewRoute(
        subject = fart.toShareSubject(),
        surface = ShareSurface.DETAIL,
        onDismiss = { state.sharing = null },
        onShareComplete = { scope.launch { state.snackbar.showSnackbar(sharedLine) } },
    )
}

private fun MapFart.toShareSubject() = ShareSubject(
    avatarId = avatarId,
    flavorStep = flavorLevel,
    intensity = intensity,
    description = description,
    loggedAtEpochMs = timestampEpochMs,
)
