package com.ahmetbozkan.fartmap.core.presentation.fart

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.BottomSheetScaffold
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SheetState
import androidx.compose.material3.SheetValue
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.rememberBottomSheetScaffoldState
import androidx.compose.material3.rememberStandardBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ahmetbozkan.fartmap.core.design.SheetShape
import com.ahmetbozkan.fartmap.core.domain.fart.MapFart
import com.ahmetbozkan.fartmap.core.domain.location.DeviceLocation
import com.ahmetbozkan.fartmap.core.domain.reaction.ReactionType
import kotlinx.coroutines.flow.dropWhile
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/**
 * The open fart's sheet over [content] (`screens/fart-sheet-preview.md`): one sheet, one layout, two heights. It opens
 * at half the screen with no scrim, so the map (or list) above stays live: another tap swaps the fart, and the caller closes it by
 * setting [fart] to null. Dragging up (or tapping the grab handle) gives full height; dragging down, or back from half
 * height, closes it through [onDismiss]; back from full height returns to half. Reactions are one ViewModel per fart,
 * the author name one per author; the report/block flow is drawn over it while it belongs to this fart. Shared by the
 * Map and the Feed tab; the caller owns [safety] and what delete, dismiss and sound do. [bottomInset] is the strip at
 * the bottom that something else covers (the 💨 dock on the map): the half height and the content clear it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Suppress("LongParameterList") // the sheet's inputs and every action its caller owns
@Composable
fun FartSheetHost(
    fart: MapFart?,
    uid: String?,
    nowEpochMs: Long,
    safety: FartSafetyState,
    onSafetyAction: (FartSafetyAction) -> Unit,
    onRequestDelete: () -> Unit,
    onDismiss: () -> Unit,
    onPlaySound: () -> Unit,
    modifier: Modifier = Modifier,
    /** "In the Store ›": opens the Store at this sound id. */
    onOpenStore: (String) -> Unit = {},
    /** Called when the open fart reaches full height; once per open fart (the `fart_expanded` event). */
    onExpand: () -> Unit = {},
    myLocation: DeviceLocation? = null,
    bottomInset: Dp = 0.dp,
    /** The author row opens [MapFart.authorUid]'s profile; null where the host has none (other-profiles decision 12). */
    onOpenAuthor: ((String) -> Unit)? = null,
    content: @Composable () -> Unit,
) = BoxWithConstraints(modifier) {
    val sheetState = rememberStandardBottomSheetState(initialValue = SheetValue.Hidden, skipHiddenState = false)
    val scaffoldState = rememberBottomSheetScaffoldState(bottomSheetState = sheetState)
    val dismiss: () -> Unit = {
        onSafetyAction(FartSafetyAction.Dismiss)
        onDismiss()
    }
    SheetEffects(open = fart, sheetState = sheetState, onDismiss = dismiss, onExpand = onExpand)
    // The cleared fart stays drawn, inert and unannounced, while the sheet slides away; hidden, nothing is composed.
    var lastFart by remember { mutableStateOf(fart) }
    LaunchedEffect(fart) { if (fart != null) lastFart = fart }
    val sliding = sheetState.currentValue != SheetValue.Hidden || sheetState.targetValue != SheetValue.Hidden
    val shown = fart ?: lastFart?.takeIf { sliding }
    val expanded = sheetState.targetValue == SheetValue.Expanded
    val scope = rememberCoroutineScope()
    val expand: (Boolean) -> Unit = { full ->
        scope.launch { if (full) sheetState.expand() else sheetState.partialExpand() }
    }
    val peek = bottomInset + (maxHeight - bottomInset) * PEEK_FRACTION
    val share = rememberFartShareState()
    BottomSheetScaffold(
        sheetContent = {
            if (shown != null) {
                SheetBody(
                    fart = shown,
                    uid = uid,
                    nowEpochMs = nowEpochMs,
                    myLocation = myLocation,
                    expanded = expanded,
                    safety = safety,
                    onSafetyAction = onSafetyAction,
                    snackbar = share.snackbar,
                    isLive = fart != null,
                    actions = { react ->
                        if (fart == null) return@SheetBody FartSheetActions()
                        liveActions(shown, react, onSafetyAction, onRequestDelete, onPlaySound, onOpenStore, expand)
                            .withAuthor(shown, onOpenAuthor)
                            .withShare(shown, uid) { share.sharing = shown }
                    },
                    modifier = Modifier
                        .padding(bottom = bottomInset)
                        .then(if (fart != null) Modifier else Modifier.clearAndSetSemantics {}),
                )
            }
        },
        scaffoldState = scaffoldState,
        sheetPeekHeight = peek,
        sheetShape = SheetShape,
        sheetContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = SHEET_ALPHA),
        sheetContentColor = MaterialTheme.colorScheme.onSurface,
        sheetDragHandle = null,
        containerColor = Color.Transparent,
        contentColor = MaterialTheme.colorScheme.onSurface,
        snackbarHost = { FartShareSnackbar(share, bottomInset) },
    ) {
        content()
    }
    FartSharePreview(share)
}

@Suppress("LongParameterList") // the open fart plus each flow its buttons start
private fun liveActions(
    fart: MapFart,
    onReaction: (ReactionType) -> Unit,
    onSafetyAction: (FartSafetyAction) -> Unit,
    onRequestDelete: () -> Unit,
    onPlaySound: () -> Unit,
    onOpenStore: (String) -> Unit,
    onSetExpanded: (Boolean) -> Unit,
) = FartSheetActions(
    onReaction = onReaction,
    onReport = { onSafetyAction(FartSafetyAction.OpenReport(fart.id, fart.authorUid, canBlock = !fart.isOfficial)) },
    onBlock = { onSafetyAction(FartSafetyAction.OpenBlock(fart.id, fart.authorUid)) },
    onDelete = onRequestDelete,
    onPlaySound = onPlaySound,
    onSetExpanded = onSetExpanded,
    onOpenStore = { fart.soundId?.let(onOpenStore) },
)

/** The same actions with the author row wired to [onOpenAuthor], when the host offers profiles. */
private fun FartSheetActions.withAuthor(fart: MapFart, onOpenAuthor: ((String) -> Unit)?) =
    copy(onOpenAuthor = onOpenAuthor?.let { open -> { open(fart.authorUid) } })

/**
 * Opens the sheet at half height for each new [open] fart and hides it when the caller clears it. A drag down to
 * hidden while a fart is still open is the user closing it: [onDismiss]. Back steps full → half → closed. The first
 * time each open fart settles at full height: [onExpand].
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalComposeUiApi::class)
@Composable
private fun SheetEffects(open: MapFart?, sheetState: SheetState, onDismiss: () -> Unit, onExpand: () -> Unit) {
    val openId = open?.id
    val isOpen by rememberUpdatedState(open != null)
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    val currentOnExpand by rememberUpdatedState(onExpand)
    val scope = rememberCoroutineScope()
    LaunchedEffect(openId) {
        // Unconditional hide: a close during the opening slide must still bring the sheet down.
        if (openId != null) sheetState.partialExpand() else sheetState.hide()
    }
    LaunchedEffect(openId) {
        if (openId == null) return@LaunchedEffect
        // A new fart opened from full height starts at half height: only a real move up to full height counts.
        snapshotFlow { sheetState.currentValue }
            .dropWhile { it == SheetValue.Expanded }
            .first { it == SheetValue.Expanded }
        currentOnExpand()
    }
    LaunchedEffect(sheetState) {
        var wasVisible = false
        snapshotFlow { sheetState.currentValue }.collect { value ->
            if (value == SheetValue.Hidden && wasVisible && isOpen) currentOnDismiss()
            wasVisible = value != SheetValue.Hidden
        }
    }
    BackHandler(enabled = open != null) {
        if (sheetState.currentValue == SheetValue.Expanded) {
            scope.launch { sheetState.partialExpand() }
        } else {
            currentOnDismiss()
        }
    }
}

@Suppress("LongParameterList") // one open fart's inputs plus the safety flow drawn over it
@Composable
private fun SheetBody(
    fart: MapFart,
    uid: String?,
    nowEpochMs: Long,
    myLocation: DeviceLocation?,
    expanded: Boolean,
    safety: FartSafetyState,
    onSafetyAction: (FartSafetyAction) -> Unit,
    snackbar: SnackbarHostState,
    isLive: Boolean,
    actions: ((ReactionType) -> Unit) -> FartSheetActions,
    modifier: Modifier = Modifier,
) {
    val content = fart.toDetailContent(uid, nowEpochMs, myLocation)
    // Keyed by ownership too: a fart opened before the session is Active gets the right `is_own_fart` once it is.
    val reactionsKey = "reactions-${fart.id}-${content.isOwn}" // strings-ok: a Koin key, not UI text
    val reactions: ReactionsViewModel = koinViewModel(key = reactionsKey) {
        parametersOf(fart.id, content.isOwn)
    }
    val reactionState by reactions.state.collectAsStateWithLifecycle()
    LaunchedEffect(reactions, fart.reactionBreakdown) {
        reactions.onAction(ReactionsAction.CountsChanged(fart.reactionBreakdown))
    }
    val sound = content.soundId?.let { soundId ->
        val vm: FartSoundViewModel = koinViewModel(key = "sound-$soundId-${content.isOwn}") {
            parametersOf(soundId, content.isOwn)
        }
        vm.state.collectAsStateWithLifecycle().value
    } ?: SoundLabel()
    val author = if (content.isOwn || content.isOfficial) {
        AuthorName.Unknown
    } else {
        val vm: FartAuthorViewModel = koinViewModel(key = "author-${fart.authorUid}") { parametersOf(fart.authorUid) }
        vm.state.collectAsStateWithLifecycle().value
    }
    val appeal = if (content.canAppeal) fartAppeal(fart.id, snackbar, isLive) else null
    FartSheetContent(
        content = content,
        author = author,
        own = reactionState.own,
        reactionBreakdown = reactionState.applyTo(fart.reactionBreakdown),
        expanded = expanded,
        actions = actions { reactions.onAction(ReactionsAction.Toggle(it)) }.copy(appeal = appeal),
        modifier = modifier,
        sound = sound,
    )
    if (safety.fartId != fart.id) return
    when (safety.step) {
        SafetyStep.REPORT_PICK, SafetyStep.REPORT_SENT -> ReportReasonSheet(state = safety, onAction = onSafetyAction)
        SafetyStep.BLOCK_CONFIRM -> BlockUserDialog(onAction = onSafetyAction)
        SafetyStep.NONE -> Unit
    }
}

private const val SHEET_ALPHA = 0.97f

/** Half height: the share of the visible area (above [FartSheetHost]'s bottom inset) the sheet opens at. */
private const val PEEK_FRACTION = 0.5f
