package com.ahmetbozkan.fartmap.core.platform

/**
 * The name of the country with ISO 3166-1 alpha-2 [isoCode] in the device language (Locale on Android, NSLocale on
 * iOS), or null when the platform doesn't know it. The caller then shows the code.
 */
expect fun countryDisplayName(isoCode: String): String?
