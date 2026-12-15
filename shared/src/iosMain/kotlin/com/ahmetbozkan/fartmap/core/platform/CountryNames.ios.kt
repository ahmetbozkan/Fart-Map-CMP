package com.ahmetbozkan.fartmap.core.platform

import platform.Foundation.NSLocale
import platform.Foundation.NSLocaleCountryCode
import platform.Foundation.currentLocale

actual fun countryDisplayName(isoCode: String): String? {
    val name = NSLocale.currentLocale.displayNameForKey(NSLocaleCountryCode, isoCode)
    return name?.takeIf { it.isNotBlank() && !it.equals(isoCode, ignoreCase = true) }
}
