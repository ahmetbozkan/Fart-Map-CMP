package com.ahmetbozkan.fartmap.feature.onboarding.presentation

import com.ahmetbozkan.fartmap.core.domain.session.MAX_AGE
import com.ahmetbozkan.fartmap.core.platform.LegalLinks

/**
 * The birth-year page (`first-run/screens/birth-year.md`). Only the age band is kept; the year never leaves this state.
 * [year] is what stands in the middle of the wheel, null on the neutral "Year" entry. [confirming] is the year the
 * under-13 question is about.
 */
data class AgeGateState(
    val years: List<Int?>,
    val links: LegalLinks,
    val year: Int? = null,
    val confirming: Int? = null,
    val isSubmitting: Boolean = false,
    val isLeaving: Boolean = false,
    val problem: AgeGateProblem? = null,
) {
    val isBusy: Boolean get() = isSubmitting || isLeaving
    val canContinue: Boolean get() = year != null && !isLeaving
}

enum class AgeGateProblem { OFFLINE, FAILED, PAGE_NOT_OPENED }

enum class LegalPage { TERMS, PRIVACY }

/** Every year the gate accepts, oldest first, with the neutral entry (null) between 2000 and 2001. */
fun wheelYears(currentYear: Int): List<Int?> = buildList {
    for (year in currentYear - MAX_AGE..currentYear) {
        add(year)
        if (year == NEUTRAL_AFTER) add(null)
    }
}

private const val NEUTRAL_AFTER = 2000

sealed interface AgeGateAction {
    /** A year, or the neutral entry (null), moved into the middle. */
    data class YearCentered(val year: Int?) : AgeGateAction

    data object Continue : AgeGateAction

    data object ConfirmYear : AgeGateAction

    data object FixYear : AgeGateAction

    data class OpenPage(val page: LegalPage) : AgeGateAction

    data object PageNotOpened : AgeGateAction

    data object Back : AgeGateAction
}

sealed interface AgeGateEvent {
    data class OpenUrl(val url: String) : AgeGateEvent
}
