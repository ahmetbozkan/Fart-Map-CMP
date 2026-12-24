package com.ahmetbozkan.fartmap.core.platform

/** The store this build sells through, and its page to manage or cancel a subscription. */
data class Storefront(val brand: StoreBrand, val subscriptionsUrl: String)

enum class StoreBrand { GOOGLE_PLAY, APP_STORE }
