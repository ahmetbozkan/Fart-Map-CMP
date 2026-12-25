package com.ahmetbozkan.fartmap.core.presentation.fart

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import com.ahmetbozkan.fartmap.core.design.FartMapTheme
import com.ahmetbozkan.fartmap.core.design.PillShape
import com.ahmetbozkan.fartmap.core.design.Spacing
import com.ahmetbozkan.fartmap.core.design.components.ChoiceRow
import com.ahmetbozkan.fartmap.core.design.components.FartDialog
import com.ahmetbozkan.fartmap.core.design.components.Notice
import com.ahmetbozkan.fartmap.core.domain.safety.ReportReason
import com.ahmetbozkan.fartmap.resources.Res
import com.ahmetbozkan.fartmap.resources.blocked_dialog_body
import com.ahmetbozkan.fartmap.resources.blocked_dialog_cancel
import com.ahmetbozkan.fartmap.resources.blocked_dialog_confirm
import com.ahmetbozkan.fartmap.resources.blocked_dialog_title
import com.ahmetbozkan.fartmap.resources.blocked_dialog_title_unknown
import com.ahmetbozkan.fartmap.resources.safety_block_body
import com.ahmetbozkan.fartmap.resources.safety_block_cancel
import com.ahmetbozkan.fartmap.resources.safety_block_confirm
import com.ahmetbozkan.fartmap.resources.safety_block_title
import com.ahmetbozkan.fartmap.resources.safety_reason_harassment
import com.ahmetbozkan.fartmap.resources.safety_reason_harassment_hint
import com.ahmetbozkan.fartmap.resources.safety_reason_illegal
import com.ahmetbozkan.fartmap.resources.safety_reason_minor_safety
import com.ahmetbozkan.fartmap.resources.safety_reason_minor_safety_hint
import com.ahmetbozkan.fartmap.resources.safety_reason_other
import com.ahmetbozkan.fartmap.resources.safety_reason_private_info
import com.ahmetbozkan.fartmap.resources.safety_reason_private_info_hint
import com.ahmetbozkan.fartmap.resources.safety_reason_sexual
import com.ahmetbozkan.fartmap.resources.safety_reason_spam
import com.ahmetbozkan.fartmap.resources.safety_reason_spam_hint
import com.ahmetbozkan.fartmap.resources.safety_report_also_block
import com.ahmetbozkan.fartmap.resources.safety_report_body
import com.ahmetbozkan.fartmap.resources.safety_report_danger
import com.ahmetbozkan.fartmap.resources.safety_report_done
import com.ahmetbozkan.fartmap.resources.safety_report_submit
import com.ahmetbozkan.fartmap.resources.safety_report_thanks_body
import com.ahmetbozkan.fartmap.resources.safety_report_thanks_title
import com.ahmetbozkan.fartmap.resources.safety_report_title
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** One report reason as the sheet lists it: its label and an optional hint. */
private data class ReasonOption(val reason: ReportReason, val label: StringResource, val hint: StringResource? = null)

/** Child safety first, then the reasons that hurt a person (report-sheet decision 2). */
private val reasonOptions: List<ReasonOption> = listOf(
    ReasonOption(
        reason = ReportReason.MINOR_SAFETY,
        label = Res.string.safety_reason_minor_safety,
        hint = Res.string.safety_reason_minor_safety_hint,
    ),
    ReasonOption(
        reason = ReportReason.HARASSMENT,
        label = Res.string.safety_reason_harassment,
        hint = Res.string.safety_reason_harassment_hint,
    ),
    ReasonOption(
        reason = ReportReason.PRIVATE_INFO,
        label = Res.string.safety_reason_private_info,
        hint = Res.string.safety_reason_private_info_hint,
    ),
    ReasonOption(ReportReason.SEXUAL, Res.string.safety_reason_sexual),
    ReasonOption(ReportReason.ILLEGAL, Res.string.safety_reason_illegal),
    ReasonOption(
        reason = ReportReason.SPAM,
        label = Res.string.safety_reason_spam,
        hint = Res.string.safety_reason_spam_hint,
    ),
    ReasonOption(ReportReason.OTHER, Res.string.safety_reason_other),
)

/**
 * The report flow over the detail sheet (MOD-01, `screens/report-sheet.md`): pick a reason, send, then a private
 * thank-you that can offer to block the author. Shown for [SafetyStep.REPORT_PICK] and [SafetyStep.REPORT_SENT]; no
 * purchase prompt ever appears here (Monetization.md §6). [title] and [body] replace the fart wording when a person
 * is reported from their profile (other-profiles screen decision 8).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportReasonSheet(
    state: FartSafetyState,
    onAction: (FartSafetyAction) -> Unit,
    modifier: Modifier = Modifier,
    title: String? = null,
    body: String? = null,
) {
    ModalBottomSheet(onDismissRequest = { onAction(FartSafetyAction.Dismiss) }, modifier = modifier) {
        ReportReasonContent(state = state, onAction = onAction, title = title, body = body)
    }
}

@Composable
private fun ReportReasonContent(
    state: FartSafetyState,
    onAction: (FartSafetyAction) -> Unit,
    title: String? = null,
    body: String? = null,
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = Spacing.screenEdge).padding(bottom = Spacing.xl),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        if (state.step == SafetyStep.REPORT_SENT) {
            ReportThanks(canBlock = state.canBlock, onAction = onAction)
        } else {
            ReportPick(picked = state.reason, onAction = onAction, title = title, body = body)
        }
    }
}

@Composable
private fun ColumnScope.ReportPick(
    picked: ReportReason?,
    onAction: (FartSafetyAction) -> Unit,
    title: String?,
    body: String?,
) {
    Text(
        text = title ?: stringResource(Res.string.safety_report_title),
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.SemiBold,
    )
    Text(
        text = body ?: stringResource(Res.string.safety_report_body),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Column(modifier = Modifier.selectableGroup()) {
        reasonOptions.forEach { option ->
            ChoiceRow(
                label = stringResource(option.label),
                hint = option.hint?.let { stringResource(it) },
                selected = picked == option.reason,
                onSelect = { onAction(FartSafetyAction.PickReason(option.reason)) },
            )
        }
    }
    // Always composed, so the danger line is announced when it appears (report-sheet decision 4).
    Box(Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }) {
        if (picked == ReportReason.MINOR_SAFETY) Notice(text = stringResource(Res.string.safety_report_danger))
    }
    Button(
        onClick = { onAction(FartSafetyAction.SubmitReport) },
        enabled = picked != null,
        shape = PillShape,
        modifier = Modifier.fillMaxWidth().heightIn(min = Spacing.minTouchTarget),
    ) {
        Text(stringResource(Res.string.safety_report_submit))
    }
}

@Composable
private fun ColumnScope.ReportThanks(canBlock: Boolean, onAction: (FartSafetyAction) -> Unit) {
    Text(
        text = stringResource(Res.string.safety_report_thanks_title),
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.SemiBold,
    )
    Text(
        text = stringResource(Res.string.safety_report_thanks_body),
        style = MaterialTheme.typography.bodyLarge,
    )
    Button(
        onClick = { onAction(FartSafetyAction.Dismiss) },
        shape = PillShape,
        modifier = Modifier.fillMaxWidth().heightIn(min = Spacing.minTouchTarget),
    ) {
        Text(stringResource(Res.string.safety_report_done))
    }
    if (canBlock) {
        OutlinedButton(
            onClick = { onAction(FartSafetyAction.BlockAfterReport) },
            shape = PillShape,
            modifier = Modifier.fillMaxWidth().heightIn(min = Spacing.minTouchTarget),
        ) {
            Text(stringResource(Res.string.safety_report_also_block))
        }
    }
}

/**
 * The block confirmation (PRIV-01). Says where to undo it: Settings → Blocked people (STORY-01-07-02). [title] and
 * [body] name the person when it is opened from their profile.
 */
@Composable
fun BlockUserDialog(
    onAction: (FartSafetyAction) -> Unit,
    modifier: Modifier = Modifier,
    title: String? = null,
    body: String? = null,
) {
    AlertDialog(
        onDismissRequest = { onAction(FartSafetyAction.Dismiss) },
        modifier = modifier,
        title = { Text(title ?: stringResource(Res.string.safety_block_title)) },
        text = { Text(body ?: stringResource(Res.string.safety_block_body)) },
        confirmButton = {
            TextButton(
                onClick = { onAction(FartSafetyAction.ConfirmBlock) },
                modifier = Modifier.heightIn(min = Spacing.minTouchTarget),
            ) {
                Text(stringResource(Res.string.safety_block_confirm))
            }
        },
        dismissButton = {
            TextButton(
                onClick = { onAction(FartSafetyAction.Dismiss) },
                modifier = Modifier.heightIn(min = Spacing.minTouchTarget),
            ) {
                Text(stringResource(Res.string.safety_block_cancel))
            }
        },
    )
}

/**
 * "Unblock X?" (blocked-people decision 2), the same on Settings → Blocked people and on their profile. Two equal text
 * buttons: informing, not pushing. [name] is null when their profile can't be read.
 */
@Composable
fun UnblockUserDialog(name: String?, onConfirm: () -> Unit, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    FartDialog(
        title = name?.let { stringResource(Res.string.blocked_dialog_title, it) }
            ?: stringResource(Res.string.blocked_dialog_title_unknown),
        body = stringResource(Res.string.blocked_dialog_body),
        confirmText = stringResource(Res.string.blocked_dialog_confirm),
        onConfirm = onConfirm,
        dismissText = stringResource(Res.string.blocked_dialog_cancel),
        onDismiss = onDismiss,
        modifier = modifier,
    )
}

@Preview
@Composable
private fun ReportReasonPickPreview() = FartMapTheme {
    ReportReasonContent(
        state = FartSafetyState(step = SafetyStep.REPORT_PICK, fartId = "f", authorUid = "a"),
        onAction = {},
    )
}

@Preview
@Composable
private fun ReportReasonPickedPreview() = FartMapTheme {
    ReportReasonContent(
        state = FartSafetyState(
            step = SafetyStep.REPORT_PICK,
            fartId = "f",
            authorUid = "a",
            reason = ReportReason.SPAM,
        ),
        onAction = {},
    )
}

@Preview
@Composable
private fun ReportReasonMinorPreview() = FartMapTheme {
    ReportReasonContent(
        state = FartSafetyState(
            step = SafetyStep.REPORT_PICK,
            fartId = "f",
            authorUid = "a",
            reason = ReportReason.MINOR_SAFETY,
        ),
        onAction = {},
    )
}

@Preview
@Composable
private fun ReportReasonSentPreview() = FartMapTheme {
    ReportReasonContent(
        state = FartSafetyState(step = SafetyStep.REPORT_SENT, fartId = "f", authorUid = "a", canBlock = true),
        onAction = {},
    )
}

@Preview
@Composable
private fun ReportReasonSentOfficialPreview() = FartMapTheme {
    ReportReasonContent(
        state = FartSafetyState(step = SafetyStep.REPORT_SENT, fartId = "f", authorUid = "a", canBlock = false),
        onAction = {},
    )
}

@Preview
@Composable
private fun BlockUserDialogPreview() = FartMapTheme {
    BlockUserDialog(onAction = {})
}
