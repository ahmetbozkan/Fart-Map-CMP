package com.ahmetbozkan.fartmap.feature.settings

import com.ahmetbozkan.fartmap.core.domain.cosmetics.Entitlements
import com.ahmetbozkan.fartmap.core.domain.notifications.NotificationChoices
import com.ahmetbozkan.fartmap.core.domain.notifications.NotificationKind
import com.ahmetbozkan.fartmap.core.domain.notifications.NotificationPermission
import com.ahmetbozkan.fartmap.core.domain.session.LinkOutcome
import com.ahmetbozkan.fartmap.core.domain.session.SessionState
import com.ahmetbozkan.fartmap.core.domain.visibility.AgeBand
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.core.observability.AppResult
import com.ahmetbozkan.fartmap.core.platform.AppEnvironment
import com.ahmetbozkan.fartmap.core.platform.LegalLinks
import com.ahmetbozkan.fartmap.core.presentation.AddressRow
import com.ahmetbozkan.fartmap.core.presentation.unlock.UnlocksUnderway
import com.ahmetbozkan.fartmap.feature.settings.presentation.LegalPage
import com.ahmetbozkan.fartmap.feature.settings.presentation.SettingsAction
import com.ahmetbozkan.fartmap.feature.settings.presentation.SettingsEvent
import com.ahmetbozkan.fartmap.feature.settings.presentation.SettingsNote
import com.ahmetbozkan.fartmap.feature.settings.presentation.SettingsViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.LocalDate
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

/** The account, purchases, notification and help rows of Settings; [SettingsViewModelTest] has the rest. */
@OptIn(ExperimentalCoroutinesApi::class)
class SettingsAccountTest {
    private val dispatcher = StandardTestDispatcher()
    private val parts = SettingsParts(dispatcher)

    @BeforeTest fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterTest fun tearDown() = Dispatchers.resetMain()

    private fun test(body: suspend TestScope.() -> Unit) = runTest(dispatcher, testBody = body)

    private fun TestScope.opened(environment: AppEnvironment = AppEnvironment.PROD): SettingsViewModel =
        parts.viewModel(environment).also {
            it.onAction(SettingsAction.Resumed)
            runCurrent()
        }

    private fun TestScope.act(vm: SettingsViewModel, vararg actions: SettingsAction) = actions.forEach {
        vm.onAction(it)
        runCurrent()
    }

    private fun TestScope.recording(vm: SettingsViewModel): List<SettingsEvent> {
        val events = mutableListOf<SettingsEvent>()
        backgroundScope.launch { vm.events.collect { events += it } }
        runCurrent()
        return events
    }

    private fun note(note: SettingsNote) = listOf<SettingsEvent>(SettingsEvent.ShowNote(note))

    private fun trackedNames() = parts.tracked.map { it.name }

    // The account.

    @Test
    fun aGuestLinksGoogleAndTheRowFollows() = test {
        parts.sessions.linkGate = CompletableDeferred()
        val vm = opened()
        val events = recording(vm)
        assertTrue(vm.state.value.isGuest)

        act(vm, SettingsAction.LinkGoogle, SettingsAction.LinkGoogle)
        assertTrue(vm.state.value.isLinking)
        assertEquals(1, parts.sessions.linkRequests)

        parts.sessions.linkGate?.complete(Unit)
        runCurrent()
        assertFalse(vm.state.value.isLinking)
        assertFalse(vm.state.value.isGuest)
        assertEquals(note(SettingsNote.LINKED), events)
        assertEquals(listOf("account_linked"), trackedNames())

        act(vm, SettingsAction.LinkGoogle)
        assertEquals(1, parts.sessions.linkRequests, "a linked user has nothing to link")
    }

    @Test
    fun aTakenGoogleAccountIsExplainedACancelSaysNothingAndAFailureIsShown() = test {
        val vm = opened()
        val events = recording(vm)

        parts.sessions.linkResult = AppResult.Failure(AppError.Conflict)
        act(vm, SettingsAction.LinkGoogle)
        parts.sessions.linkResult = AppResult.Success(LinkOutcome.CANCELLED)
        act(vm, SettingsAction.LinkGoogle)
        parts.sessions.linkResult = AppResult.Failure(AppError.NetworkUnavailable)
        act(vm, SettingsAction.LinkGoogle)

        assertEquals(
            note(SettingsNote.LINK_CONFLICT) + SettingsEvent.ShowMessage(AppError.NetworkUnavailable),
            events,
        )
        assertTrue(vm.state.value.isGuest)
        assertTrue(trackedNames().isEmpty())
    }

    @Test
    fun linkingFromTheSignOutQuestionClosesItAndNeverSignsOut() = test {
        val vm = opened()

        act(vm, SettingsAction.SignOutTapped, SettingsAction.LinkGoogle)

        assertNull(vm.state.value.signOutPrompt)
        assertEquals(1, parts.sessions.linkRequests)
        assertEquals(0, parts.sessions.signOutRequests)
        assertTrue(parts.sessions.session.value is SessionState.Active)
    }

    @Test
    fun nobodyLeavesWhileLinking() = test {
        parts.sessions.linkGate = CompletableDeferred()
        val vm = opened()
        val events = recording(vm)

        act(vm, SettingsAction.LinkGoogle, SettingsAction.SignOutTapped, SettingsAction.DeleteAccountTapped)

        assertNull(vm.state.value.signOutPrompt, "it would still ask as for a guest after the link lands")
        assertTrue(events.isEmpty())
    }

    // Purchases.

    @Test
    fun onlyASubscriberCanOpenAllAccess() = test {
        val vm = opened()
        act(vm, SettingsAction.OpenAllAccess)
        assertNull(vm.state.value.allAccessUntil)
        assertFalse(vm.state.value.isAllAccessOpen)

        parts.cosmetics.entitlements.value = Entitlements(allAccessUntilMillis = parts.untilMs)
        runCurrent()
        assertEquals(LocalDate(2027, 3, 14), vm.state.value.allAccessUntil)
        act(vm, SettingsAction.OpenAllAccess)
        assertTrue(vm.state.value.isAllAccessOpen)
        act(vm, SettingsAction.CloseAllAccess)
        assertFalse(vm.state.value.isAllAccessOpen)
    }

    @Test
    fun aPeriodThatEndedWhileAwayDisappearsOnReturn() = test {
        parts.cosmetics.entitlements.value = Entitlements(allAccessUntilMillis = parts.untilMs)
        val vm = opened()

        parts.nowMs = parts.untilMs + 1
        act(vm, SettingsAction.OpenAllAccess, SettingsAction.Resumed)

        assertFalse(vm.state.value.isAllAccessOpen)
        assertNull(vm.state.value.allAccessUntil)
    }

    @Test
    fun restoringAlwaysAsksFirst() = test {
        val vm = opened()

        act(vm, SettingsAction.ConfirmRestore)
        act(vm, SettingsAction.RestoreTapped)
        assertTrue(vm.state.value.restorePrompt)
        act(vm, SettingsAction.CancelRestore, SettingsAction.ConfirmRestore)

        assertFalse(vm.state.value.restorePrompt)
        assertEquals(0, parts.store.restores)
    }

    @Test
    fun aRestoreIsDoneOnceTheServerGrantsSomething() = test {
        val vm = opened()
        val events = recording(vm)

        act(vm, SettingsAction.RestoreTapped, SettingsAction.ConfirmRestore)
        assertTrue(vm.state.value.isRestoring)
        assertTrue(events.isEmpty(), "the store is done, but nothing arrived yet")
        act(vm, SettingsAction.RestoreTapped)
        assertFalse(vm.state.value.restorePrompt, "one at a time")

        parts.cosmetics.entitlements.value = Entitlements(itemIds = setOf("king"))
        runCurrent()
        assertFalse(vm.state.value.isRestoring)
        assertEquals(note(SettingsNote.RESTORED), events)
        assertEquals(mapOf("source" to "settings", "result_category" to "completed"), parts.tracked.single().params)
    }

    @Test
    fun aRestoreThatBringsNothingSaysSoOnlyAfterTheServerHadItsTime() = test {
        val vm = opened()
        val events = recording(vm)

        act(vm, SettingsAction.RestoreTapped, SettingsAction.ConfirmRestore)
        advanceTimeBy(UnlocksUnderway.RESTORE_WAIT - 1.seconds)
        assertTrue(vm.state.value.isRestoring)
        advanceTimeBy(2.seconds)

        assertFalse(vm.state.value.isRestoring)
        assertEquals(note(SettingsNote.NOTHING_TO_RESTORE), events)
    }

    @Test
    fun whatTheyAlreadyOwnedIsNotTakenForARestoredPurchase() = test {
        parts.cosmetics.entitlements.value = Entitlements(itemIds = setOf("king"))
        val vm = opened()
        val events = recording(vm)

        act(vm, SettingsAction.RestoreTapped, SettingsAction.ConfirmRestore)
        assertTrue(vm.state.value.isRestoring)
        assertTrue(events.isEmpty())

        parts.cosmetics.entitlements.value = Entitlements(setOf("king"), allAccessUntilMillis = parts.untilMs)
        runCurrent()
        assertFalse(vm.state.value.isRestoring)
        assertEquals(note(SettingsNote.RESTORED), events)
    }

    @Test
    fun anOwnerWithNothingNewStillHearsThatEverythingIsHere() = test {
        parts.cosmetics.entitlements.value = Entitlements(itemIds = setOf("king"))
        val vm = opened()
        val events = recording(vm)

        act(vm, SettingsAction.RestoreTapped, SettingsAction.ConfirmRestore)
        advanceTimeBy(UnlocksUnderway.RESTORE_WAIT + 1.seconds)

        assertEquals(note(SettingsNote.RESTORED), events)
    }

    @Test
    fun aFailedOrOfflineRestoreSaysWhich() = test {
        val vm = opened()
        val events = recording(vm)

        parts.store.restoreResult = AppResult.Failure(AppError.NetworkUnavailable)
        act(vm, SettingsAction.RestoreTapped, SettingsAction.ConfirmRestore)
        parts.store.restoreResult = AppResult.Failure(AppError.StoreUnavailable)
        act(vm, SettingsAction.RestoreTapped, SettingsAction.ConfirmRestore)

        assertEquals(note(SettingsNote.RESTORE_OFFLINE) + note(SettingsNote.RESTORE_FAILED), events)
        assertFalse(vm.state.value.isRestoring)
    }

    @Test
    fun aRestoreGoesOnWithoutTheScreenAndAReopenedOneShowsIt() = test {
        parts.store.restoreGate = CompletableDeferred()
        act(opened(), SettingsAction.RestoreTapped, SettingsAction.ConfirmRestore)

        val reopened = opened()
        val events = recording(reopened)
        assertTrue(reopened.state.value.isRestoring)

        parts.cosmetics.entitlements.value = Entitlements(itemIds = setOf("king"))
        parts.store.restoreGate?.complete(Unit)
        runCurrent()
        assertFalse(reopened.state.value.isRestoring)
        assertEquals(note(SettingsNote.RESTORED), events)
        assertEquals(1, parts.store.restores)
        assertEquals(1, parts.tracked.size)
    }

    @Test
    fun aBuildWithoutAStoreHasNothingToRestore() = test {
        parts.store.isAvailable = false
        val vm = opened()

        act(vm, SettingsAction.RestoreTapped)

        assertFalse(vm.state.value.canRestore)
        assertFalse(vm.state.value.restorePrompt)
    }

    // Notifications.

    @Test
    fun theSwitchesAreUnknownUntilTheAccountAnswersAndThenWriteOnlyChanges() = test {
        parts.choices.choices.value = null
        val vm = opened()
        act(vm, SettingsAction.SetNotifications(NotificationKind.REACTIONS, false))
        assertNull(vm.state.value.notifications)
        assertTrue(parts.choices.writes.isEmpty())

        parts.choices.choices.value = NotificationChoices(reactions = true, follows = false)
        runCurrent()
        act(
            vm,
            SettingsAction.SetNotifications(NotificationKind.REACTIONS, true),
            SettingsAction.SetNotifications(NotificationKind.FOLLOWS, false),
            SettingsAction.SetNotifications(NotificationKind.REACTIONS, false),
        )
        assertEquals(listOf(Triple("u1", NotificationKind.REACTIONS, false)), parts.choices.writes)
        assertEquals(NotificationChoices(reactions = false, follows = false), vm.state.value.notifications)
    }

    @Test
    fun aChoiceThatCantBeSavedStaysAndSaysSo() = test {
        parts.choices.result = AppResult.Failure(AppError.Unknown)
        val vm = opened()
        val events = recording(vm)

        act(vm, SettingsAction.SetNotifications(NotificationKind.FOLLOWS, false))

        assertEquals(NotificationChoices(), vm.state.value.notifications)
        assertEquals(listOf<SettingsEvent>(SettingsEvent.ShowMessage(AppError.Unknown)), events)
    }

    @Test
    fun aSilentPhoneIsNoticedAndTheSwitchesStayUsable() = test {
        parts.permission.status = NotificationPermission.ASKABLE
        val vm = opened()
        assertTrue(vm.state.value.isPhoneSilent)
        act(vm, SettingsAction.SetNotifications(NotificationKind.FOLLOWS, false))
        assertEquals(1, parts.choices.writes.size)

        act(vm, SettingsAction.TurnOnNotifications)
        assertFalse(vm.state.value.isPhoneSilent)
        assertEquals(listOf("notification_permission_result"), trackedNames())
    }

    @Test
    fun aBlockedPhoneOpensItsSettingsAndTheNoticeGoesOnReturn() = test {
        parts.permission.status = NotificationPermission.BLOCKED
        val vm = opened()

        act(vm, SettingsAction.TurnOnNotifications)
        assertEquals(1, parts.permission.settingsOpened)
        assertTrue(vm.state.value.isPhoneSilent)
        assertTrue(trackedNames().isEmpty(), "nobody answered a question")

        parts.permission.status = NotificationPermission.GRANTED
        act(vm, SettingsAction.Resumed)
        assertFalse(vm.state.value.isPhoneSilent)
    }

    // Ads, help and legal.

    @Test
    fun adPrivacyShowsOnlyWhereItsNeededAndAsksForTheRightAge() = test {
        val without = opened()
        act(without, SettingsAction.OpenAdPrivacy)
        assertFalse(without.state.value.showAdPrivacy)
        assertEquals(0, parts.ads.privacyForms)

        parts.ads.needsPrivacy = true
        parts.ads.privacyResult = AppResult.Failure(AppError.Unknown)
        parts.sessions.set(SessionState.Active("u1", SessionState.Kind.LINKED, AgeBand.TEEN))
        val vm = opened()
        val events = recording(vm)
        act(vm, SettingsAction.OpenAdPrivacy)
        assertTrue(vm.state.value.showAdPrivacy)
        assertEquals(1, parts.ads.privacyForms)
        assertEquals(listOf(false, true), parts.ads.privacyChecks)
        assertEquals(listOf<SettingsEvent>(SettingsEvent.ShowMessage(AppError.Unknown)), events)
    }

    @Test
    fun missingAddressesAreHiddenInProdAndMarkedInDev() = test {
        parts.supportEmail = null
        parts.links = LegalLinks(termsUrl = null, privacyUrl = "https://example.com/privacy")

        val prod = opened().state.value
        assertEquals(AddressRow.HIDDEN, prod.contact)
        assertEquals(AddressRow.HIDDEN, prod.terms)
        assertEquals(AddressRow.READY, prod.privacy)

        val dev = opened(AppEnvironment.DEV)
        assertEquals(AddressRow.MISSING, dev.state.value.contact)
        assertEquals(AddressRow.MISSING, dev.state.value.terms)
        val events = recording(dev)
        act(dev, SettingsAction.ContactUs, SettingsAction.OpenLegalPage(LegalPage.TERMS))
        assertTrue(events.isEmpty())
        assertTrue(parts.contact.drafts.isEmpty())
    }

    @Test
    fun aMailCarriesOnlyTheVersionAndThePhoneType() = test {
        val vm = opened()

        act(vm, SettingsAction.ContactUs)

        val draft = parts.contact.drafts.single()
        assertEquals("help@example.com", draft.to)
        assertEquals("Fart Map 1.2\nPixel 9, Android 16", draft.body.trim())
        assertFalse("u1" in draft.subject + draft.body)
        assertTrue(parts.contact.copied.isEmpty())
    }

    @Test
    fun withoutAMailAppTheAddressIsCopied() = test {
        parts.contact.hasMailApp = false
        val vm = opened()
        val events = recording(vm)

        act(vm, SettingsAction.ContactUs)

        assertEquals(listOf("help@example.com"), parts.contact.copied)
        assertEquals(note(SettingsNote.ADDRESS_COPIED), events)
    }

    @Test
    fun legalPagesOpenAndAPhoneWithoutABrowserSaysSo() = test {
        val vm = opened()
        val events = recording(vm)

        act(
            vm,
            SettingsAction.OpenLegalPage(LegalPage.TERMS),
            SettingsAction.OpenLegalPage(LegalPage.PRIVACY),
            SettingsAction.PageNotOpened,
        )

        assertEquals(
            listOf(
                SettingsEvent.OpenUrl("https://example.com/terms"),
                SettingsEvent.OpenUrl("https://example.com/privacy"),
                SettingsEvent.ShowNote(SettingsNote.PAGE_FAILED),
            ),
            events,
        )
    }
}
