package com.ahmetbozkan.fartmap.feature.onboarding.presentation

import androidx.lifecycle.viewModelScope
import com.ahmetbozkan.fartmap.core.domain.preferences.PreferencesRepository
import com.ahmetbozkan.fartmap.core.domain.session.DeclaredAge
import com.ahmetbozkan.fartmap.core.domain.session.SessionRepository
import com.ahmetbozkan.fartmap.core.domain.session.SignOut
import com.ahmetbozkan.fartmap.core.domain.session.declaredAge
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.core.observability.AppResult
import com.ahmetbozkan.fartmap.core.observability.Logger
import com.ahmetbozkan.fartmap.core.platform.CURRENT_TERMS_VERSION
import com.ahmetbozkan.fartmap.core.platform.LegalLinks
import com.ahmetbozkan.fartmap.core.presentation.StateViewModel
import kotlinx.coroutines.launch

/**
 * Collects a birth year and hands it to the session together with the Terms version shown above the button. Navigation
 * is session-driven: admitted → Map, under 13 → the blocked page, back → signed out → Welcome. Nothing here logs or
 * stores the year.
 */
class AgeGateViewModel(
    private val sessions: SessionRepository,
    private val signOut: SignOut,
    private val preferences: PreferencesRepository,
    links: LegalLinks,
    private val logger: Logger,
    private val currentYear: () -> Int,
) : StateViewModel<AgeGateState, AgeGateAction, AgeGateEvent>(AgeGateState(wheelYears(currentYear()), links)) {

    override fun onAction(action: AgeGateAction) {
        // Always followed, also while busy: a rolling wheel reports each year only once.
        if (action is AgeGateAction.YearCentered) return setState { copy(year = action.year) }
        if (state.value.isBusy) return
        when (action) {
            is AgeGateAction.YearCentered -> Unit
            AgeGateAction.Continue -> onContinue()
            AgeGateAction.ConfirmYear -> state.value.confirming?.let(::submit)
            AgeGateAction.FixYear -> setState { copy(confirming = null) }
            is AgeGateAction.OpenPage -> open(action.page)
            AgeGateAction.PageNotOpened -> onPageNotOpened()
            AgeGateAction.Back -> leave()
        }
    }

    private fun onContinue() {
        val year = state.value.year ?: return
        if (declaredAge(year, currentYear()) == DeclaredAge.UNDER_13) {
            askOnceOrSubmit(year)
        } else {
            submit(year)
        }
    }

    /** One correction per install, also after going back or restarting: a second year under 13 blocks. */
    private fun askOnceOrSubmit(year: Int) {
        setState { copy(isSubmitting = true, problem = null) }
        viewModelScope.launch {
            if (preferences.consumeAgeQuestion()) {
                setState { copy(confirming = year, isSubmitting = false) }
            } else {
                submit(year)
            }
        }
    }

    private fun submit(year: Int) {
        setState { copy(confirming = null, isSubmitting = true, problem = null) }
        viewModelScope.launch {
            val result = sessions.declareBirthYear(year, CURRENT_TERMS_VERSION)
            setState { copy(isSubmitting = false, problem = result.problem()) }
        }
    }

    private fun leave() {
        setState { copy(confirming = null, isLeaving = true, problem = null) }
        viewModelScope.launch {
            val result = signOut()
            setState { copy(isLeaving = false, problem = result.problem()) }
        }
    }

    private fun open(page: LegalPage) {
        val links = state.value.links
        val url = when (page) {
            LegalPage.TERMS -> links.termsUrl
            LegalPage.PRIVACY -> links.privacyUrl
        }
        if (url != null) sendEvent(AgeGateEvent.OpenUrl(url))
    }

    private fun onPageNotOpened() {
        logger.warn(
            feature = "onboarding",
            operation = "open_legal_page",
            event = "page_not_opened",
            error = AppError.Unknown,
        )
        setState { copy(problem = AgeGateProblem.PAGE_NOT_OPENED) }
    }

    private fun AppResult<*>.problem(): AgeGateProblem? = when {
        this !is AppResult.Failure -> null
        error == AppError.NetworkUnavailable -> AgeGateProblem.OFFLINE
        else -> AgeGateProblem.FAILED
    }
}
