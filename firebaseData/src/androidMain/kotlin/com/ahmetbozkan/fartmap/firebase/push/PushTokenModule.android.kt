package com.ahmetbozkan.fartmap.firebase.push

import com.ahmetbozkan.fartmap.core.domain.notifications.DevicePlatform
import com.ahmetbozkan.fartmap.core.platform.PushTokenSource
import org.koin.core.module.Module
import org.koin.dsl.module

// Inert until STORY-01-08-06 wires the real push token.
internal actual val pushTokenModule: Module = module {
    single<PushTokenSource> { UnsupportedPushTokenSource(DevicePlatform.ANDROID) }
}
