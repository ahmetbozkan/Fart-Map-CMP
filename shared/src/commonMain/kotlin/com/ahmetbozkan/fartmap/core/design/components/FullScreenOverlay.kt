package com.ahmetbozkan.fartmap.core.design.components

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

/**
 * A full screen on top of everything, open sheets included, so closing it returns to exactly what was there. Back asks
 * [onDismiss]. It draws edge to edge: [content] keeps its own distance from the system bars.
 */
@Composable
fun FullScreenOverlay(onDismiss: () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) =
    Dialog(onDismissRequest = onDismiss, properties = fullScreenDialogProperties()) {
        Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background, content = content)
    }

/** The platform's flags for a dialog that covers the whole screen. */
internal expect fun fullScreenDialogProperties(): DialogProperties
