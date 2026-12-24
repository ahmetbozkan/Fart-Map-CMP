package com.ahmetbozkan.fartmap.feature.logfart.presentation

import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.BottomSheetScaffold
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetScaffoldState
import androidx.compose.material3.rememberStandardBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ahmetbozkan.fartmap.core.design.SheetShape
import com.ahmetbozkan.fartmap.core.design.Spacing
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticPick
import com.ahmetbozkan.fartmap.core.domain.cosmetics.UnlockTarget
import com.ahmetbozkan.fartmap.core.domain.fart.LoggedFart
import com.ahmetbozkan.fartmap.core.observability.AnalyticsEvent
import com.ahmetbozkan.fartmap.core.platform.MapHost
import com.ahmetbozkan.fartmap.core.platform.SoundPlayer
import com.ahmetbozkan.fartmap.core.presentation.rememberSheetViewModelStores
import com.ahmetbozkan.fartmap.core.presentation.unlock.CosmeticUnlockSheet
import com.ahmetbozkan.fartmap.core.presentation.unlock.UnlockHost
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/** One open sheet's state and its action sink, lifted out of the session so the sheet can slide away after it ends. */
private data class OpenSheet(
    val owner: ViewModelStoreOwner,
    val state: LogFartState,
    val onAction: (LogFartAction) -> Unit,
)

/**
 * The log sheet over [content] (the Map tab's map), `screens/log-sheet.md`. A non-null [entry] opens it at the peek
 * height with a fresh [LogFartViewModel] (each open gets its own); null closes it. Drag up for full height; swipe down
 * or back closes it through the ViewModel, which keeps the draft and then calls [onClose]. A hand-off calls
 * [onFinish] after the rip moment (heavy haptic and the chosen sound).
 *
 * Adjust mode (decision 3): the sheet hides and [AdjustBar] shows; [content] gets a [LogMapAdjust] to leash the map and
 * reports where its camera settles through the second parameter. The centre pin and the "500 m leash" chip are drawn
 * here, centred over the map. "Use this spot" or "Cancel" brings the sheet back at the height it had. A swipe can't
 * hide the sheet mid hand-off (the close would be refused and the sheet would stay hidden).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LogSheetHost(
    entry: AnalyticsEvent.LogEntry?,
    onClose: () -> Unit,
    onFinish: (LoggedFart) -> Unit,
    modifier: Modifier = Modifier,
    pick: CosmeticPick? = null,
    mapHost: MapHost = koinInject(),
    content: @Composable (adjust: LogMapAdjust?, onAdjustMove: (lat: Double, lng: Double) -> Unit) -> Unit,
) {
    val live = entry != null
    val owner = rememberOpenSheetOwner(open = live)
    var sheet by remember { mutableStateOf<OpenSheet?>(null) }
    if (entry != null && owner != null) LogSheetSession(entry, pick, owner, { sheet = it }, onClose, onFinish)
    // While sliding away the last state stays drawn; a reopen never shows (or acts on) the previous open's state.
    val open = sheet?.takeIf { !live || it.owner === owner }
    val state = open?.state
    val onAction: (LogFartAction) -> Unit = { action -> if (live) open?.onAction?.invoke(action) }
    val adjust = state?.adjust?.takeIf { live }
    val uploading by rememberUpdatedState(state?.status == LogStatus.UPLOADING)
    val sheetState = rememberStandardBottomSheetState(
        initialValue = SheetValue.Hidden,
        confirmValueChange = { it != SheetValue.Hidden || !uploading },
        skipHiddenState = false,
    )
    var dockPx by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        BottomSheetScaffold(
            sheetContent = {
                if (state != null) {
                    LogSheetContent(
                        state = state,
                        mapHost = mapHost,
                        onAction = onAction,
                        modifier = Modifier
                            .padding(bottom = with(density) { dockPx.toDp() })
                            .then(if (live) Modifier else Modifier.clearAndSetSemantics {}),
                    )
                }
            },
            scaffoldState = rememberBottomSheetScaffoldState(bottomSheetState = sheetState),
            sheetPeekHeight = maxHeight * PEEK_FRACTION,
            sheetShape = SheetShape,
            sheetContainerColor = MaterialTheme.colorScheme.surface,
            sheetContentColor = MaterialTheme.colorScheme.onSurface,
            containerColor = Color.Transparent,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ) {
            content(
                adjust?.let { LogMapAdjust(leash = it.leash, start = it.center) },
                { lat, lng -> onAction(LogFartAction.AdjustMoved(lat, lng)) },
            )
        }
        LogSheetOverlays(
            adjusting = adjust != null,
            state = state?.takeIf { live },
            onAction = onAction,
            onDockHeight = { dockPx = it },
        )
    }
    // After the content, so its back handler wins over the map's own (an open fart's sheet underneath).
    SheetEffects(
        live = live,
        adjusting = adjust != null,
        sheetState = sheetState,
        onClose = { onAction(LogFartAction.Close) },
        onHide = { sheet = null },
    )
}

/**
 * The open sheet's ViewModel owner: kept in the Map tab's own store, so a rotation keeps the form (and a hand-off in
 * flight); released when the sheet closes. Null while closed.
 */
@Composable
private fun rememberOpenSheetOwner(open: Boolean): ViewModelStoreOwner? {
    val stores = rememberSheetViewModelStores()
    LaunchedEffect(open) { if (!open) stores.release() }
    return if (open) stores.acquire() else null
}

/** Adjust mode's pin, chip and bar over the map; otherwise the pinned dock while the sheet is open. */
@Composable
private fun BoxScope.LogSheetOverlays(
    adjusting: Boolean,
    state: LogFartState?,
    onAction: (LogFartAction) -> Unit,
    onDockHeight: (Int) -> Unit,
) {
    if (adjusting) {
        CenterPin(modifier = Modifier.align(Alignment.Center))
        LeashChip(modifier = Modifier.align(Alignment.TopCenter).padding(top = Spacing.lg))
        AdjustBar(
            onConfirm = { onAction(LogFartAction.ConfirmAdjust) },
            onCancel = { onAction(LogFartAction.CancelAdjust) },
            modifier = Modifier.align(Alignment.BottomCenter),
        )
    } else if (state != null) {
        LogDock(
            state = state,
            onAction = onAction,
            modifier = Modifier.align(Alignment.BottomCenter).onSizeChanged { onDockHeight(it.height) },
        )
    }
}

/**
 * One open sheet: its ViewModel in [owner] (released when the sheet closes), the ViewModel's state lifted through
 * [onSheet], and its events: the rip moment, the hand-off, close, sound previews and the unlock sheet, plus the
 * "All" picker sheet.
 */
@Composable
private fun LogSheetSession(
    entry: AnalyticsEvent.LogEntry,
    pick: CosmeticPick?,
    owner: ViewModelStoreOwner,
    onSheet: (OpenSheet) -> Unit,
    onClose: () -> Unit,
    onFinish: (LoggedFart) -> Unit,
    soundPlayer: SoundPlayer = koinInject(),
) {
    val viewModel: LogFartViewModel = koinViewModel(viewModelStoreOwner = owner) { parametersOf(entry, pick) }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val currentOnSheet by rememberUpdatedState(onSheet)
    LaunchedEffect(state) { currentOnSheet(OpenSheet(owner, state, viewModel::onAction)) }
    val haptics = LocalHapticFeedback.current
    val currentOnClose by rememberUpdatedState(onClose)
    val currentOnFinish by rememberUpdatedState(onFinish)
    val currentSoundPlayer by rememberUpdatedState(soundPlayer)
    // Plain `remember`: a rotation closes the unlock sheet (one tap reopens it); the form survives in the ViewModel.
    var unlockTarget by remember { mutableStateOf<UnlockTarget?>(null) }
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is LogFartEvent.Ripped -> {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    event.soundId?.let(currentSoundPlayer::play)
                }
                is LogFartEvent.Finished -> currentOnFinish(event.logged)
                LogFartEvent.Closed -> currentOnClose()
                is LogFartEvent.PlaySound -> currentSoundPlayer.play(event.soundId)
                is LogFartEvent.OpenUnlock -> unlockTarget = event.target
            }
        }
    }
    // The picker first, so the unlock sheet opens on top of it (picker-sheet decision 6).
    LogPickerSheet(state = state, onAction = viewModel::onAction)
    unlockTarget?.let { target ->
        CosmeticUnlockSheet(
            target = target,
            host = UnlockHost.LOG,
            onDismiss = { unlockTarget = null },
            onUnlock = {
                unlockTarget = null
                viewModel.onAction(LogFartAction.UnlockedFromSheet(it))
            },
        )
    }
}

/**
 * Peek height on open, hidden while adjusting (back at the height it had afterwards) and when closed. A drag down to
 * hidden while open, and not adjusting, is the user closing it: [onClose]. Once hidden after closing, [onHide] drops
 * the last state, so the next open never flashes it. Back goes to [onClose], which leaves adjust mode first.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalComposeUiApi::class)
@Composable
private fun SheetEffects(
    live: Boolean,
    adjusting: Boolean,
    sheetState: SheetState,
    onClose: () -> Unit,
    onHide: () -> Unit,
) {
    val isLive by rememberUpdatedState(live)
    val isAdjusting by rememberUpdatedState(adjusting)
    val currentOnClose by rememberUpdatedState(onClose)
    val currentOnHide by rememberUpdatedState(onHide)
    var expandedBeforeAdjust by remember { mutableStateOf(false) }
    LaunchedEffect(live, adjusting) {
        when {
            !live -> {
                expandedBeforeAdjust = false
                sheetState.hide()
                currentOnHide()
            }
            adjusting -> {
                expandedBeforeAdjust = sheetState.currentValue == SheetValue.Expanded
                sheetState.hide()
            }
            expandedBeforeAdjust -> sheetState.expand()
            else -> sheetState.partialExpand()
        }
    }
    LaunchedEffect(sheetState) {
        var wasVisible = false
        snapshotFlow { sheetState.currentValue }.collect { value ->
            val closedByUser = value == SheetValue.Hidden && wasVisible
            if (closedByUser && isLive && !isAdjusting) currentOnClose()
            wasVisible = value != SheetValue.Hidden
        }
    }
    BackHandler(enabled = live) { currentOnClose() }
}

/** The opening height (decision 1): location card, avatar row and flavor steps above the pinned button. */
private const val PEEK_FRACTION = 0.64f
