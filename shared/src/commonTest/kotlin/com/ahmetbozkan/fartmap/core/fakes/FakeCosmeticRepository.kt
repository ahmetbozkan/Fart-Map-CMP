package com.ahmetbozkan.fartmap.core.fakes

import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticItem
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticPack
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticRepository
import com.ahmetbozkan.fartmap.core.domain.cosmetics.Entitlements
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.core.observability.AppResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first

/**
 * The catalog, packs and owned ids as hot flows the test sets; [ownedFor] records which uid was asked for. Set
 * [owned] (or [catalog], [packs]) to null to model a value that hasn't loaded yet (nothing is emitted until set).
 */
class FakeCosmeticRepository(
    catalog: List<CosmeticItem>? = emptyList(),
    owned: Set<String>? = emptySet(),
    packs: List<CosmeticPack>? = emptyList(),
) : CosmeticRepository {
    val catalog = MutableStateFlow(catalog)
    val owned = MutableStateFlow(owned)
    val packs = MutableStateFlow(packs)
    val ownedFor = mutableListOf<String>()

    /** The raw mirror; null = nothing read yet. Not derived from [owned]: tests set what they need. */
    val entitlements = MutableStateFlow<Entitlements?>(Entitlements())

    override fun observeCatalog(): Flow<List<CosmeticItem>> = catalog.filterNotNull()

    override fun observePacks(): Flow<List<CosmeticPack>> = packs.filterNotNull()

    override fun observeOwnedItemIds(uid: String): Flow<Set<String>> {
        ownedFor += uid
        return owned.filterNotNull()
    }

    override fun observeEntitlements(uid: String): Flow<Entitlements> = entitlements.filterNotNull()

    /** When set, the server read fails, while [observeEntitlements] still says what it said. */
    var currentError: AppError? = null

    override suspend fun currentEntitlements(uid: String): AppResult<Entitlements> =
        currentError?.let { AppResult.Failure(it) } ?: AppResult.Success(entitlements.filterNotNull().first())
}
