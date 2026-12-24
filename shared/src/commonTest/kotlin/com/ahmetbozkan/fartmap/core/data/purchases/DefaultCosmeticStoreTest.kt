package com.ahmetbozkan.fartmap.core.data.purchases

import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticType
import com.ahmetbozkan.fartmap.core.domain.cosmetics.Entitlements
import com.ahmetbozkan.fartmap.core.domain.purchases.PlanPeriod
import com.ahmetbozkan.fartmap.core.domain.purchases.PurchaseProgress
import com.ahmetbozkan.fartmap.core.domain.purchases.PurchaseTarget
import com.ahmetbozkan.fartmap.core.domain.session.SessionState
import com.ahmetbozkan.fartmap.core.domain.visibility.AgeBand
import com.ahmetbozkan.fartmap.core.fakes.FakeCosmeticRepository
import com.ahmetbozkan.fartmap.core.fakes.FakeNetworkStatus
import com.ahmetbozkan.fartmap.core.fakes.FakePurchasesClient
import com.ahmetbozkan.fartmap.core.fakes.InMemorySessionRepository
import com.ahmetbozkan.fartmap.core.observability.AnalyticsEvent
import com.ahmetbozkan.fartmap.core.observability.AnalyticsTracker
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.core.observability.AppResult
import com.ahmetbozkan.fartmap.core.observability.Logger
import com.ahmetbozkan.fartmap.core.platform.DefaultsRemoteConfig
import com.ahmetbozkan.fartmap.core.platform.StorePurchaseResult
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

@OptIn(ExperimentalTime::class, ExperimentalCoroutinesApi::class)
class DefaultCosmeticStoreTest {
    private val sessions = InMemorySessionRepository(
        SessionState.Active("u1", SessionState.Kind.ANONYMOUS, AgeBand.ADULT),
    )
    private val client = FakePurchasesClient()
    private val cosmetics = FakeCosmeticRepository()
    private val network = FakeNetworkStatus()
    private val tracked = mutableListOf<AnalyticsEvent>()
    private val store = DefaultCosmeticStore(
        sessions = sessions,
        purchases = client,
        cosmetics = cosmetics,
        config = DefaultsRemoteConfig(),
        network = network,
        analytics = AnalyticsTracker { tracked += it },
        logger = Logger(emptyList()),
        clock = object : Clock {
            override fun now(): Instant = Instant.fromEpochMilliseconds(NOW)
        },
    )
    private val king = PurchaseTarget.Item("king", CosmeticType.AVATAR)

    private fun mirrorKing() {
        cosmetics.entitlements.value = Entitlements(setOf("king"))
    }

    private fun trackedNames() = tracked.map { it.name to it.params["result_category"] }

    @Test
    fun aPurchaseUnlocksOnlyOnceTheServerMirrorHasIt() = runTest {
        client.onPurchase = ::mirrorKing

        assertEquals(
            listOf(PurchaseProgress.InStore, PurchaseProgress.Unlocking, PurchaseProgress.Unlocked),
            store.buy(king).toList(),
        )
        assertEquals(listOf("purchase u1 default king"), client.calls)
        assertEquals(listOf("purchase_started" to null, "purchase_completed" to "completed"), trackedNames())
        assertEquals("avatar", tracked.first().params["item_type"])
    }

    @Test
    fun aLateMirrorTriggersOneRestoreThenUnlocks() = runTest {
        client.onRestore = ::mirrorKing

        assertEquals(
            listOf(
                PurchaseProgress.InStore,
                PurchaseProgress.Unlocking,
                PurchaseProgress.Restoring,
                PurchaseProgress.Unlocked,
            ),
            store.buy(king).toList(),
        )
        assertEquals("restore u1", client.calls.last())
        assertEquals(DefaultCosmeticStore.MIRROR_TIMEOUT.inWholeMilliseconds, currentTime)
    }

    @Test
    fun aMirrorThatNeverArrivesEndsDelayedAndNeverUnlocked() = runTest {
        client.restoreResult = AppResult.Failure(AppError.NetworkUnavailable)

        val steps = store.buy(king).toList()

        assertEquals(PurchaseProgress.Delayed, steps.last())
        assertTrue(PurchaseProgress.Unlocked !in steps)
        assertEquals(1, client.calls.count { it.startsWith("restore") })
    }

    @Test
    fun anAlreadyOwnedProductIsNeverRestoredUnaskedNorCountedAsASale() = runTest {
        client.purchaseResult = AppResult.Success(StorePurchaseResult.ALREADY_OWNED)

        assertEquals(
            listOf(PurchaseProgress.InStore, PurchaseProgress.AlreadyOwned),
            store.buy(king).toList(),
        )
        assertTrue(client.calls.none { it.startsWith("restore") })
        assertEquals("purchase_failed" to "already_owned", trackedNames().last())
    }

    @Test
    fun anAccountSwitchDuringTheWaitNeverRestoresToTheOldAccount() = runTest {
        client.onPurchase = {
            sessions.set(SessionState.Active("u2", SessionState.Kind.LINKED, AgeBand.ADULT))
        }

        assertEquals(PurchaseProgress.Delayed, store.buy(king).toList().last())
        assertTrue(client.calls.none { it.startsWith("restore") })
    }

    @Test
    fun cancelledPendingAndFailedPurchasesUnlockNothing() = runTest {
        val endings = mapOf(
            AppResult.Success(StorePurchaseResult.CANCELLED) to PurchaseProgress.Cancelled,
            AppResult.Success(StorePurchaseResult.PAYMENT_PENDING) to PurchaseProgress.PaymentPending,
            AppResult.Failure(AppError.StoreUnavailable) to PurchaseProgress.Failed(AppError.StoreUnavailable),
        )
        endings.forEach { (result, ending) ->
            client.purchaseResult = result
            assertEquals(listOf(PurchaseProgress.InStore, ending), store.buy(king).toList())
        }
        assertEquals(
            listOf("cancelled", "payment_pending", "store_unavailable"),
            trackedNames().mapNotNull { it.second },
        )
    }

    @Test
    fun offlineOrSignedOutNeverReachesTheStore() = runTest {
        network.online = false
        assertEquals(PurchaseProgress.Failed(AppError.NetworkUnavailable), store.buy(king).toList().last())
        assertEquals(AppResult.Failure(AppError.NetworkUnavailable), store.products())

        network.online = true
        sessions.set(SessionState.SignedOut)
        assertEquals(PurchaseProgress.Failed(AppError.AuthExpired), store.buy(king).toList().last())
        assertEquals(AppResult.Failure(AppError.AuthExpired), store.restore())
        assertTrue(client.calls.isEmpty())
    }

    @Test
    fun aPackWaitsForEveryItem() = runTest {
        val pack = PurchaseTarget.Pack("pack", setOf("king", "crown"))
        client.onPurchase = ::mirrorKing
        client.onRestore = { cosmetics.entitlements.value = Entitlements(setOf("king", "crown")) }

        assertTrue(PurchaseProgress.Restoring in store.buy(pack).toList())
        assertEquals("pack", tracked.first().params["item_type"])
    }

    @Test
    fun allAccessWaitsForAnUnexpiredPeriod() = runTest {
        cosmetics.entitlements.value = Entitlements(allAccessUntilMillis = NOW - 1)
        client.onRestore = { cosmetics.entitlements.value = Entitlements(allAccessUntilMillis = NOW + 1) }

        val steps = store.buy(PurchaseTarget.AllAccess("all_access:annual", PlanPeriod.ANNUAL)).toList()

        assertTrue(PurchaseProgress.Restoring in steps)
        assertEquals(PurchaseProgress.Unlocked, steps.last())
        assertEquals("subscription", tracked.first().params["item_type"])
    }

    private companion object {
        const val NOW = 1_000_000L
    }
}
