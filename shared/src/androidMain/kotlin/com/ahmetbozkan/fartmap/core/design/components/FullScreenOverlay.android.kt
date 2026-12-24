package com.ahmetbozkan.fartmap.core.design.components

import androidx.compose.ui.window.DialogProperties

internal actual fun fullScreenDialogProperties() = DialogProperties(
    dismissOnClickOutside = false,
    usePlatformDefaultWidth = false,
    decorFitsSystemWindows = false,
)
