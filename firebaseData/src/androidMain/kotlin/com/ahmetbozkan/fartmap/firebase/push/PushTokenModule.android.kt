package com.ahmetbozkan.fartmap.firebase.push

import com.ahmetbozkan.fartmap.core.platform.PushTokenSource
import org.koin.core.module.Module
import org.koin.dsl.bind
import org.koin.dsl.module

// Bound by its own type too: FartMapMessagingService reports token changes to it.
internal actual val pushTokenModule: Module = module {
    single { AndroidPushTokenSource(FirebaseMessagingClient(), get()) } bind PushTokenSource::class
}
