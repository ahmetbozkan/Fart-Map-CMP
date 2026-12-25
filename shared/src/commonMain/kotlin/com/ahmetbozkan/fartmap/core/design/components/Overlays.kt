package com.ahmetbozkan.fartmap.core.design.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ahmetbozkan.fartmap.core.design.SheetShape
import com.ahmetbozkan.fartmap.core.design.Spacing
import com.ahmetbozkan.fartmap.core.design.displayCaps

private const val SHEET_ALPHA = 0.97f
private const val SCRIM_ALPHA = 0.6f
private val SnackShape = RoundedCornerShape(14.dp)

/**
 * The bottom sheet (`c-sheet`) for the fart detail and the unlock sheet: M3's modal sheet with the Neon Gas surface,
 * the 28 dp top corners and the scrim. Platform sheet conventions may differ; the behavior doesn't.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FartBottomSheet(
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    sheetState: SheetState = rememberModalBottomSheetState(),
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = modifier,
        sheetState = sheetState,
        shape = SheetShape,
        containerColor = colors.surface.copy(alpha = SHEET_ALPHA),
        contentColor = colors.onSurface,
        scrimColor = colors.scrim.copy(alpha = SCRIM_ALPHA),
        content = content,
    )
}

/**
 * A dialog (`c-dialog`), only for consent and destructive confirmations. The title is set in display caps. With
 * [destructive] the confirm button is the outlined error one; dismiss is always the quiet text button.
 */
@Composable
fun FartDialog(
    title: String,
    body: String?,
    confirmText: String,
    onConfirm: () -> Unit,
    dismissText: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    destructive: Boolean = false,
) {
    val colors = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = modifier,
        containerColor = colors.surfaceContainerHigh,
        shape = MaterialTheme.shapes.extraLarge,
        title = { Text(title.displayCaps(), style = MaterialTheme.typography.headlineSmall) },
        text = if (body == null) {
            null
        } else {
            { Text(body, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant) }
        },
        confirmButton = {
            FartButton(
                text = confirmText,
                onClick = onConfirm,
                variant = if (destructive) ButtonVariant.Destructive else ButtonVariant.Text,
            )
        },
        dismissButton = { FartButton(text = dismissText, onClick = onDismiss, variant = ButtonVariant.Text) },
    )
}

/** [FartDialog] for more than two choices: [choices] are full-width buttons under each other, the quiet one last. */
@Composable
fun FartStackedDialog(
    title: String,
    body: String,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    choices: @Composable ColumnScope.() -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = modifier,
        containerColor = colors.surfaceContainerHigh,
        shape = MaterialTheme.shapes.extraLarge,
        title = { Text(title.displayCaps(), style = MaterialTheme.typography.headlineSmall) },
        text = { Text(body, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant) },
        confirmButton = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(Spacing.xs),
                content = choices,
            )
        },
    )
}

/**
 * The snackbar (`c-snack`) for quick confirmations such as "Logged. The world felt it.", on the inverse surface with
 * an optional action. Feed it from a `SnackbarHost`'s data in the screen.
 */
@Composable
fun FartSnackbar(
    message: String,
    modifier: Modifier = Modifier,
    actionText: String? = null,
    onAction: (() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = Spacing.minTouchTarget)
            .background(colors.inverseSurface, SnackShape)
            .padding(start = Spacing.lg, end = Spacing.sm),
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.inverseOnSurface,
            modifier = Modifier.weight(1f).padding(vertical = Spacing.sm),
        )
        if (actionText != null && onAction != null) {
            ActionText(actionText, onAction)
        }
    }
}

@Composable
private fun ActionText(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    // The inverse surface is light, so the action uses inversePrimary (the dark green) instead of neon primary.
    val colors = MaterialTheme.colorScheme
    TextButton(onClick = onClick, modifier = modifier) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = colors.inversePrimary)
    }
}
