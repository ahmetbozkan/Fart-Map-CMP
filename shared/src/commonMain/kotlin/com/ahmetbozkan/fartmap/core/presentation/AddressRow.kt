package com.ahmetbozkan.fartmap.core.presentation

import com.ahmetbozkan.fartmap.core.platform.AppEnvironment

/** Something that needs a public address (settings-safety decision 14): prod hides it without one, dev marks it. */
enum class AddressRow { HIDDEN, MISSING, READY }

fun AppEnvironment.rowFor(address: String?): AddressRow = when {
    address != null -> AddressRow.READY
    this == AppEnvironment.DEV -> AddressRow.MISSING
    else -> AddressRow.HIDDEN
}
