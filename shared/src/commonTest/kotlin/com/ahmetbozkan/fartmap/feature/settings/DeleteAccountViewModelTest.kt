package com.ahmetbozkan.fartmap.feature.settings

import com.ahmetbozkan.fartmap.core.domain.cosmetics.Entitlements
import com.ahmetbozkan.fartmap.core.domain.session.DeletionProgress
import com.ahmetbozkan.fartmap.core.domain.session.SessionState
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.core.observability.AppResult
import com.ahmetbozkan.fartmap.feature.settings.presentation.DeleteAccountAction
import com.ahmetbozkan.fartmap.feature.settings.presentation.DeleteAccountEvent
import com.ahmetbozkan.fartmap.feature.settings.presentation.DeleteAccountState
import com.ahmetbozkan.fartmap.feature.settings.presentation.DeleteAccountViewModel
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
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class DeleteAccountViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val parts = SettingsParts(dispatcher)
    private val events = mutableListOf<DeleteAccountEvent>()

    @BeforeTest fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterTest fun tearDown() = Dispatchers.resetMain()

    private fun test(body: suspend TestScope.() -> Unit) = runTest(dispatcher, testBody = body)

    private fun TestScope.opened(): DeleteAccountViewModel = parts.deleteAccountViewModel().also { vm ->
        backgroundScope.launch { vm.events.collect { events += it } }
        act(vm, DeleteAccountAction.Resumed)
    }

    private fun TestScope.act(vm: DeleteAccountViewModel, vararg actions: DeleteAccountAction) = actions.forEach {
        vm.onAction(it)
        runCurrent()
    }

    private fun TestScope.delete(vm: DeleteAccountViewModel) =
        act(vm, DeleteAccountAction.DeleteTapped, DeleteAccountAction.Confirm)

    @Test
    fun itAsksFirstAndCancelDoesNothing() = test {
        val vm = opened()
        act(vm, DeleteAccountAction.Confirm)
        act(vm, DeleteAccountAction.DeleteTapped)
        assertTrue(vm.state.value.isAsking)

        act(vm, DeleteAccountAction.Cancel, DeleteAccountAction.Confirm)
        assertEquals(DeleteAccountState(), vm.state.value)
        assertEquals(0, parts.deleter.calls)
    }

    @Test
    fun confirmingDeletesOnceEndsTheSessionAndLeavesTheNote() = test {
        val vm = opened()
        delete(vm)

        assertEquals(1, parts.deleter.calls)
        assertEquals(SessionState.SignedOut, parts.sessions.session.value)
        assertEquals(1, parts.resets)
        assertEquals(1, parts.prefs.userScopedClears)
        assertEquals(0, parts.pushDevices.unregisters, "the server deletes the devices")
        assertEquals(DeletionProgress.Stage.DONE, parts.deletion.stage.value)
        assertTrue(vm.state.value.isDeleting, "until the root leaves the shell")
        assertTrue(events.isEmpty())
    }

    @Test
    fun whileDeletingNothingElseWorksNotEvenBack() = test {
        val gate = CompletableDeferred<Unit>()
        parts.deleter.gate = gate
        val vm = opened()
        delete(vm)
        assertTrue(vm.state.value.isDeleting)

        act(vm, DeleteAccountAction.Back, DeleteAccountAction.OpenSubscriptions)
        delete(vm)
        assertTrue(events.isEmpty())
        assertFalse(vm.state.value.isAsking)
        assertEquals(1, parts.deleter.calls)

        gate.complete(Unit)
        runCurrent()
        assertEquals(SessionState.SignedOut, parts.sessions.session.value)
    }

    @Test
    fun aBrokenOffDeletionKeepsTheSessionAndCanBeFinished() = test {
        parts.deleter.result = AppResult.Failure(AppError.Timeout)
        val vm = opened()
        delete(vm)

        assertEquals(DeleteAccountState(isUnfinished = true), vm.state.value)
        assertEquals(parts.guest, parts.sessions.session.value)
        assertEquals(0, parts.resets)
        assertEquals(DeletionProgress.Stage.STARTED, parts.deletion.stage.value)

        parts.deleter.result = AppResult.Success(Unit)
        delete(vm)
        assertEquals(2, parts.deleter.calls)
        assertEquals(SessionState.SignedOut, parts.sessions.session.value)
    }

    @Test
    fun withTheProfileAlreadyGoneANewPageOffersToFinish() = test {
        parts.deleter.result = AppResult.Failure(AppError.Timeout)
        delete(opened())
        parts.sessions.set(SessionState.NeedsAgeBand(SessionState.Kind.LINKED))

        val vm = opened()
        assertEquals(DeleteAccountState(isUnfinished = true), vm.state.value)
        delete(vm)
        assertEquals(DeleteAccountState(isUnfinished = true), vm.state.value, "failed again")

        parts.deleter.result = AppResult.Success(Unit)
        delete(vm)
        assertEquals(SessionState.SignedOut, parts.sessions.session.value)
    }

    @Test
    fun aFailedSignOutAfterTheServerDeletedCanBeFinishedToo() = test {
        // The retried call is a no-op on the server, then the local sign-out runs again.
        parts.sessions.signOutResult = AppResult.Failure(AppError.Unknown)
        val vm = opened()
        delete(vm)
        assertTrue(vm.state.value.isUnfinished)

        parts.sessions.signOutResult = AppResult.Success(Unit)
        delete(vm)
        assertEquals(SessionState.SignedOut, parts.sessions.session.value)
    }

    @Test
    fun knownToBeOfflineNothingStartsUntilTheConnectionIsBack() = test {
        parts.network.online = false
        val vm = opened()
        assertTrue(vm.state.value.isOffline)
        delete(vm)
        assertEquals(DeleteAccountState(isOffline = true), vm.state.value)

        parts.network.online = true
        advanceTimeBy(DeleteAccountViewModel.RECONNECT_CHECK * 2)
        assertFalse(vm.state.value.isOffline)

        act(vm, DeleteAccountAction.DeleteTapped)
        parts.network.online = false
        act(vm, DeleteAccountAction.Confirm)
        assertEquals(DeleteAccountState(isOffline = true), vm.state.value, "lost while the question was open")
        assertEquals(0, parts.deleter.calls)
        parts.network.online = true
        advanceTimeBy(DeleteAccountViewModel.RECONNECT_CHECK * 2)
    }

    @Test
    fun aSubscriberIsToldUntilThePeriodEndsAndCanOpenTheStore() = test {
        val vm = opened()
        assertFalse(vm.state.value.hasAllAccess)
        parts.cosmetics.entitlements.value = Entitlements(allAccessUntilMillis = parts.untilMs)
        runCurrent()
        assertTrue(vm.state.value.hasAllAccess)

        act(vm, DeleteAccountAction.OpenSubscriptions, DeleteAccountAction.PageNotOpened, DeleteAccountAction.Back)
        assertEquals(
            listOf(
                DeleteAccountEvent.OpenUrl("https://example.com/subscriptions"),
                DeleteAccountEvent.ShowPageFailed,
                DeleteAccountEvent.Close,
            ),
            events,
        )

        parts.nowMs = parts.untilMs
        act(vm, DeleteAccountAction.Resumed)
        assertFalse(vm.state.value.hasAllAccess)
    }
}
