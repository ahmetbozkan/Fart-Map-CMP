package com.ahmetbozkan.fartmap.core.domain.fart

import com.ahmetbozkan.fartmap.core.observability.AppError

/**
 * Whether a linked fart can be shown to the caller, with the same rules as the map (STORY-01-08-04). [Unavailable]
 * covers every "can't show" outcome (missing, removed, hidden, not public, blocked author, denied read), so a link
 * never reveals whether someone else's non-public fart exists. [Visible.isHidden] is only ever true for the caller's
 * own fart.
 */
sealed interface FartLookup {
    data class Visible(val fart: MapFart, val isHidden: Boolean) : FartLookup

    data object Unavailable : FartLookup

    data class Failed(val error: AppError) : FartLookup
}
