package com.ahmetbozkan.fartmap.core.presentation.fart

import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.ahmetbozkan.fartmap.core.design.Spacing
import com.ahmetbozkan.fartmap.resources.Res
import com.ahmetbozkan.fartmap.resources.map_delete_body
import com.ahmetbozkan.fartmap.resources.map_delete_confirm
import com.ahmetbozkan.fartmap.resources.map_delete_keep
import com.ahmetbozkan.fartmap.resources.map_delete_title
import org.jetbrains.compose.resources.stringResource

/** The own-fart delete (CREATE-09), opened from the detail sheet, behind a confirmation. */
@Composable
fun DeleteFartDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.map_delete_title)) },
        text = { Text(stringResource(Res.string.map_delete_body)) },
        confirmButton = {
            TextButton(onClick = onConfirm, modifier = Modifier.heightIn(min = Spacing.minTouchTarget)) {
                Text(stringResource(Res.string.map_delete_confirm))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = Spacing.minTouchTarget)) {
                Text(stringResource(Res.string.map_delete_keep))
            }
        },
    )
}
