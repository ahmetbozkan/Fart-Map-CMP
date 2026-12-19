package com.ahmetbozkan.fartmap.core.presentation.share

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.min
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ahmetbozkan.fartmap.core.design.FartMapTheme
import com.ahmetbozkan.fartmap.core.design.Spacing
import com.ahmetbozkan.fartmap.core.design.components.ButtonSize
import com.ahmetbozkan.fartmap.core.design.components.ButtonVariant
import com.ahmetbozkan.fartmap.core.design.components.FartButton
import com.ahmetbozkan.fartmap.core.design.components.FartIconButton
import com.ahmetbozkan.fartmap.core.design.components.FartSnackbar
import com.ahmetbozkan.fartmap.core.design.components.Skeleton
import com.ahmetbozkan.fartmap.core.domain.share.ShareCardContent
import com.ahmetbozkan.fartmap.core.domain.share.ShareSubject
import com.ahmetbozkan.fartmap.core.domain.share.ShareSurface
import com.ahmetbozkan.fartmap.core.domain.share.ShareText
import com.ahmetbozkan.fartmap.core.domain.share.StoreLinks
import com.ahmetbozkan.fartmap.core.observability.AppResult
import com.ahmetbozkan.fartmap.core.presentation.fart.IntensityWord
import com.ahmetbozkan.fartmap.core.presentation.fart.label
import com.ahmetbozkan.fartmap.resources.Res
import com.ahmetbozkan.fartmap.resources.share_failed
import com.ahmetbozkan.fartmap.resources.share_open_settings
import com.ahmetbozkan.fartmap.resources.share_preview_close
import com.ahmetbozkan.fartmap.resources.share_preview_drawing
import com.ahmetbozkan.fartmap.resources.share_preview_save
import com.ahmetbozkan.fartmap.resources.share_preview_share
import com.ahmetbozkan.fartmap.resources.share_preview_title
import com.ahmetbozkan.fartmap.resources.share_render_failed_body
import com.ahmetbozkan.fartmap.resources.share_render_failed_title
import com.ahmetbozkan.fartmap.resources.share_retry
import com.ahmetbozkan.fartmap.resources.share_save_denied
import com.ahmetbozkan.fartmap.resources.share_save_failed
import com.ahmetbozkan.fartmap.resources.share_text_lead
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf
import kotlin.random.Random

/**
 * The share preview over the current screen (`share-fart` screens/share-preview.md). Its ViewModel lives exactly as
 * long as this call is composed: each open gets a fresh one (and its own `share_card_previewed`), and a closed preview
 * stops listening for share completions. After the OS reports a target it calls [onShareComplete] and then
 * [onDismiss]; the host shows the "Out in the wild" line.
 */
@Composable
fun SharePreviewRoute(
    subject: ShareSubject,
    surface: ShareSurface,
    onDismiss: () -> Unit,
    onShareComplete: () -> Unit,
) {
    val owner = rememberPreviewViewModelOwner()
    val viewModel: SharePreviewViewModel = koinViewModel(viewModelStoreOwner = owner) {
        parametersOf(subject, surface)
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val capture = rememberShareCardCaptureState()
    val snackbar = remember { SnackbarHostState() }
    PreviewEvents(viewModel, snackbar, onDismiss, onShareComplete)
    CaptureEffect(state, capture, viewModel::onAction)
    val shareText = state.content?.let { shareText(it) }
    SharePreviewSheet(
        state = state,
        capture = capture,
        snackbar = snackbar,
        onShare = { shareText?.let { viewModel.onAction(SharePreviewAction.Share(it)) } },
        onSave = { viewModel.onAction(SharePreviewAction.Save) },
        onRetry = { viewModel.onAction(SharePreviewAction.Retry) },
        onDismiss = onDismiss,
    )
}

/** A ViewModel store for one open preview, cleared when the preview leaves the composition. */
@Composable
private fun rememberPreviewViewModelOwner(): ViewModelStoreOwner {
    val owner = remember {
        object : ViewModelStoreOwner {
            override val viewModelStore = ViewModelStore()
        }
    }
    DisposableEffect(owner) { onDispose { owner.viewModelStore.clear() } }
    return owner
}

@Composable
private fun PreviewEvents(
    viewModel: SharePreviewViewModel,
    snackbar: SnackbarHostState,
    onDismiss: () -> Unit,
    onShareComplete: () -> Unit,
) {
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    val currentOnShareComplete by rememberUpdatedState(onShareComplete)
    val savedMessage = savedToGalleryMessage
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                SharePreviewEvent.Shared -> {
                    currentOnShareComplete()
                    currentOnDismiss()
                }
                SharePreviewEvent.Saved -> launch { snackbar.showSnackbar(getString(savedMessage)) }
                SharePreviewEvent.SaveDenied -> launch {
                    val result = snackbar.showSnackbar(
                        message = getString(Res.string.share_save_denied),
                        actionLabel = getString(Res.string.share_open_settings),
                    )
                    if (result == SnackbarResult.ActionPerformed) viewModel.onAction(SharePreviewAction.OpenSettings)
                }
                SharePreviewEvent.SaveFailed -> launch {
                    snackbar.showSnackbar(
                        getString(Res.string.share_save_failed)
                    )
                }
                SharePreviewEvent.ShareFailed -> launch { snackbar.showSnackbar(getString(Res.string.share_failed)) }
            }
        }
    }
}

/**
 * Captures the card for each render attempt, once the layer holds that attempt's draw. Two more frames let late
 * layout (a font that loads after the first frame) settle before the read.
 */
@Composable
private fun CaptureEffect(
    state: SharePreviewState,
    capture: ShareCardCaptureState,
    onAction: (SharePreviewAction) -> Unit,
) {
    val content = state.content
    val attempt = state.renderAttempt
    val currentOnAction by rememberUpdatedState(onAction)
    LaunchedEffect(attempt, content) {
        if (content == null) return@LaunchedEffect
        withFrameNanos { }
        withFrameNanos { }
        currentOnAction(captureAction(capture, attempt))
    }
}

@Suppress("SwallowedException", "TooGenericExceptionCaught") // mapped to CaptureFailed: logged, retry offered
private suspend fun captureAction(capture: ShareCardCaptureState, attempt: Int): SharePreviewAction = try {
    when (val png = capture.capturePng(drawTag = attempt)) {
        is AppResult.Success -> SharePreviewAction.Captured(attempt, png.value)
        is AppResult.Failure -> SharePreviewAction.CaptureFailed(attempt)
    }
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (failure: Exception) {
    SharePreviewAction.CaptureFailed(attempt)
}

/** The lead line in the user's language plus the store links (ADR-0035). */
@Composable
private fun shareText(content: ShareCardContent): String {
    val word = stringResource(IntensityWord.of(content.intensityPercent).label())
    val lead = stringResource(Res.string.share_text_lead, word)
    return ShareText.build(lead = lead, appStoreUrl = StoreLinks.appStoreUrl(StoreLinks.APP_STORE_ID))
}

/** "Saved to your Photos" on iOS, "Saved to your Gallery" on Android. */
internal expect val savedToGalleryMessage: StringResource

@OptIn(ExperimentalMaterial3Api::class)
@Suppress("LongParameterList") // the state plus each control's action
@Composable
fun SharePreviewSheet(
    state: SharePreviewState,
    capture: ShareCardCaptureState,
    snackbar: SnackbarHostState,
    onShare: () -> Unit,
    onSave: () -> Unit,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = modifier,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Box {
            SharePreviewContent(state, capture, onShare, onSave, onRetry, onDismiss)
            SnackbarHost(
                hostState = snackbar,
                modifier = Modifier.align(Alignment.BottomCenter).padding(Spacing.screenEdge),
            ) { data ->
                FartSnackbar(
                    message = data.visuals.message,
                    actionText = data.visuals.actionLabel,
                    onAction = { data.performAction() },
                )
            }
        }
    }
}

@Suppress("LongParameterList") // the state plus each control's action
@Composable
private fun SharePreviewContent(
    state: SharePreviewState,
    capture: ShareCardCaptureState,
    onShare: () -> Unit,
    onSave: () -> Unit,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val cardHeight = maxHeight * CARD_HEIGHT_SHARE
        val cardWidth = min(maxWidth - Spacing.screenEdge * 2, cardHeight * CARD_ASPECT)
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.screenEdge).padding(bottom = Spacing.xl),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = stringResource(Res.string.share_preview_title),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f).semantics { heading() },
                )
                FartIconButton(
                    icon = CLOSE_GLYPH,
                    contentDescription = stringResource(Res.string.share_preview_close),
                    onClick = onDismiss,
                )
            }
            CardStage(state = state, capture = capture, width = cardWidth, onRetry = onRetry)
            FartButton(
                text = stringResource(Res.string.share_preview_share),
                onClick = onShare,
                modifier = Modifier.fillMaxWidth(),
                enabled = state.canAct,
            )
            FartButton(
                text = stringResource(Res.string.share_preview_save),
                onClick = onSave,
                modifier = Modifier.fillMaxWidth(),
                variant = ButtonVariant.Secondary,
                enabled = state.canAct && !state.saving,
                loading = state.saving,
                leading = SAVE_GLYPH,
            )
        }
    }
}

/** The card at [width] × 16:9 of it, under a shimmer while it draws, or the stage-fright block if it failed. */
@Composable
private fun CardStage(state: SharePreviewState, capture: ShareCardCaptureState, width: Dp, onRetry: () -> Unit) {
    val rotation = remember { Random.nextFloat() * MAP_ROTATION_RANGE - MAP_ROTATION_RANGE / 2 }
    val drawing = stringResource(Res.string.share_preview_drawing)
    Box(
        modifier = Modifier
            .size(width = width, height = width / CARD_ASPECT)
            .background(MaterialTheme.colorScheme.surfaceContainer, MaterialTheme.shapes.large),
    ) {
        val content = state.content
        if (content != null) {
            ShareCardImage(
                content = content,
                mapRotation = rotation,
                state = capture,
                modifier = Modifier.fillMaxSize(),
                drawTag = state.renderAttempt,
            )
        }
        when {
            content == null || state.render == CardRender.DRAWING -> Skeleton(
                Modifier.fillMaxSize().semantics { contentDescription = drawing },
            )
            state.render == CardRender.FAILED -> RenderFailed(onRetry)
            else -> Unit
        }
    }
}

@Composable
private fun RenderFailed(onRetry: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(Spacing.xxl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.md, Alignment.CenterVertically),
    ) {
        Text(FAILED_GLYPH, style = MaterialTheme.typography.displaySmall)
        Text(
            text = stringResource(Res.string.share_render_failed_title),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
        )
        Text(
            text = stringResource(Res.string.share_render_failed_body),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        FartButton(
            text = stringResource(Res.string.share_retry),
            onClick = onRetry,
            variant = ButtonVariant.Tonal,
            size = ButtonSize.Small,
        )
    }
}

private const val CLOSE_GLYPH = "✕" // strings-ok: decorative glyph; the button has a content description
private const val SAVE_GLYPH = "⤓" // strings-ok: decorative glyph beside the label
private const val FAILED_GLYPH = "🫣" // strings-ok: decorative emoji
private const val CARD_ASPECT = 9f / 16f

/** The card takes at most this share of the sheet's available height, leaving room for the buttons. */
private const val CARD_HEIGHT_SHARE = 0.62f
private const val MAP_ROTATION_RANGE = 40f

private val previewContent = ShareCardContent(
    avatar = "🦝", // strings-ok: preview data
    flavorStep = 4,
    intensityPercent = 72,
    caption = "Elevator. 14th floor. Doors open on 9. I stayed in.", // strings-ok: preview data
    displayName = "GassyRaccoon", // strings-ok: preview data
    streakDays = 12,
    day = LocalDate(2026, 12, 19),
)

@Preview
@Composable
private fun SharePreviewReadyPreview() = FartMapTheme {
    SharePreviewContent(
        state = SharePreviewState(content = previewContent, render = CardRender.READY),
        capture = rememberShareCardCaptureState(),
        onShare = {},
        onSave = {},
        onRetry = {},
        onDismiss = {},
    )
}

@Preview
@Composable
private fun SharePreviewDrawingPreview() = FartMapTheme {
    SharePreviewContent(
        state = SharePreviewState(content = previewContent),
        capture = rememberShareCardCaptureState(),
        onShare = {},
        onSave = {},
        onRetry = {},
        onDismiss = {},
    )
}

@Preview
@Composable
private fun SharePreviewFailedPreview() = FartMapTheme {
    SharePreviewContent(
        state = SharePreviewState(content = previewContent, render = CardRender.FAILED),
        capture = rememberShareCardCaptureState(),
        onShare = {},
        onSave = {},
        onRetry = {},
        onDismiss = {},
    )
}

@Preview
@Composable
private fun SharePreviewSavingPreview() = FartMapTheme {
    SharePreviewContent(
        state = SharePreviewState(content = previewContent, render = CardRender.READY, saving = true),
        capture = rememberShareCardCaptureState(),
        onShare = {},
        onSave = {},
        onRetry = {},
        onDismiss = {},
    )
}
