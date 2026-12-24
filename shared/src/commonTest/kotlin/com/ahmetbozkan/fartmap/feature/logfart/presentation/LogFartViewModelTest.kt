package com.ahmetbozkan.fartmap.feature.logfart.presentation

import com.ahmetbozkan.fartmap.core.domain.fart.LoggedFart
import com.ahmetbozkan.fartmap.core.domain.fart.NewFart
import com.ahmetbozkan.fartmap.core.domain.location.DeviceLocation
import com.ahmetbozkan.fartmap.core.domain.location.Distance
import com.ahmetbozkan.fartmap.core.domain.location.LocationFuzzer
import com.ahmetbozkan.fartmap.core.domain.location.LocationLookup
import com.ahmetbozkan.fartmap.core.domain.location.LocationPermission
import com.ahmetbozkan.fartmap.core.domain.location.MapLeash
import com.ahmetbozkan.fartmap.core.domain.session.SessionState
import com.ahmetbozkan.fartmap.core.domain.visibility.AgeBand
import com.ahmetbozkan.fartmap.core.domain.visibility.VisibilityMode
import com.ahmetbozkan.fartmap.core.fakes.FakeBannedTermsRepository
import com.ahmetbozkan.fartmap.core.fakes.FakeCosmeticRepository
import com.ahmetbozkan.fartmap.core.fakes.FakeFartRepository
import com.ahmetbozkan.fartmap.core.fakes.FakeLocationProvider
import com.ahmetbozkan.fartmap.core.fakes.FakeLogDraftRepository
import com.ahmetbozkan.fartmap.core.fakes.FakeNetworkStatus
import com.ahmetbozkan.fartmap.core.fakes.FakePreferencesRepository
import com.ahmetbozkan.fartmap.core.fakes.FakeRewardedUnlockRepository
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
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.TimeZone
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/** Quick log (STORY-01-04-02): acceptance 1–8 and 12. */
@OptIn(ExperimentalCoroutinesApi::class, ExperimentalTime::class)
class LogFartViewModelTest {
    private val now = 1_764_000_000_000L
    private val clock = object : Clock {
        override fun now(): Instant = Instant.fromEpochMilliseconds(now)
    }
    private val here = DeviceLocation(41.05, 29.02)
    private val roughly = DeviceLocation(41.06, 29.03, isApproximate = true)
    private val cached = DeviceLocation(40.99, 29.10)

    private val sessions = InMemorySessionRepository(adult())
    private val preferences = FakePreferencesRepository()
    private val location =
        FakeLocationProvider(status = LocationPermission.GRANTED, lookup = LocationLookup.Found(here))
    private val network = FakeNetworkStatus()
    private val farts = FakeFartRepository()
    private val drafts = FakeLogDraftRepository()
    private val tracked = mutableListOf<AnalyticsEvent>()
    private val logs = mutableListOf<LogRecord>()

    private var bannedTerms = FakeBannedTermsRepository()

    @BeforeTest fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest fun tearDown() = Dispatchers.resetMain()

    private fun adult() = SessionState.Active("me", SessionState.Kind.ANONYMOUS, AgeBand.ADULT)

    private fun teen() = SessionState.Active("me", SessionState.Kind.ANONYMOUS, AgeBand.TEEN)

    private val unlocks = FakeRewardedUnlockRepository()

    private fun viewModel(entry: AnalyticsEvent.LogEntry = AnalyticsEvent.LogEntry.FAB) = LogFartViewModel(
        entry = entry,
        sessions = sessions,
        preferences = preferences,
        location = location,
        network = network,
        farts = farts,
        cosmetics = FakeCosmeticRepository(),
        unlocks = unlocks,
        drafts = drafts,
        bannedTerms = bannedTerms,
        analytics = AnalyticsTracker { tracked += it },
        logger = Logger(sinks = listOf(LogSink { logs += it })),
        clock = clock,
        zone = TimeZone.UTC,
    )

    private fun TestScope.events(vm: LogFartViewModel): List<LogFartEvent> {
        val events = mutableListOf<LogFartEvent>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { vm.events.toList(events) }
        return events
    }

    private val submitted get() = tracked.filterIsInstance<AnalyticsEvent.LogSubmitted>()

    // Acceptance 1: visibility default

    @Test
    fun anAdultWithoutASavedChoiceGetsPublicAndAllThreeOptions() = runTest {
        val state = viewModel().state.value

        assertEquals(VisibilityMode.PUBLIC, state.visibility)
        assertEquals(VisibilityMode.entries.toList(), state.allowedVisibilities)
    }

    @Test
    fun aTeenGetsFollowersAndIsNeverOfferedPublic() = runTest {
        sessions.set(teen())

        val state = viewModel().state.value

        assertEquals(VisibilityMode.FOLLOWERS, state.visibility)
        assertEquals(listOf(VisibilityMode.FOLLOWERS, VisibilityMode.PRIVATE), state.allowedVisibilities)
    }

    @Test
    fun aSavedChoiceThatIsStillAllowedWins() = runTest {
        sessions.set(teen())
        preferences.lastVisibility = VisibilityMode.PRIVATE

        assertEquals(VisibilityMode.PRIVATE, viewModel().state.value.visibility)
    }

    @Test
    fun aSavedPublicFallsBackToFollowersForATeen() = runTest {
        sessions.set(teen())
        preferences.lastVisibility = VisibilityMode.PUBLIC

        assertEquals(VisibilityMode.FOLLOWERS, viewModel().state.value.visibility)
    }

    @Test
    fun aVisibilityThatIsNotAllowedIsIgnored() = runTest {
        sessions.set(teen())
        val vm = viewModel()

        vm.onAction(LogFartAction.VisibilitySelected(VisibilityMode.PUBLIC))

        assertEquals(VisibilityMode.FOLLOWERS, vm.state.value.visibility)
    }

    // Acceptance 2: location with permission

    @Test
    fun withPermissionTheDeviceFixResolvesWithoutAsking() = runTest {
        val state = viewModel().state.value

        assertEquals(LocationStep.Resolved(here, LocationSource.DEVICE), state.location)
        assertEquals(0, location.requests)
        assertFalse(state.isApproximate)
    }

    @Test
    fun anApproximateFixIsRoughlyHereAndStillLogs() = runTest {
        location.lookup = LocationLookup.Found(roughly)

        val state = viewModel().state.value

        assertTrue(state.isApproximate)
        assertTrue(state.canSubmit)
    }

    @Test
    fun turnOnPreciseUpgradesThenLooksUpAgain() = runTest {
        location.lookup = LocationLookup.Found(roughly)
        val vm = viewModel()
        location.lookup = LocationLookup.Found(here)
        location.upgradeResult = true

        vm.onAction(LogFartAction.TurnOnPrecise)

        assertEquals(1, location.upgrades)
        assertEquals(LocationStep.Resolved(here, LocationSource.DEVICE), vm.state.value.location)
        assertFalse(vm.state.value.isApproximate)
    }

    @Test
    fun aFailedFixFallsBackToTheCachedOne() = runTest {
        location.lookup = LocationLookup.Unavailable
        location.lastKnown = cached

        assertEquals(LocationStep.Resolved(cached, LocationSource.DEVICE), viewModel().state.value.location)
    }

    @Test
    fun aSlowFixTimesOutToTheCachedOne() = runTest {
        location.lookupGate = CompletableDeferred()
        location.lastKnown = cached
        val vm = viewModel()
        assertEquals(LocationStep.Locating, vm.state.value.location)

        advanceTimeBy(LogFartViewModel.FIX_TIMEOUT.inWholeMilliseconds + 1)

        assertEquals(LocationStep.Resolved(cached, LocationSource.DEVICE), vm.state.value.location)
    }

    @Test
    fun noFixAndNoCacheIsUnavailable() = runTest {
        location.lookup = LocationLookup.Unavailable

        assertEquals(LocationStep.Missing(MissingReason.UNAVAILABLE), viewModel().state.value.location)
    }

    @Test
    fun locationServicesOffIsSaid() = runTest {
        location.lookup = LocationLookup.ServicesOff

        assertEquals(LocationStep.Missing(MissingReason.SERVICES_OFF), viewModel().state.value.location)
    }

    // Acceptance 3: location without permission

    @Test
    fun openingTheScreenNeverPrompts() = runTest {
        location.status = LocationPermission.NOT_DETERMINED

        val state = viewModel().state.value

        assertEquals(0, location.requests)
        assertEquals(0, location.lookups)
        assertEquals(LocationStep.Missing(MissingReason.NEEDS_PERMISSION), state.location)
    }

    @Test
    fun useMyLocationAsksOnceAndLooksUpTheFixWhenGranted() = runTest {
        location.status = LocationPermission.NOT_DETERMINED
        val vm = viewModel()

        vm.onAction(LogFartAction.UseMyLocation)

        assertEquals(1, location.requests)
        assertEquals(listOf(true), location.requestedPrecise, "the sheet asks for precise (Android: fine)")
        assertEquals(LocationStep.Resolved(here, LocationSource.DEVICE), vm.state.value.location)
        assertEquals(
            listOf(AnalyticsEvent.LocationPermissionResult(AnalyticsEvent.LocationPermissionResult.Result.GRANTED)),
            tracked.filterIsInstance<AnalyticsEvent.LocationPermissionResult>(),
        )
    }

    @Test
    fun aSecondTapWhileThePromptIsShowingNeverAsksTwice() = runTest {
        location.status = LocationPermission.NOT_DETERMINED
        val prompt = CompletableDeferred<Unit>()
        location.requestGate = prompt
        val vm = viewModel()

        vm.onAction(LogFartAction.UseMyLocation)
        vm.onAction(LogFartAction.UseMyLocation)
        prompt.complete(Unit)

        assertEquals(1, location.requests)
        assertEquals(1, location.lookups)
        assertEquals(LocationStep.Resolved(here, LocationSource.DEVICE), vm.state.value.location)
    }

    @Test
    fun aDeniedAskStaysMissingWithNoFallback() = runTest {
        location.status = LocationPermission.NOT_DETERMINED
        location.requestResult = LocationPermission.DENIED
        val vm = viewModel()

        vm.onAction(LogFartAction.UseMyLocation)

        assertEquals(LocationStep.Missing(MissingReason.NEEDS_PERMISSION), vm.state.value.location)
        assertEquals(0, location.lookups)
    }

    @Test
    fun aBlockedAskOffersTheSettings() = runTest {
        location.status = LocationPermission.NOT_DETERMINED
        location.requestResult = LocationPermission.BLOCKED
        val vm = viewModel()

        vm.onAction(LogFartAction.UseMyLocation)
        vm.onAction(LogFartAction.OpenSettings)

        assertEquals(LocationStep.Missing(MissingReason.BLOCKED), vm.state.value.location)
        assertEquals(1, location.settingsOpened)
    }

    @Test
    fun alreadyBlockedNeverPrompts() = runTest {
        location.status = LocationPermission.BLOCKED
        val vm = viewModel()

        vm.onAction(LogFartAction.UseMyLocation)

        assertEquals(LocationStep.Missing(MissingReason.BLOCKED), vm.state.value.location)
        assertEquals(0, location.requests)
    }

    // Adjust within the 500 m leash (ADR-0032, log-sheet decision 3)

    @Test
    fun adjustStartsAtThePointWithALeashAroundTheFix() = runTest {
        val vm = viewModel()

        vm.onAction(LogFartAction.StartAdjust)

        val adjust = vm.state.value.adjust
        assertEquals(MapLeash(here.lat, here.lng), adjust?.leash)
        assertEquals(here, adjust?.center)
        assertFalse(vm.state.value.canSubmit, "no log while adjusting")
    }

    @Test
    fun adjustIsUnavailableWithoutAFix() = runTest {
        location.status = LocationPermission.NOT_DETERMINED
        val vm = viewModel()

        vm.onAction(LogFartAction.StartAdjust)

        assertNull(vm.state.value.adjust)
    }

    @Test
    fun aSpotInsideTheLeashIsUsedAsIs() = runTest {
        val vm = viewModel()

        vm.onAction(LogFartAction.StartAdjust)
        vm.onAction(LogFartAction.AdjustMoved(41.051, 29.021))
        vm.onAction(LogFartAction.ConfirmAdjust)

        val state = vm.state.value
        assertEquals(LocationStep.Resolved(DeviceLocation(41.051, 29.021), LocationSource.PIN), state.location)
        assertNull(state.adjust)
        assertTrue(state.isDirty)
    }

    @Test
    fun aSpotPastTheLeashIsPulledBackToWithin500Metres() = runTest {
        val vm = viewModel()

        vm.onAction(LogFartAction.StartAdjust)
        vm.onAction(LogFartAction.AdjustMoved(41.10, 29.10))
        vm.onAction(LogFartAction.ConfirmAdjust)

        val point = (vm.state.value.location as LocationStep.Resolved).point
        val meters = Distance.meters(here.lat, here.lng, point.lat, point.lng)
        assertTrue(meters <= MapLeash.DEFAULT_RADIUS_METERS + 1.0, "$meters m")
        assertTrue(meters >= MapLeash.DEFAULT_RADIUS_METERS - 5.0, "on the edge, $meters m")
    }

    @Test
    fun aLateDeviceFixNeverOverwritesAPlacedPin() = runTest {
        val vm = viewModel()
        vm.onAction(LogFartAction.StartAdjust)
        vm.onAction(LogFartAction.AdjustMoved(41.051, 29.021))
        vm.onAction(LogFartAction.ConfirmAdjust)

        vm.onAction(LogFartAction.UseMyLocation)

        assertEquals(LocationSource.PIN, (vm.state.value.location as LocationStep.Resolved).source)
    }

    @Test
    fun cancellingAdjustKeepsThePreviousPoint() = runTest {
        val vm = viewModel()

        vm.onAction(LogFartAction.StartAdjust)
        vm.onAction(LogFartAction.AdjustMoved(41.051, 29.021))
        vm.onAction(LogFartAction.CancelAdjust)

        assertEquals(LocationStep.Resolved(here, LocationSource.DEVICE), vm.state.value.location)
        assertNull(vm.state.value.adjust)
    }

    // Acceptance 5: submit gate and back

    @Test
    fun letItRipIsDisabledUntilAPointIsResolved() = runTest {
        location.status = LocationPermission.NOT_DETERMINED
        val vm = viewModel()
        assertFalse(vm.state.value.canSubmit)

        vm.onAction(LogFartAction.Submit)

        assertTrue(farts.created.isEmpty())
        assertTrue(submitted.isEmpty())
    }

    @Test
    fun whileUploadingBackTheSecondTapAndAdjustDoNothing() = runTest {
        val vm = viewModel()
        val events = events(vm)
        val seen = mutableListOf<LogStatus>()
        farts.onCreate = {
            seen += vm.state.value.status
            vm.onAction(LogFartAction.Close)
            vm.onAction(LogFartAction.StartAdjust)
            vm.onAction(LogFartAction.Submit)
        }

        vm.onAction(LogFartAction.Submit)

        assertEquals(listOf(LogStatus.UPLOADING), seen)
        assertEquals(1, farts.created.size)
        assertNull(vm.state.value.adjust)
        assertEquals(listOf(LogFartEvent.Ripped::class, LogFartEvent.Finished::class), events.map { it::class })
    }

    @Test
    fun backClosesTheScreen() = runTest {
        val vm = viewModel()
        val events = events(vm)

        vm.onAction(LogFartAction.Close)

        assertEquals(listOf<LogFartEvent>(LogFartEvent.Closed), events)
    }

    // Acceptance 6, 7, 12: hand-off

    @Test
    fun letItRipHandsOffTheQuickLogDefaults() = runTest {
        val vm = viewModel()

        vm.onAction(LogFartAction.Submit)

        assertEquals(
            listOf(
                "me" to NewFart(
                    lat = here.lat,
                    lng = here.lng,
                    timestampEpochMs = now,
                    avatarId = "avatar_free_bean",
                    flavorLevel = 3,
                    intensityValue = 0.5,
                    descriptionText = null,
                    soundId = null,
                    visibility = VisibilityMode.PUBLIC,
                    timeZoneId = "UTC",
                ),
            ),
            farts.created,
        )
    }

    @Test
    fun aSuccessfulHandOffFinishesWithThePublicPointOnly() = runTest {
        val vm = viewModel()
        val events = events(vm)

        vm.onAction(LogFartAction.Submit)

        val public = LocationFuzzer.project("fart-1", here.lat, here.lng)
        val logged = LoggedFart(
            "fart-1",
            public.publicLat,
            public.publicLng,
            VisibilityMode.PUBLIC,
            queuedOffline = false,
            avatarId = vm.state.value.avatarId,
            flavorStep = DEFAULT_FLAVOR,
            // What the logged card's Share draws (share-fart chunk 3).
            intensity = vm.state.value.intensity,
            description = null,
            loggedAtEpochMs = vm.state.value.timestampEpochMs,
        )
        assertEquals(listOf(LogFartEvent.Ripped(null), LogFartEvent.Finished(logged)), events)
        assertEquals("fart-1", drafts.sent?.first)
        assertNotEquals(here.lat, logged.publicLat)
        assertEquals(LogStatus.SUCCESS, vm.state.value.status)
        assertEquals(VisibilityMode.PUBLIC, preferences.lastVisibility)
    }

    @Test
    fun finishedWaitsForTheVisibilityToBeSaved() = runTest {
        val save = CompletableDeferred<Unit>()
        preferences.visibilitySaveGate = save
        val vm = viewModel()
        val events = events(vm)

        vm.onAction(LogFartAction.Submit)
        assertTrue(events.none { it is LogFartEvent.Finished })
        assertNull(preferences.lastVisibility)

        save.complete(Unit)
        assertEquals(VisibilityMode.PUBLIC, preferences.lastVisibility)
        assertTrue(events.last() is LogFartEvent.Finished)
    }

    @Test
    fun offlineTheHandOffStillSucceedsAndSaysSo() = runTest {
        network.online = false
        val vm = viewModel()
        val events = events(vm)

        vm.onAction(LogFartAction.Submit)

        assertEquals(LogStatus.OFFLINE, vm.state.value.status)
        assertTrue(events.filterIsInstance<LogFartEvent.Finished>().single().logged.queuedOffline)
        assertEquals(true, submitted.single().params["offline"])
    }

    @Test
    fun theSelectedVisibilityIsWhatIsHandedOff() = runTest {
        // Mandatory regression (PoC failure): every selection round-trips to the write.
        VisibilityMode.entries.forEach { mode ->
            preferences.lastLogAt = null // each open is its own first log, not inside the cooldown
            val vm = viewModel()
            vm.onAction(LogFartAction.VisibilitySelected(mode))
            vm.onAction(LogFartAction.Submit)

            assertEquals(mode, farts.created.last().second.visibility)
            assertEquals(mode, preferences.lastVisibility)
        }
    }

    @Test
    fun analyticsTrackOpenAndTapWithCategoriesOnly() = runTest {
        sessions.set(teen())
        val vm = viewModel()

        vm.onAction(LogFartAction.Submit)

        assertEquals(AnalyticsEvent.LogStarted(AnalyticsEvent.LogEntry.FAB), tracked.first())
        assertEquals(
            listOf(
                AnalyticsEvent.LogSubmitted(
                    visibility = VisibilityMode.FOLLOWERS,
                    hasDescription = false,
                    hasSound = false,
                    avatarIsFree = true,
                    offline = false,
                ),
            ),
            submitted,
        )
    }

    // Acceptance 8: failure

    @Test
    fun aFailedHandOffKeepsEverythingAndCanBeRetried() = runTest {
        farts.result = AppResult.Failure(AppError.ValidationFailed("lat"))
        val vm = viewModel()
        val events = events(vm)
        vm.onAction(LogFartAction.VisibilitySelected(VisibilityMode.PRIVATE))

        vm.onAction(LogFartAction.Submit)

        val failed = vm.state.value
        assertEquals(LogStatus.FAILED, failed.status)
        assertEquals(AppError.ValidationFailed("lat"), failed.error)
        assertEquals(VisibilityMode.PRIVATE, failed.visibility)
        assertEquals(LocationStep.Resolved(here, LocationSource.DEVICE), failed.location)
        assertNull(preferences.lastVisibility)
        assertTrue(events.isEmpty())
        assertEquals("log_submit_failed", logs.single().eventName)

        farts.result = AppResult.Success("fart-2")
        vm.onAction(LogFartAction.Submit)

        assertEquals(2, farts.created.size)
        assertEquals(LogStatus.SUCCESS, vm.state.value.status)
        assertNull(vm.state.value.error)
    }

    @Test
    fun aSessionThatIsNoLongerActiveFailsWithoutWriting() = runTest {
        val vm = viewModel()
        sessions.set(SessionState.SignedOut)

        vm.onAction(LogFartAction.Submit)

        assertTrue(farts.created.isEmpty())
        assertEquals(AppError.AuthExpired, vm.state.value.error)
    }

    // Where it was opened from (log_started.entry)

    @Test
    fun logStartedCarriesTheEntry() = runTest {
        viewModel(AnalyticsEvent.LogEntry.FEED_EMPTY)

        assertEquals(AnalyticsEvent.LogStarted(AnalyticsEvent.LogEntry.FEED_EMPTY), tracked.first())
        assertEquals("feed_empty", tracked.first().params["entry"])
    }

    // The rip moment (log-sheet decision 11)

    @Test
    fun theRipCarriesTheChosenSoundAndStampsTheLastLogTime() = runTest {
        val vm = viewModel()
        val events = events(vm)
        vm.onAction(LogFartAction.SoundSelected("sound_free_thunder"))

        vm.onAction(LogFartAction.Submit)

        assertEquals(LogFartEvent.Ripped("sound_free_thunder"), events.filterIsInstance<LogFartEvent.Ripped>().single())
        assertEquals(now, preferences.lastLogAt)
    }

    @Test
    fun aFailedHandOffNeitherRipsNorStartsTheCooldown() = runTest {
        farts.result = AppResult.Failure(AppError.Unknown)
        val vm = viewModel()
        val events = events(vm)

        vm.onAction(LogFartAction.Submit)

        assertTrue(events.none { it is LogFartEvent.Ripped })
        assertNull(preferences.lastLogAt)
    }

    // Cooldown (ADR-0033, log-sheet decision 4)

    @Test
    fun withinAMinuteOfTheLastLogTheButtonCountsDown() = runTest {
        preferences.lastLogAt = now - 18_000
        val vm = viewModel()

        assertEquals(42, vm.state.value.cooldownSeconds)
        assertFalse(vm.state.value.canSubmit)
        vm.onAction(LogFartAction.FlavorSelected(5))
        assertEquals(5, vm.state.value.flavor, "fields stay editable")
        vm.onAction(LogFartAction.Submit)
        assertTrue(farts.created.isEmpty())

        advanceTimeBy(41_001)
        assertEquals(1, vm.state.value.cooldownSeconds)
        advanceTimeBy(1_000)
        assertEquals(0, vm.state.value.cooldownSeconds)
        assertTrue(vm.state.value.canSubmit)
        assertEquals(1, tracked.count { it == AnalyticsEvent.LogThrottled })
    }

    @Test
    fun anOldLastLogHasNoCooldownAndNoThrottleEvent() = runTest {
        preferences.lastLogAt = now - 61_000

        val state = viewModel().state.value

        assertEquals(0, state.cooldownSeconds)
        assertTrue(tracked.none { it == AnalyticsEvent.LogThrottled })
    }

    // The story check (log-sheet decision 9)

    @Test
    fun aBannedTermBlocksTheLogUntilItIsGone() = runTest {
        bannedTerms = FakeBannedTermsRepository(listOf("badword"))
        val vm = viewModel()

        vm.onAction(LogFartAction.DescriptionChanged("such a BADWORD moment"))

        val flagged = vm.state.value
        assertEquals(1, flagged.storyFlags.size)
        assertEquals("BADWORD", flagged.description.substring(flagged.storyFlags[0].start, flagged.storyFlags[0].end))
        assertFalse(flagged.canSubmit)
        vm.onAction(LogFartAction.Submit)
        assertTrue(farts.created.isEmpty())

        vm.onAction(LogFartAction.DescriptionChanged("such a lovely moment"))
        assertTrue(vm.state.value.storyFlags.isEmpty())
        assertTrue(vm.state.value.canSubmit)
    }

    @Test
    fun storyBlockedIsTrackedOncePerOpenWithoutTheText() = runTest {
        bannedTerms = FakeBannedTermsRepository(listOf("badword"))
        val vm = viewModel()

        vm.onAction(LogFartAction.DescriptionChanged("badword"))
        vm.onAction(LogFartAction.DescriptionChanged("fine"))
        vm.onAction(LogFartAction.DescriptionChanged("badword again"))

        val blocked = tracked.filter { it == AnalyticsEvent.StoryBlocked }
        assertEquals(1, blocked.size)
        assertTrue(blocked.single().params.isEmpty())
    }

    // Offline line above the button

    @Test
    fun offlineAtOpenShowsTheLine() = runTest {
        network.online = false

        assertTrue(viewModel().state.value.isOffline)
    }
}
