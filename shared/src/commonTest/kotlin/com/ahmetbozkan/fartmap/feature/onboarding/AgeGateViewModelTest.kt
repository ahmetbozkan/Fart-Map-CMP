package com.ahmetbozkan.fartmap.feature.onboarding

import com.ahmetbozkan.fartmap.core.domain.session.AgeGateOutcome
import com.ahmetbozkan.fartmap.core.domain.session.LinkOutcome
import com.ahmetbozkan.fartmap.core.domain.session.LocalDataReset
import com.ahmetbozkan.fartmap.core.domain.session.LocalResetLock
import com.ahmetbozkan.fartmap.core.domain.session.SessionRepository
import com.ahmetbozkan.fartmap.core.domain.session.SessionState
import com.ahmetbozkan.fartmap.core.domain.session.SignInOutcome
import com.ahmetbozkan.fartmap.core.domain.session.SignOut
import com.ahmetbozkan.fartmap.core.domain.write.AppWriteScope
import com.ahmetbozkan.fartmap.core.fakes.FakeLocalResetMarker
import com.ahmetbozkan.fartmap.core.fakes.FakePreferencesRepository
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.core.observability.AppResult
import com.ahmetbozkan.fartmap.core.observability.Logger
import com.ahmetbozkan.fartmap.core.platform.CURRENT_TERMS_VERSION
import com.ahmetbozkan.fartmap.core.platform.LegalLinks
import com.ahmetbozkan.fartmap.feature.onboarding.presentation.AgeGateAction
import com.ahmetbozkan.fartmap.feature.onboarding.presentation.AgeGateEvent
import com.ahmetbozkan.fartmap.feature.onboarding.presentation.AgeGateProblem
import com.ahmetbozkan.fartmap.feature.onboarding.presentation.AgeGateViewModel
import com.ahmetbozkan.fartmap.feature.onboarding.presentation.LegalPage
import com.ahmetbozkan.fartmap.feature.onboarding.presentation.wheelYears
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private const val THIS_YEAR = 2026

private object NoWrites : AppWriteScope {
    override fun launchWrite(op: String, key: String?, block: suspend () -> Unit) = error("not used")
    override fun cancelPending() = Unit
}

private class RecordingSessions(var result: AppResult<AgeGateOutcome> = AppResult.Success(AgeGateOutcome.ADMITTED)) :
    SessionRepository {
    val declared = mutableListOf<Pair<Int, Int>>()
    var gate: CompletableDeferred<Unit>? = null
    var signOuts = 0
    var signOutResult: AppResult<Unit> = AppResult.Success(Unit)
    override val session: StateFlow<SessionState> =
        MutableStateFlow(SessionState.NeedsAgeBand(SessionState.Kind.ANONYMOUS))
    override suspend fun continueAnonymously(): AppResult<Unit> = AppResult.Success(Unit)
    override suspend fun signInWithGoogle(): AppResult<SignInOutcome> = AppResult.Success(SignInOutcome.SIGNED_IN)
    override suspend fun linkGoogle(): AppResult<LinkOutcome> = AppResult.Success(LinkOutcome.LINKED)
    override suspend fun declareBirthYear(birthYear: Int, acceptedTermsVersion: Int): AppResult<AgeGateOutcome> {
        declared += birthYear to acceptedTermsVersion
        gate?.await()
        return result
    }
    override suspend fun signOut(): AppResult<Unit> {
        signOuts++
        return signOutResult
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class AgeGateViewModelTest {
    private val sessions = RecordingSessions()
    private val preferences = FakePreferencesRepository()

    @BeforeTest fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(links: LegalLinks = LegalLinks("https://t.example", "https://p.example")) = AgeGateViewModel(
        sessions = sessions,
        signOut = SignOut(
            sessions,
            NoWrites,
            LocalDataReset { AppResult.Success(Unit) },
            preferences,
            FakeLocalResetMarker(),
            LocalResetLock(),
        ),
        preferences = preferences,
        links = links,
        logger = Logger(sinks = emptyList()),
        currentYear = { THIS_YEAR },
    )

    private fun AgeGateViewModel.answer(year: Int?) {
        onAction(AgeGateAction.YearCentered(year))
        onAction(AgeGateAction.Continue)
    }

    @Test
    fun theWheelHoldsEveryAcceptedYearAndTheNeutralEntryAfter2000() {
        val years = wheelYears(THIS_YEAR)
        assertEquals(1906, years.first())
        assertEquals(2026, years.last())
        assertEquals(listOf(2000, null, 2001), years.subList(years.indexOf(null) - 1, years.indexOf(null) + 2))
        assertEquals((1906..2026).toList(), years.filterNotNull())
    }

    @Test
    fun nothingIsChosenAtFirstAndTheNeutralEntryNeverCounts() = runTest {
        val vm = viewModel()
        assertNull(vm.state.value.year)
        assertFalse(vm.state.value.canContinue)
        vm.answer(1998)
        assertEquals(1, sessions.declared.size)
        vm.answer(null)
        assertFalse(vm.state.value.canContinue)
        assertEquals(1, sessions.declared.size)
    }

    @Test
    fun theYearGoesWithTheTermsVersionOnScreen() = runTest {
        val vm = viewModel()
        vm.answer(1998)
        assertEquals(listOf(1998 to CURRENT_TERMS_VERSION), sessions.declared)
        assertNull(vm.state.value.confirming)
        assertFalse(vm.state.value.isBusy)
    }

    @Test
    fun onlyYearsThatLeadToABlockAreAskedAbout() = runTest {
        val vm = viewModel()
        vm.answer(THIS_YEAR - 13) // may still be 12
        assertEquals(THIS_YEAR - 13, vm.state.value.confirming)
        assertEquals(emptyList(), sessions.declared)

        vm.onAction(AgeGateAction.FixYear)
        assertNull(vm.state.value.confirming)
        assertEquals(emptyList(), sessions.declared)

        vm.answer(THIS_YEAR - 14)
        assertNull(vm.state.value.confirming)
        assertEquals(listOf(THIS_YEAR - 14), sessions.declared.map { it.first })
    }

    @Test
    fun yesSendsTheYearTheQuestionNamedEvenIfTheWheelRolledOn() = runTest {
        val vm = viewModel()
        vm.answer(2015)
        vm.onAction(AgeGateAction.YearCentered(2016))
        vm.onAction(AgeGateAction.ConfirmYear)
        assertEquals(listOf(2015), sessions.declared.map { it.first })
    }

    @Test
    fun yesWithoutAQuestionDoesNothing() = runTest {
        val vm = viewModel()
        vm.onAction(AgeGateAction.YearCentered(2015))
        vm.onAction(AgeGateAction.ConfirmYear)
        assertEquals(emptyList(), sessions.declared)
    }

    @Test
    fun whileSavingNothingElseCounts() = runTest {
        sessions.gate = CompletableDeferred()
        val vm = viewModel()
        vm.answer(1998)
        assertTrue(vm.state.value.isSubmitting)
        vm.answer(1970)
        vm.onAction(AgeGateAction.Back)
        assertEquals(1, sessions.declared.size)
        assertEquals(0, sessions.signOuts)
    }

    @Test
    fun aRetryAfterAFailureSendsTheYearTheWheelSettledOn() = runTest {
        sessions.result = AppResult.Failure(AppError.Unknown)
        val gate = CompletableDeferred<Unit>()
        sessions.gate = gate
        val vm = viewModel()
        vm.answer(1998)
        vm.onAction(AgeGateAction.YearCentered(1995))
        gate.complete(Unit)
        vm.onAction(AgeGateAction.Continue)
        assertEquals(listOf(1998, 1995), sessions.declared.map { it.first })
    }

    @Test
    fun aSecondYearUnder13BlocksWithoutAskingAlsoOnAFreshPage() = runTest {
        val first = viewModel()
        first.answer(2015)
        first.onAction(AgeGateAction.FixYear)
        first.answer(2014)
        assertNull(first.state.value.confirming)
        assertEquals(listOf(2014), sessions.declared.map { it.first })

        val afterBack = viewModel()
        afterBack.answer(2016)
        assertNull(afterBack.state.value.confirming)
        assertEquals(listOf(2014, 2016), sessions.declared.map { it.first })
    }

    @Test
    fun aFailureStaysAsALineWithTheYearUntilTheNextTry() = runTest {
        sessions.result = AppResult.Failure(AppError.NetworkUnavailable)
        val vm = viewModel()
        vm.answer(1998)
        assertEquals(AgeGateProblem.OFFLINE, vm.state.value.problem)
        assertEquals(1998, vm.state.value.year)

        sessions.result = AppResult.Failure(AppError.AuthExpired)
        vm.onAction(AgeGateAction.Continue)
        assertEquals(AgeGateProblem.FAILED, vm.state.value.problem)

        sessions.gate = CompletableDeferred()
        vm.onAction(AgeGateAction.Continue)
        assertNull(vm.state.value.problem)
    }

    @Test
    fun backSignsOutAndAFailureKeepsThePage() = runTest {
        sessions.signOutResult = AppResult.Failure(AppError.Unknown)
        val vm = viewModel()
        vm.onAction(AgeGateAction.Back)
        assertEquals(1, sessions.signOuts)
        assertEquals(AgeGateProblem.FAILED, vm.state.value.problem)
        assertFalse(vm.state.value.isBusy)

        sessions.signOutResult = AppResult.Success(Unit)
        vm.onAction(AgeGateAction.Back)
        assertEquals(2, sessions.signOuts)
        assertNull(vm.state.value.problem)
        assertEquals(emptyList(), sessions.declared)
    }

    @Test
    fun eachLinkOpensItsOwnPageAndAPhoneWithoutABrowserIsTold() = runTest {
        val vm = viewModel()
        vm.onAction(AgeGateAction.OpenPage(LegalPage.TERMS))
        assertEquals(AgeGateEvent.OpenUrl("https://t.example"), vm.events.first())
        vm.onAction(AgeGateAction.OpenPage(LegalPage.PRIVACY))
        assertEquals(AgeGateEvent.OpenUrl("https://p.example"), vm.events.first())
        vm.onAction(AgeGateAction.PageNotOpened)
        assertEquals(AgeGateProblem.PAGE_NOT_OPENED, vm.state.value.problem)
    }
}
