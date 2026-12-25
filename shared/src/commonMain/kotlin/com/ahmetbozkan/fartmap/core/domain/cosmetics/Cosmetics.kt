package com.ahmetbozkan.fartmap.core.domain.cosmetics

import com.ahmetbozkan.fartmap.core.observability.AppResult
import kotlinx.coroutines.flow.Flow

/** The cosmetic kinds a fart can carry (DataContracts.md §3.13). */
enum class CosmeticType(val wireName: String) {
    AVATAR("AVATAR"),
    SOUND("SOUND"),
    ;

    companion object {
        /** An unknown type is not offered at all (never guessed). */
        fun fromWire(value: String): CosmeticType? = entries.firstOrNull { it.wireName == value }
    }
}

/**
 * One `cosmetic_items/{id}` catalog entry, as the client needs it. [description] is the one-line humor copy of the
 * Store and the unlock sheet. [rewardedUnlockable] says the ad path may unlock it once
 * (STORY-01-06-04); it grants nothing by itself.
 */
data class CosmeticItem(
    val id: String,
    val type: CosmeticType,
    val name: String,
    val isFree: Boolean,
    val isActive: Boolean,
    val sortOrder: Int,
    val description: String? = null,
    val rewardedUnlockable: Boolean = false,
)

/** One `cosmetic_packs/{id}` entry (DataContracts.md §3.13a): a store product granting [itemIds]. */
data class CosmeticPack(
    val id: String,
    val name: String,
    val description: String?,
    val itemIds: List<String>,
    val sortOrder: Int,
    val isActive: Boolean,
)

/**
 * A picker entry. [isLocked] items stay visible; tapping one opens the unlock sheet (STORY-01-06-02).
 * [isFree] is false for an owned paid item (`avatar_is_free` analytics).
 */
data class CosmeticOption(
    val id: String,
    val name: String,
    val isFree: Boolean,
    val isLocked: Boolean,
)

/** The catalog and the caller's owned items (implemented in `firebaseData`). Reads only; the server writes both. */
interface CosmeticRepository {
    /** Every catalog item. A read failure is logged and retried; nothing is emitted meanwhile. */
    fun observeCatalog(): Flow<List<CosmeticItem>>

    /** Every pack. A read failure is logged and retried; nothing is emitted meanwhile. */
    fun observePacks(): Flow<List<CosmeticPack>>

    /**
     * The item ids the user may use beyond the free ones ([usableItemIds]): granted in `user_entitlements/{uid}`, plus
     * every active paid item while the all-access subscription runs. A missing doc is empty. A read failure is logged,
     * emits the empty set (fail closed: paid items show locked) and is retried.
     */
    fun observeOwnedItemIds(uid: String): Flow<Set<String>>

    /** The raw `user_entitlements/{uid}` mirror; same failure handling as [observeOwnedItemIds]. */
    fun observeEntitlements(uid: String): Flow<Entitlements>

    /**
     * What the server says the user has right now. A failed read (also offline) is a Failure, never "owns nothing": for
     * whoever wants to sell something unasked, where the fail-closed empty set would be the wrong way round.
     */
    suspend fun currentEntitlements(uid: String): AppResult<Entitlements>
}

/** How an item or pack stands for the user. FREE and OWNED are usable; LOCKED shows a lock and opens the sheet. */
enum class CosmeticStatus { FREE, OWNED, LOCKED }

/**
 * The rules' `cosmeticAllowed`, from the client's side: owned is OWNED (even when retired), free and active is FREE,
 * active and paid is LOCKED, inactive and not owned is hidden (null). UX only: the server decides on every write.
 */
fun cosmeticStatus(item: CosmeticItem, owned: Set<String>): CosmeticStatus? = when {
    item.id in owned -> CosmeticStatus.OWNED
    !item.isActive -> null
    item.isFree -> CosmeticStatus.FREE
    else -> CosmeticStatus.LOCKED
}

/**
 * A pack is OWNED only when it lists items and every one of them is owned, including ids the catalog doesn't know
 * (fail closed). Never FREE: a pack is a purchase.
 */
fun packStatus(pack: CosmeticPack, owned: Set<String>): CosmeticStatus =
    if (pack.itemIds.isNotEmpty() && pack.itemIds.all { it in owned }) CosmeticStatus.OWNED else CosmeticStatus.LOCKED

/** What a locked tap asks the unlock sheet to show. [key] identifies one sheet (its ViewModel key). */
sealed interface UnlockTarget {
    val id: String
    val key: String

    data class Item(override val id: String) : UnlockTarget {
        override val key: String get() = "item:$id"
    }

    data class Pack(override val id: String) : UnlockTarget {
        override val key: String get() = "pack:$id"
    }
}

/** An item to start a fart with ("Log with it" in the Store). */
data class CosmeticPick(val id: String, val type: CosmeticType)

/** Catalog order: sort order, then id. */
val catalogOrder: Comparator<CosmeticItem> = compareBy<CosmeticItem> { it.sortOrder }.thenBy { it.id }

/**
 * The options of one picker, from [cosmeticStatus]: FREE and OWNED are usable, LOCKED is locked, hidden items are
 * left out. Sorted by [catalogOrder]. When no option is usable (no catalog yet, offline first run, only paid items),
 * the bundled starter items are offered instead, so the picker always has a valid choice.
 */
fun cosmeticOptions(catalog: List<CosmeticItem>, owned: Set<String>, type: CosmeticType): List<CosmeticOption> {
    val options = catalog.asSequence()
        .filter { it.type == type }
        .sortedWith(catalogOrder)
        .mapNotNull { item ->
            val status = cosmeticStatus(item, owned) ?: return@mapNotNull null
            CosmeticOption(
                id = item.id,
                name = item.name,
                isFree = item.isFree,
                isLocked = status == CosmeticStatus.LOCKED,
            )
        }
        .toList()
    if (options.any { !it.isLocked }) return options
    return StarterCosmetics.items.filter { it.type == type }
        .map { CosmeticOption(id = it.id, name = it.name, isFree = true, isLocked = false) }
}

/**
 * The free starter cosmetics, bundled. Mirrors the free, active items of `backend/catalog/starter-catalog.json`
 * (checked by StarterCatalogParityTest): the rules accept them only once the catalog is seeded.
 */
object StarterCosmetics {
    val items: List<CosmeticItem> = listOf(
        starter("avatar_free_bean", CosmeticType.AVATAR, "Bean Bandit", 10, "Steals beans, leaves clues."),
        starter("avatar_free_cloud", CosmeticType.AVATAR, "Cloud Nine", 20, "Light, fluffy, guilty."),
        starter("sound_free_classic", CosmeticType.SOUND, "The Classic", 10, "The one that started it all."),
        starter("sound_free_squeak", CosmeticType.SOUND, "Polite Squeak", 20, "Excuse me."),
        starter("sound_free_thunder", CosmeticType.SOUND, "Rolling Thunder", 30, "Weather warning."),
    )

    private fun starter(id: String, type: CosmeticType, name: String, sortOrder: Int, description: String) =
        CosmeticItem(id, type, name, isFree = true, isActive = true, sortOrder, description)
}
