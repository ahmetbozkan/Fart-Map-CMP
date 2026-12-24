package com.ahmetbozkan.fartmap.core.di

import com.ahmetbozkan.fartmap.core.platform.AdMobRewardedAdProvider
import com.ahmetbozkan.fartmap.core.platform.RewardedAdProvider
import com.ahmetbozkan.fartmap.core.platform.UnavailableRewardedAdProvider
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.Module
import org.koin.dsl.module

/** Rewarded ads for the Android shell. Without this flavor's [rewardedAdUnitId] there is simply never an ad. */
fun adsModule(rewardedAdUnitId: String): Module = module {
    single<RewardedAdProvider> {
        if (rewardedAdUnitId.isBlank()) {
            UnavailableRewardedAdProvider()
        } else {
            AdMobRewardedAdProvider(
                context = androidContext(),
                adUnitId = rewardedAdUnitId,
                activities = get(),
                logger = get(),
            )
        }
    }
}
