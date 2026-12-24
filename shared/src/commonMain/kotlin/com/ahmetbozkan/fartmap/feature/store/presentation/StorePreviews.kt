package com.ahmetbozkan.fartmap.feature.store.presentation

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.ahmetbozkan.fartmap.core.design.FartMapTheme
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticItem
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticPack
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticType
import com.ahmetbozkan.fartmap.core.domain.cosmetics.StarterCosmetics
import com.ahmetbozkan.fartmap.feature.store.domain.ShelfItem
import com.ahmetbozkan.fartmap.feature.store.domain.ShelfLabel
import com.ahmetbozkan.fartmap.feature.store.domain.ShelfPack

private fun paid(id: String, type: CosmeticType, name: String, description: String? = null) =
    CosmeticItem(id, type, name, isFree = false, isActive = true, sortOrder = 1, description)

private val chef = paid("avatar_chef_chili", CosmeticType.AVATAR, "Chef Chili")
private val ninja = paid("avatar_silent_ninja", CosmeticType.AVATAR, "Silent Ninja")
private val duck = paid("sound_startled_duck", CosmeticType.SOUND, "Startled Duck", "Quack? Quack.")
private val free = StarterCosmetics.items.map { ShelfItem(it, ShelfLabel.FREE) }
private val kit = CosmeticPack(
    id = "pack_starter",
    name = "Beginner's Gas Kit",
    description = "Everything a rookie needs to be asked to leave.",
    itemIds = listOf(chef.id, duck.id),
    sortOrder = 1,
    isActive = true,
)

private fun shop(chefLabel: ShelfLabel, otherLabel: ShelfLabel) = StoreState(
    isLoading = false,
    packs = listOf(ShelfPack(kit, listOf(chef, duck), if (chefLabel == ShelfLabel.OWNED) 1 else 0, otherLabel)),
    avatars = listOf(ShelfItem(ninja, otherLabel), ShelfItem(chef, chefLabel, isWorn = true)) +
        free.filter { it.item.type == CosmeticType.AVATAR },
    sounds = listOf(ShelfItem(duck, otherLabel)) + free.filter { it.item.type == CosmeticType.SOUND },
    prices = listOf(kit.id, chef.id, ninja.id, duck.id).associateWith { "$0.99" }, // strings-ok: preview data
)

@Preview
@Composable
private fun StoreLoadingPreview() = FartMapTheme { StoreScreen(StoreState(), {}, {}) }

@Preview
@Composable
private fun StorePreview() = FartMapTheme {
    val state = shop(ShelfLabel.OWNED, ShelfLabel.LOCKED).copy(offersAllAccess = true)
    StoreScreen(state, {}, {}, playingSoundId = duck.id)
}

@Preview
@Composable
private fun StoreSubscriberPreview() = FartMapTheme {
    StoreScreen(shop(ShelfLabel.OWNED, ShelfLabel.INCLUDED).copy(hasAllAccess = true), {}, {})
}

@Preview
@Composable
private fun StorePricesLoadingPreview() = FartMapTheme {
    StoreScreen(shop(ShelfLabel.ONE_FART, ShelfLabel.LOCKED).copy(prices = null), {}, {})
}

@Preview
@Composable
private fun StoreOfflinePreview() = FartMapTheme {
    StoreScreen(shop(ShelfLabel.ONE_FART, ShelfLabel.LOCKED).copy(isOffline = true), {}, {})
}
