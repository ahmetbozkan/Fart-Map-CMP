package com.ahmetbozkan.fartmap.core.presentation.fart

import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticItem
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticType
import com.ahmetbozkan.fartmap.core.domain.session.SessionState
import com.ahmetbozkan.fartmap.core.domain.visibility.AgeBand
import com.ahmetbozkan.fartmap.core.fakes.FakeCosmeticRepository
import com.ahmetbozkan.fartmap.core.fakes.InMemorySessionRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals

/** The detail's sound card label (`screens/fart-detail.md` decision 5): the name, and the Store tag rule. */
@OptIn(ExperimentalCoroutinesApi::class)
class FartSoundViewModelTest {
    private val foghorn = CosmeticItem("sound_foghorn", CosmeticType.SOUND, "Foghorn", false, true, 10)
    private val classic = CosmeticItem("sound_free_classic", CosmeticType.SOUND, "The Classic", true, true, 20)
    private val cosmetics = FakeCosmeticRepository(catalog = listOf(foghorn, classic), owned = emptySet())
    private val sessions = InMemorySessionRepository(
        SessionState.Active("me", SessionState.Kind.ANONYMOUS, AgeBand.ADULT),
    )

    @BeforeTest fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterTest fun tearDown() = Dispatchers.resetMain()

    private fun label(soundId: String, isOwnFart: Boolean = false) =
        FartSoundViewModel(soundId, isOwnFart, cosmetics, sessions).state.value

    @Test
    fun aPaidSoundYouDontOwnOnSomeoneElsesFartGetsTheTag() {
        assertEquals(SoundLabel(name = "Foghorn", storeTag = true), label("sound_foghorn"))
        assertEquals(listOf("me"), cosmetics.ownedFor)
    }

    @Test
    fun noTagWhenOwnedFreeOrYourOwnFart() {
        assertEquals(SoundLabel(name = "The Classic", storeTag = false), label("sound_free_classic"))
        assertEquals(SoundLabel(name = "Foghorn", storeTag = false), label("sound_foghorn", isOwnFart = true))

        cosmetics.owned.value = setOf("sound_foghorn")

        assertEquals(SoundLabel(name = "Foghorn", storeTag = false), label("sound_foghorn"))
    }

    @Test
    fun noCatalogYetOrAnUnknownSoundIsNamelessAndUntagged() {
        assertEquals(SoundLabel(), label("sound_not_in_catalog"))

        cosmetics.catalog.value = null

        assertEquals(SoundLabel(), label("sound_foghorn"))
    }

    @Test
    fun theNameShowsAtOnceAndTheTagWaitsForOwnedIds() {
        cosmetics.owned.value = null
        val vm = FartSoundViewModel("sound_foghorn", false, cosmetics, sessions)
        assertEquals(SoundLabel(name = "Foghorn", storeTag = false), vm.state.value)

        cosmetics.owned.value = emptySet()

        assertEquals(SoundLabel(name = "Foghorn", storeTag = true), vm.state.value)
    }
}
