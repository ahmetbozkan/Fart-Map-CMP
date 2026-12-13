package com.ahmetbozkan.fartmap.core.presentation.fart

import com.ahmetbozkan.fartmap.core.domain.profile.PublicProfile
import com.ahmetbozkan.fartmap.core.fakes.FakeProfileRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.milliseconds

/** The sheet's author line (`screens/fart-sheet-preview.md`): one profile read, a placeholder until it answers. */
@OptIn(ExperimentalCoroutinesApi::class)
class FartAuthorViewModelTest {
    private val profiles = FakeProfileRepository()
    private val dispatcher = UnconfinedTestDispatcher()

    @BeforeTest fun setUp() = Dispatchers.setMain(dispatcher)

    @AfterTest fun tearDown() = Dispatchers.resetMain()

    @Test
    fun loadingUntilTheProfileAnswersThenTheName() = runTest(dispatcher) {
        val vm = FartAuthorViewModel("u1", profiles)
        assertEquals(AuthorName.Loading, vm.state.value)

        profiles.publicProfiles.value = mapOf("u1" to PublicProfile(displayName = " gassy_gatsby "))

        assertEquals(AuthorName.Known("gassy_gatsby"), vm.state.value)
    }

    /** fart-detail decision 15: the server-written supporter flag reaches the author line (the badge). */
    @Test
    fun theSupporterFlagComesWithTheName() = runTest(dispatcher) {
        profiles.publicProfiles.value = mapOf("u1" to PublicProfile(displayName = "gatsby", isSupporter = true))

        val vm = FartAuthorViewModel("u1", profiles)

        assertEquals(AuthorName.Known("gatsby", isSupporter = true), vm.state.value)
    }

    @Test
    fun noProfileIsUnknown() = runTest(dispatcher) {
        val vm = FartAuthorViewModel("u1", profiles)

        profiles.publicProfiles.value = mapOf("u1" to null)

        assertEquals(AuthorName.Unknown, vm.state.value)
    }

    @Test
    fun aBlankNameIsUnknown() = runTest(dispatcher) {
        val vm = FartAuthorViewModel("u1", profiles)

        profiles.publicProfiles.value = mapOf("u1" to PublicProfile(displayName = "  "))

        assertEquals(AuthorName.Unknown, vm.state.value)
    }

    @Test
    fun itReadsOnceAndStopsListening() = runTest(dispatcher) {
        val vm = FartAuthorViewModel("u1", profiles)
        profiles.publicProfiles.value = mapOf("u1" to PublicProfile(displayName = "first"))

        profiles.publicProfiles.value = mapOf("u1" to PublicProfile(displayName = "renamed"))

        assertEquals(AuthorName.Known("first"), vm.state.value)
        assertEquals(0, profiles.publicProfiles.subscriptionCount.value)
    }

    @Test
    fun noAnswerInTimeIsUnknown() = runTest(dispatcher) {
        val vm = FartAuthorViewModel("u1", profiles)

        advanceTimeBy(FartAuthorViewModel.NAME_TIMEOUT - 1.milliseconds)
        assertEquals(AuthorName.Loading, vm.state.value)

        advanceTimeBy(2.milliseconds)
        assertEquals(AuthorName.Unknown, vm.state.value)
    }

    @Test
    fun onlyTheAuthorsProfileCounts() = runTest(dispatcher) {
        val vm = FartAuthorViewModel("u1", profiles)

        profiles.publicProfiles.value = mapOf("u2" to PublicProfile(displayName = "someone_else"))

        assertEquals(AuthorName.Loading, vm.state.value)
    }
}
