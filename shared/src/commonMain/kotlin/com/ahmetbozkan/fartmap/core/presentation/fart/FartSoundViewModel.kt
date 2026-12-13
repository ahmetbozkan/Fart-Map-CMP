package com.ahmetbozkan.fartmap.core.presentation.fart

import androidx.lifecycle.viewModelScope
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticRepository
import com.ahmetbozkan.fartmap.core.domain.session.SessionRepository
import com.ahmetbozkan.fartmap.core.domain.session.SessionState
import com.ahmetbozkan.fartmap.core.presentation.StateViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch

/**
 * The detail's sound card label (`screens/fart-detail.md` decision 5). [name] is the catalog name, null until the
 * catalog loads (the card then says "Hear it rip"). [storeTag] shows "In the Store ›": a paid sound the viewer doesn't
 * own, on someone else's fart. Display only: it grants nothing, and the server stays the judge of what a user may use.
 */
data class SoundLabel(val name: String? = null, val storeTag: Boolean = false)

/**
 * Reads [soundId]'s catalog entry and the viewer's owned ids (keyed per sound and ownership in Koin). The name shows
 * as soon as the catalog does; the tag waits for the owned ids, so an owner never sees it flash. A failed owned read
 * comes back empty from the repository, which can only add a tag, never grant anything. No Active session: nothing
 * is owned.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class FartSoundViewModel(
    soundId: String,
    isOwnFart: Boolean,
    cosmetics: CosmeticRepository,
    sessions: SessionRepository,
) : StateViewModel<SoundLabel, Nothing, Nothing>(SoundLabel()) {

    init {
        val owned = sessions.session
            .map { (it as? SessionState.Active)?.uid }
            .distinctUntilChanged()
            .flatMapLatest { uid ->
                uid?.let { cosmetics.observeOwnedItemIds(it).map<Set<String>, Set<String>?> { ids -> ids } }
                    ?: flowOf(emptySet())
            }
            .onStart { emit(null) }
        viewModelScope.launch {
            combine(cosmetics.observeCatalog(), owned) { catalog, ownedIds ->
                val item = catalog.firstOrNull { it.id == soundId }
                SoundLabel(
                    name = item?.name?.takeIf { it.isNotBlank() },
                    storeTag = item != null && !item.isFree && ownedIds != null && soundId !in ownedIds && !isOwnFart,
                )
            }.collect { label -> setState { label } }
        }
    }

    override fun onAction(action: Nothing) = Unit
}
