package com.ahmetbozkan.fartmap.core.presentation.fart

import com.ahmetbozkan.fartmap.core.fakes.FakeContactHandoff
import com.ahmetbozkan.fartmap.core.platform.AppEnvironment
import com.ahmetbozkan.fartmap.core.platform.EmailDraft
import com.ahmetbozkan.fartmap.core.platform.SupportContact
import com.ahmetbozkan.fartmap.core.presentation.AddressRow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class FartAppealViewModelTest {
    private val contact = FakeContactHandoff()

    @BeforeTest fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest fun tearDown() = Dispatchers.resetMain()

    private fun viewModel(email: String? = "help@example.com", environment: AppEnvironment = AppEnvironment.PROD) =
        FartAppealViewModel(SupportContact(email), contact, environment)

    @Test
    fun theMailHasTheReferenceAndTheVersionAndNothingElse() = runTest {
        viewModel().onAction(FartAppealAction.Ask("f1"))

        assertEquals(
            EmailDraft(
                to = "help@example.com",
                subject = "Please look at my hidden fart",
                body = "\n\n\nFart reference: f1\nFart Map 1.2",
            ),
            contact.drafts.single(),
        )
        assertTrue(contact.copied.isEmpty())
    }

    @Test
    fun withoutAMailAppTheAddressAndReferenceAreCopied() = runTest {
        contact.hasMailApp = false
        val vm = viewModel()
        vm.onAction(FartAppealAction.Ask("f1"))

        assertEquals(listOf("help@example.com\nFart reference: f1"), contact.copied)
        assertEquals(FartAppealEvent.Copied, vm.events.first())
    }

    @Test
    fun withoutAnAddressProdHidesTheLinkAndDevMarksIt() = runTest {
        assertEquals(AddressRow.READY, viewModel().state.value.row)
        assertEquals(AddressRow.HIDDEN, viewModel(email = null).state.value.row)
        val dev = viewModel(email = null, environment = AppEnvironment.DEV)
        assertEquals(AddressRow.MISSING, dev.state.value.row)

        dev.onAction(FartAppealAction.Ask("f1"))
        assertTrue(contact.drafts.isEmpty() && contact.copied.isEmpty())
    }
}
