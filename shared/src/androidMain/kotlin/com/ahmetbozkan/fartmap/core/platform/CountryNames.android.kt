package com.ahmetbozkan.fartmap.core.platform

import java.util.Locale

actual fun countryDisplayName(isoCode: String): String? {
    val name = Locale("", isoCode).displayCountry
    return name.takeIf { it.isNotBlank() && !it.equals(isoCode, ignoreCase = true) }
}
