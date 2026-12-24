package com.ahmetbozkan.fartmap.feature.store

import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticItem
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticPack
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticType
import com.ahmetbozkan.fartmap.core.domain.cosmetics.Entitlements
import com.ahmetbozkan.fartmap.core.domain.cosmetics.StarterCosmetics
import com.ahmetbozkan.fartmap.core.domain.rewards.RewardedUnlocks
import com.ahmetbozkan.fartmap.core.domain.rewards.UnlockToken
import com.ahmetbozkan.fartmap.feature.store.domain.ShelfLabel
import com.ahmetbozkan.fartmap.feature.store.domain.ShelfOrder
import com.ahmetbozkan.fartmap.feature.store.domain.ShelfSources
import com.ahmetbozkan.fartmap.feature.store.domain.shelfItems
import com.ahmetbozkan.fartmap.feature.store.domain.shelfPacks
import kotlin.test.Test
import kotlin.test.assertEquals

/** `20-store/screens/store.md` decisions 4, 5, 7 and 9: what the Store lists, how it's labelled and in which order. */
class ShelfTest {
    private fun avatar(id: String, free: Boolean = false, active: Boolean = true, sort: Int = 0) =
        CosmeticItem(id, CosmeticType.AVATAR, "Name $id", isFree = free, isActive = active, sortOrder = sort)

    private fun pack(id: String, items: List<String>, active: Boolean = true, sort: Int = 0) =
        CosmeticPack(id, "Pack $id", null, items, sort, active)

    private fun labels(sources: ShelfSources) =
        shelfItems(sources, CosmeticType.AVATAR).associate { it.item.id to it.label }

    @Test
    fun everyItemGetsItsLabelInCatalogOrder() {
        val catalog = listOf(
            avatar("z_paid", sort = 1),
            avatar("a_paid", sort = 1),
            avatar("free", free = true, sort = 0),
            avatar("owned", sort = 2),
            avatar("retired", active = false, sort = 3),
            avatar("retired_owned", active = false, sort = 4),
            CosmeticItem("snd", CosmeticType.SOUND, "S", true, true, 0),
        )

        val shelf = labels(ShelfSources(catalog, owned = setOf("owned", "retired_owned")))

        assertEquals(
            listOf(
                "free" to ShelfLabel.FREE,
                "a_paid" to ShelfLabel.LOCKED,
                "z_paid" to ShelfLabel.LOCKED,
                "owned" to ShelfLabel.OWNED,
                "retired_owned" to ShelfLabel.OWNED,
            ),
            shelf.toList(),
        )
    }

    @Test
    fun aSubscriberSeesIncludedExceptOnWhatTheyBought() {
        val sources = ShelfSources(
            catalog = listOf(avatar("bought"), avatar("other"), avatar("free", free = true)),
            owned = setOf("bought", "other"),
            entitlements = Entitlements(setOf("bought")),
            hasAllAccess = true,
        )

        assertEquals(
            mapOf("bought" to ShelfLabel.OWNED, "free" to ShelfLabel.FREE, "other" to ShelfLabel.INCLUDED),
            labels(sources),
        )
        val packs = listOf(pack("mixed", listOf("bought", "other"), sort = 1), pack("mine", listOf("bought"), sort = 2))
        assertEquals(listOf(ShelfLabel.INCLUDED, ShelfLabel.OWNED), shelfPacks(packs, sources).map { it.label })
        // Even one with an item all-access doesn't cover: a subscriber is never sold a pack.
        val broken = listOf(pack("broken", listOf("bought", "ghost")))
        assertEquals(ShelfLabel.INCLUDED, shelfPacks(broken, sources).single().label)
    }

    @Test
    fun onlyAnUnusedAdUnlockIsGoodForOneFart() {
        fun token(item: String, usable: Boolean) = UnlockToken("t_$item", item, expiresAtMillis = 1, isUsable = usable)
        val sources = ShelfSources(
            catalog = listOf(avatar("fresh"), avatar("used"), avatar("owned"), avatar("free", free = true)),
            owned = setOf("owned"),
            unlocks = RewardedUnlocks(listOf(token("fresh", true), token("used", false), token("owned", true))),
        )

        val shelf = labels(sources)
        assertEquals(ShelfLabel.ONE_FART, shelf["fresh"])
        assertEquals(ShelfLabel.LOCKED, shelf["used"])
        assertEquals(ShelfLabel.OWNED, shelf["owned"])
    }

    @Test
    fun onlyTheWornAvatarIsMarked() {
        val catalog = listOf(avatar("a", free = true), avatar("b"))
        val shelf = shelfItems(ShelfSources(catalog, emptySet(), wornAvatarId = "b"), CosmeticType.AVATAR)

        assertEquals(listOf("b"), shelf.filter { it.isWorn }.map { it.item.id })
    }

    @Test
    fun withNothingUsableTheStarterItemsAreThereToo() {
        val starters = StarterCosmetics.items.filter { it.type == CosmeticType.AVATAR }.map { it.id }

        assertEquals(starters, labels(ShelfSources(emptyList(), emptySet())).keys.toList())
        val withPaid = labels(ShelfSources(listOf(avatar("paid", sort = 99)), emptySet()))
        assertEquals(starters + "paid", withPaid.keys.toList())
        assertEquals(ShelfLabel.LOCKED, withPaid["paid"])
    }

    @Test
    fun packsAreActiveOnlyAndKnowWhatIsOwned() {
        val catalog = listOf(avatar("a"), avatar("b"))
        val packs = listOf(
            pack("p2", listOf("a", "b"), sort = 2),
            pack("p1", listOf("b", "ghost"), sort = 1),
            pack("off", listOf("a", "b"), active = false),
        )

        val shelf = shelfPacks(packs, ShelfSources(catalog, owned = setOf("a", "b")))

        assertEquals(listOf("p1", "p2"), shelf.map { it.pack.id })
        assertEquals(listOf("b"), shelf[0].items.map { it.id })
        assertEquals(1 to ShelfLabel.LOCKED, shelf[0].ownedCount to shelf[0].label) // "ghost" isn't owned: fail closed
        assertEquals(ShelfLabel.OWNED, shelf[1].label)
    }

    @Test
    fun lockedComesFirstThenPaidForThenFreeAndNothingJumpsUntilTheNextVisit() {
        val catalog = listOf(avatar("free", free = true, sort = 1), avatar("a", sort = 2), avatar("b", sort = 3))
        val order = ShelfOrder()
        fun ids(owned: Set<String>) =
            order.items(shelfItems(ShelfSources(catalog, owned), CosmeticType.AVATAR)).map { it.item.id }

        assertEquals(listOf("a", "b", "free"), ids(emptySet()))
        assertEquals(listOf("a", "b", "free"), ids(setOf("a"))) // just bought: it stays where it was

        order.reset()
        assertEquals(listOf("b", "a", "free"), ids(setOf("a")))
    }

    @Test
    fun ownedPacksGoToTheEndOnTheNextVisit() {
        val packs = listOf(pack("one", listOf("a"), sort = 1), pack("two", listOf("b"), sort = 2))
        val shelf = shelfPacks(packs, ShelfSources(listOf(avatar("a"), avatar("b")), owned = setOf("a")))

        assertEquals(listOf("two", "one"), ShelfOrder().packs(shelf).map { it.pack.id })
    }
}
