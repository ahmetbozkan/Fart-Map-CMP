package com.ahmetbozkan.fartmap.core.presentation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner

/**
 * A [ViewModelStoreOwner] that lives exactly as long as the calling composable: its ViewModels are cleared when it
 * leaves the composition. For a sheet drawn over a destination (the log sheet over the Map tab), so each open gets a
 * fresh ViewModel instead of sharing the destination's store.
 */
@Composable
fun rememberSheetViewModelStoreOwner(): ViewModelStoreOwner {
    val owner = remember {
        object : ViewModelStoreOwner {
            override val viewModelStore = ViewModelStore()
        }
    }
    DisposableEffect(owner) { onDispose { owner.viewModelStore.clear() } }
    return owner
}
