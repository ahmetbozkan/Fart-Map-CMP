package com.ahmetbozkan.fartmap.core.di

import com.ahmetbozkan.fartmap.core.platform.PurchasesClient
import com.ahmetbozkan.fartmap.core.platform.RevenueCatPurchasesClient
import com.ahmetbozkan.fartmap.core.platform.UnavailablePurchasesClient
import org.koin.core.module.Module
import org.koin.dsl.module

/**
 * Purchases for the Android shell. [revenueCatApiKey] is this flavor's public SDK key (`goog_…`, one per Play app);
 * without one the store reports itself unavailable and the rest of the app works.
 */
fun purchasesModule(revenueCatApiKey: String): Module = module {
    single<PurchasesClient> {
        if (revenueCatApiKey.isBlank()) {
            UnavailablePurchasesClient()
        } else {
            RevenueCatPurchasesClient(
                apiKey = revenueCatApiKey,
                environment = get(),
                logger = get(),
            )
        }
    }
}
