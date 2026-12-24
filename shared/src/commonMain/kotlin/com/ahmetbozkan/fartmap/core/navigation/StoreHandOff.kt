package com.ahmetbozkan.fartmap.core.navigation

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticPick
import com.ahmetbozkan.fartmap.feature.store.presentation.StoreHost

/**
 * The shell's side of the Store: "In the Store ›" on a fart and "See in Store" on a profile hand it the [itemId] to
 * land on, once (store decision 6).
 */
@Stable
internal class StoreHandOff(private val switchToStore: () -> Unit) {
    var itemId by mutableStateOf<String?>(null)
        private set

    fun openAt(id: String) {
        itemId = id
        switchToStore()
    }

    fun consumed() {
        itemId = null
    }
}

internal fun NavGraphBuilder.storeTab(store: StoreHandOff, onLogWith: (CosmeticPick) -> Unit) {
    composable<TabRoute.Store> {
        StoreHost(onLogWith = onLogWith, openItemId = store.itemId, onOpenItemConsume = store::consumed)
    }
}
