package com.ahmetbozkan.fartmap.core.platform

import platform.Foundation.NSString
import platform.Foundation.decomposedStringWithCompatibilityMapping

// A Kotlin String is bridged to NSString on Apple platforms, so the cast always succeeds at runtime.
@Suppress("CAST_NEVER_SUCCEEDS")
actual fun compatibilityDecompose(text: String): String =
    (text as NSString).decomposedStringWithCompatibilityMapping
