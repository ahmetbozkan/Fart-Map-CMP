package com.ahmetbozkan.fartmap.core.presentation.share

import com.ahmetbozkan.fartmap.core.domain.profile.PublicProfile
import com.ahmetbozkan.fartmap.core.domain.profile.UserStats
import com.ahmetbozkan.fartmap.core.domain.profile.UserStatsUpdate
import com.ahmetbozkan.fartmap.core.domain.session.SessionState
import com.ahmetbozkan.fartmap.core.domain.share.ShareSubject
import com.ahmetbozkan.fartmap.core.domain.share.ShareSurface
import com.ahmetbozkan.fartmap.core.domain.share.ShareTarget
import com.ahmetbozkan.fartmap.core.domain.visibility.AgeBand
import com.ahmetbozkan.fartmap.core.fakes.FakeLocationProvider
import com.ahmetbozkan.fartmap.core.fakes.FakeProfileRepository
import com.ahmetbozkan.fartmap.core.fakes.FakeShareSheet
import com.ahmetbozkan.fartmap.core.fakes.FakeUserStatsRepository
import com.ahmetbozkan.fartmap.core.fakes.InMemorySessionRepository
import com.ahmetbozkan.fartmap.core.observability.AnalyticsEvent
import com.ahmetbozkan.fartmap.core.observability.AnalyticsTracker
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.core.observability.AppResult
import com.ahmetbozkan.fartmap.core.observability.LogRecord
import com.ahmetbozkan.fartmap.core.observability.LogSink
import com.ahmetbozkan.fartmap.core.observability.Logger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Instant

/** Share-fart chunk 3: the share preview's card, render states, share, save and events. */
@OptIn(ExperimentalCoroutinesApi::class)
class SharePreviewViewModelTest {
    private val sessions = InMemorySessionRepository(SessionState.Active("u1", SessionState.Kind.LINKED, AgeBand.ADULT))
    private val profiles = FakeProfileRepository()
    private val stats = FakeUserStatsRepository()
    private val sheet = FakeShareSheet()
    private val location = FakeLocationProvider()
    private val tracked = mutableListOf<AnalyticsEvent>()
    private val logs = mutableListOf<LogRecord>()

    private val noon = Instant.parse("2026-12-19T12:00:00Z")
    private val clock = object : Clock {
        override fun now() = noon
    }
    private val today = LocalDate(2026, 12, 19)
    private val subject = ShareSubject(
        avatarId = "avatar_free_bean",
        flavorStep = 4,
        intensity = 0.72,
        description = "  Elevator.  ",
        loggedAtEpochMs = noon.toEpochMilliseconds(),
    )

    @BeforeTest fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(surface: ShareSurface = ShareSurface.DETAIL) = SharePreviewViewModel(
        subject = subject,
        surface = surface,
        sessions = sessions,
        profiles = profiles,
        userStats = stats,
        shareSheet = sheet,
        location = location,
        analytics = AnalyticsTracker { tracked += it },
        logger = Logger(listOf(LogSink { logs += it })),
        clock = clock,
        zone = TimeZone.UTC,
    )

    private fun named(name: String = "GassyRaccoon") {
        profiles.publicProfiles.value = mapOf("u1" to PublicProfile(displayName = name))
    }

    private fun stats(streak: Int, lastDay: LocalDate) = UserStatsUpdate.Loaded(
        UserStats(
            fartsLogged = 1,
            reactionsReceived = 0,
            daysActive = 1,
            currentStreak = streak,
            lastStreakDay = lastDay
        ),
    )

    private fun TestScope.collect(vm: SharePreviewViewModel): List<SharePreviewEvent> {
        val events = mutableListOf<SharePreviewEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.events.toList(events) }
        return events
    }

    /** The card captured for the current attempt. */
    private fun ready(vm: SharePreviewViewModel, png: ByteArray = byteArrayOf(1, 2, 3)) {
        vm.onAction(SharePreviewAction.Captured(vm.state.value.renderAttempt, png))
    }

    @Test
    fun opensWithThePreviewedEventAndNoCardUntilTheNameIsKnown() = runTest {
        val vm = viewModel(ShareSurface.POST_LOG)

        assertEquals(listOf<AnalyticsEvent>(AnalyticsEvent.ShareCardPreviewed(ShareSurface.POST_LOG)), tracked)
        assertNull(vm.state.value.content)
        assertFalse(vm.state.value.canAct)
    }

    @Test
    fun theCardCarriesTheSubjectYourNameAndNoStreakBeforeStatsLoad() = runTest {
        named()
        val vm = viewModel()

        val content = vm.state.value.content!!
        assertEquals(4, content.flavorStep)
        assertEquals(72, content.intensityPercent)
        assertEquals("Elevator.", content.caption)
        assertEquals("GassyRaccoon", content.displayName)
        assertEquals(0, content.streakDays)
        assertEquals(today, content.day)
        assertEquals(CardRender.DRAWING, vm.state.value.render)
    }

    @Test
    fun theStreakComesFromYourStatsAsShownToday() = runTest {
        named()
        val vm = viewModel()

        stats.emit(stats(streak = 6, lastDay = today))
        assertEquals(6, vm.state.value.content!!.streakDays)

        stats.emit(stats(streak = 6, lastDay = LocalDate(2026, 12, 1)))
        assertEquals(0, vm.state.value.content!!.streakDays, "a lapsed streak shows as none")
    }

    @Test
    fun failedStatsLeaveTheCardWithoutAStreak() = runTest {
        named()
        val vm = viewModel()

        stats.emit(UserStatsUpdate.Failed)

        assertEquals(0, vm.state.value.content!!.streakDays)
    }

    @Test
    fun newContentStartsANewCaptureAndIgnoresTheStaleOne() = runTest {
        named()
        val vm = viewModel()
        ready(vm)
        val firstAttempt = vm.state.value.renderAttempt

        stats.emit(stats(streak = 3, lastDay = today))

        assertEquals(CardRender.DRAWING, vm.state.value.render)
        assertTrue(vm.state.value.renderAttempt > firstAttempt)
        vm.onAction(SharePreviewAction.Captured(firstAttempt, byteArrayOf(9)))
        assertEquals(CardRender.DRAWING, vm.state.value.render, "a stale capture is ignored")
    }

    @Test
    fun aFailedCaptureCanBeRetried() = runTest {
        named()
        val vm = viewModel()
        val attempt = vm.state.value.renderAttempt

        vm.onAction(SharePreviewAction.CaptureFailed(attempt))
        assertEquals(CardRender.FAILED, vm.state.value.render)
        assertEquals("share_card_capture_failed", logs.single().eventName)

        vm.onAction(SharePreviewAction.Retry)
        assertEquals(CardRender.DRAWING, vm.state.value.render)
        assertEquals(attempt + 1, vm.state.value.renderAttempt)
    }

    @Test
    fun shareAndSaveBeforeTheCardIsReadyDoNothing() = runTest {
        named()
        val vm = viewModel()

        vm.onAction(SharePreviewAction.Share("text"))
        vm.onAction(SharePreviewAction.Save)

        assertTrue(sheet.shared.isEmpty())
        assertTrue(sheet.saved.isEmpty())
    }

    @Test
    fun aReportedTargetAfterShareTracksItAndClosesThePreview() = runTest {
        named()
        val vm = viewModel()
        val events = collect(vm)
        ready(vm, byteArrayOf(7))

        vm.onAction(SharePreviewAction.Share("Just dropped a Rattler"))
        assertEquals("Just dropped a Rattler", sheet.shared.single().second)
        assertEquals(listOf<Byte>(7), sheet.shared.single().first.toList())

        sheet.complete(ShareTarget.INSTAGRAM)

        assertTrue(AnalyticsEvent.ShareCreated(ShareSurface.DETAIL, ShareTarget.INSTAGRAM) in tracked)
        assertEquals(listOf<SharePreviewEvent>(SharePreviewEvent.Shared), events)
    }

    @Test
    fun aTargetWithoutAShareInFlightIsIgnored() = runTest {
        named()
        val vm = viewModel()
        val events = collect(vm)
        ready(vm)

        sheet.complete(ShareTarget.TIKTOK)

        assertTrue(events.isEmpty())
        assertTrue(tracked.none { it is AnalyticsEvent.ShareCreated })
    }

    @Test
    fun aSecondTapWhileTheSheetOpensIsIgnored() = runTest {
        named()
        val vm = viewModel()
        ready(vm)
        val gate = CompletableDeferred<Unit>()
        sheet.shareGate = gate

        vm.onAction(SharePreviewAction.Share("t"))
        vm.onAction(SharePreviewAction.Share("t"))
        gate.complete(Unit)

        assertEquals(1, sheet.shared.size)
    }

    @Test
    fun aBackedOutShareNeverBlocksTheNextOne() = runTest {
        named()
        val vm = viewModel()
        ready(vm)

        vm.onAction(SharePreviewAction.Share("t"))
        vm.onAction(SharePreviewAction.Share("t"))

        assertEquals(2, sheet.shared.size)
    }

    @Test
    fun aShareSheetThatFailsToOpenSaysSo() = runTest {
        named()
        val vm = viewModel()
        val events = collect(vm)
        ready(vm)
        sheet.shareResult = AppResult.Failure(AppError.Unknown)

        vm.onAction(SharePreviewAction.Share("t"))
        sheet.complete(ShareTarget.OTHER)

        assertEquals(listOf<SharePreviewEvent>(SharePreviewEvent.ShareFailed), events)
    }

    @Test
    fun aSaveTracksAndConfirms() = runTest {
        named()
        val vm = viewModel(ShareSurface.POST_LOG)
        val events = collect(vm)
        ready(vm)

        vm.onAction(SharePreviewAction.Save)

        assertEquals(1, sheet.saved.size)
        assertTrue(AnalyticsEvent.ShareImageSaved(ShareSurface.POST_LOG) in tracked)
        assertEquals(listOf<SharePreviewEvent>(SharePreviewEvent.Saved), events)
        assertFalse(vm.state.value.saving)
    }

    @Test
    fun aRefusedSaveOffersSettingsAndOtherFailuresSayTryAgain() = runTest {
        named()
        val vm = viewModel()
        val events = collect(vm)
        ready(vm)

        sheet.saveResult = AppResult.Failure(AppError.PermissionDenied)
        vm.onAction(SharePreviewAction.Save)
        sheet.saveResult = AppResult.Failure(AppError.Unknown)
        vm.onAction(SharePreviewAction.Save)

        assertEquals(listOf(SharePreviewEvent.SaveDenied, SharePreviewEvent.SaveFailed), events)
        assertTrue(tracked.none { it is AnalyticsEvent.ShareImageSaved })
    }

    @Test
    fun oneSaveAtATime() = runTest {
        named()
        val vm = viewModel()
        ready(vm)
        val gate = CompletableDeferred<Unit>()
        sheet.saveGate = gate

        vm.onAction(SharePreviewAction.Save)
        assertTrue(vm.state.value.saving)
        vm.onAction(SharePreviewAction.Save)
        assertEquals(1, sheet.saved.size)

        gate.complete(Unit)
        assertFalse(vm.state.value.saving)
    }

    @Test
    fun openSettingsOpensTheAppsSettingsPage() = runTest {
        val vm = viewModel()

        vm.onAction(SharePreviewAction.OpenSettings)

        assertEquals(1, location.settingsOpened)
    }
}
