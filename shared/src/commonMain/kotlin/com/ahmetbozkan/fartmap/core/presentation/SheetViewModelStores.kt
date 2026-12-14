package com.ahmetbozkan.fartmap.core.presentation

import androidx.compose.runtime.Composable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel

/**
 * The ViewModels of one sheet drawn over a destination (the log sheet over the Map tab), so each open gets fresh ones
 * instead of sharing the destination's store. It lives in the destination's own store, so the open sheet's ViewModels
 * survive a configuration change (rotation, dark mode) like the destination's do; [release] ends them when the sheet
 * closes. One sheet at a time.
 */
class SheetViewModelStores : ViewModel() {
    private var current: SheetOwner? = null

    /** The open sheet's owner, created on the first call after a [release]. */
    fun acquire(): ViewModelStoreOwner = current ?: SheetOwner().also { current = it }

    /** The sheet closed: its ViewModels are cleared; the next [acquire] starts fresh. */
    fun release() {
        current?.viewModelStore?.clear()
        current = null
    }

    override fun onCleared() = release()

    private class SheetOwner : ViewModelStoreOwner {
        override val viewModelStore = ViewModelStore()
    }
}

/** The calling destination's [SheetViewModelStores]. */
@Composable
fun rememberSheetViewModelStores(): SheetViewModelStores = viewModel { SheetViewModelStores() }
