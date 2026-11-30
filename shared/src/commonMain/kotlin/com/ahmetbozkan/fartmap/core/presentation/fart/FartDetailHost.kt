package com.ahmetbozkan.fartmap.core.presentation.fart

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ahmetbozkan.fartmap.core.domain.fart.MapFart
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

/**
 * The detail sheet of an open fart, with its reactions (one ViewModel per fart, keyed by id; STORY-01-05-02) and the
 * report/block flow drawn over it while that flow belongs to this fart (STORY-01-05-03). Shared by the Map and the
 * Social tab; the caller owns [safety] and what delete, dismiss and sound do.
 */
@Composable
fun FartDetailHost(
    fart: MapFart,
    uid: String?,
    nowEpochMs: Long,
    safety: FartSafetyState,
    onSafetyAction: (FartSafetyAction) -> Unit,
    onRequestDelete: () -> Unit,
    onDismiss: () -> Unit,
    onPlaySound: () -> Unit,
) {
    val reactions: ReactionsViewModel = koinViewModel(key = fart.id) { parametersOf(fart.id) }
    val reactionState by reactions.state.collectAsStateWithLifecycle()
    FartDetailSheet(
        content = fart.toDetailContent(uid, nowEpochMs),
        onRequestDelete = onRequestDelete,
        onDismiss = {
            onSafetyAction(FartSafetyAction.Dismiss)
            onDismiss()
        },
        own = reactionState.own,
        reactionBreakdown = fart.reactionBreakdown,
        onReaction = { reactions.onAction(ReactionsAction.Toggle(it)) },
        onReport = { onSafetyAction(FartSafetyAction.OpenReport(fart.id, fart.authorUid)) },
        onBlock = { onSafetyAction(FartSafetyAction.OpenBlock(fart.id, fart.authorUid)) },
        onPlaySound = onPlaySound,
    )
    if (safety.fartId != fart.id) return
    when (safety.step) {
        SafetyStep.REPORT_PICK, SafetyStep.REPORT_SENT -> ReportReasonSheet(state = safety, onAction = onSafetyAction)
        SafetyStep.BLOCK_CONFIRM -> BlockUserDialog(onAction = onSafetyAction)
        SafetyStep.NONE -> Unit
    }
}
