package com.ahmetbozkan.fartmap.core.navigation

import com.ahmetbozkan.fartmap.core.domain.location.LastMapCamera
import com.ahmetbozkan.fartmap.core.domain.location.MapCamera
import com.ahmetbozkan.fartmap.core.domain.session.DeletionProgress
import com.ahmetbozkan.fartmap.core.domain.session.SessionState
import com.ahmetbozkan.fartmap.core.domain.visibility.AgeBand
import com.ahmetbozkan.fartmap.core.fakes.FakePreferencesRepository
import com.ahmetbozkan.fartmap.core.fakes.FakePushDeviceRegistration
import com.ahmetbozkan.fartmap.core.fakes.InMemorySessionRepository
import com.ahmetbozkan.fartmap.core.observability.AnalyticsEvent
import com.ahmetbozkan.fartmap.core.observability.AnalyticsEvent.SessionKind.ANONYMOUS
import com.ahmetbozkan.fartmap.core.observability.AnalyticsTracker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

@OptIn(ExperimentalCoroutinesApi::class)
class RootViewModelTest {
    private val tracked = mutableListOf<AnalyticsEvent>()
    private val sessions = InMemorySessionRepository()
    private val prefs = FakePreferencesRepository()

    @BeforeTest fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest fun tearDown() = Dispatchers.resetMain()

    private val lastCamera = LastMapCamera()

    private val pushDevices = FakePushDeviceRegistration()
    private val deletion = DeletionProgress()

    private fun viewModel() =
        RootViewModel(sessions, AnalyticsTracker { tracked += it }, prefs, lastCamera, pushDevices, deletion)

    @Test
    fun resumingTheAppSyncsThePushRegistration() = runTest {
        viewModel().onAction(RootAction.AppResumed)

        assertEquals(1, pushDevices.syncs)
    }

    @Test
    fun signOutForgetsWhereTheMapLooked() = runTest {
        viewModel()
        sessions.continueAnonymously()
        lastCamera.update(MapCamera(40.0, 30.0, 12f))

        sessions.signOut()

        assertNull(lastCamera.camera.value)
    }

    @Test
    fun aHalfDeletedAccountFinishesDeletingAndTheNextOneGetsTheAgeGate() = runTest {
        val vm = viewModel()
        fun shown() = rootNavigationFor(null, vm.state.value.session, vm.state.value.isDeleting)
        sessions.continueAnonymously()
        deletion.start()
        assertEquals(MainRoute, shown())

        sessions.set(SessionState.NeedsAgeBand(SessionState.Kind.ANONYMOUS))
        assertEquals(FinishDeletingRoute, shown())

        sessions.signOut()
        sessions.set(SessionState.NeedsAgeBand(SessionState.Kind.ANONYMOUS))
        assertEquals(AgeGateRoute, shown())
    }

    @Test
    fun exposesSessionAndLogsAppOpenOnce() = runTest {
        val vm = viewModel()
        assertEquals(SessionState.SignedOut, vm.state.value.session)
        assertEquals(emptyList<AnalyticsEvent>(), tracked)

        sessions.continueAnonymously()
        sessions.signOut()
        sessions.continueAnonymously()

        assertEquals(SessionState.Active("u1", SessionState.Kind.ANONYMOUS, AgeBand.ADULT), vm.state.value.session)
        assertEquals(listOf<AnalyticsEvent>(AnalyticsEvent.AppOpen(ANONYMOUS, isFirstOpen = true)), tracked)
        assertEquals(
            mapOf<String, Any>("session_kind" to "anonymous", "is_first_open" to true),
            tracked.single().params,
        )
    }

    @Test
    fun laterLaunchesReportNotFirstOpen() = runTest {
        prefs.firstOpenDone = true
        viewModel()
        sessions.continueAnonymously()
        assertEquals(listOf<AnalyticsEvent>(AnalyticsEvent.AppOpen(ANONYMOUS, isFirstOpen = false)), tracked)
    }
}
