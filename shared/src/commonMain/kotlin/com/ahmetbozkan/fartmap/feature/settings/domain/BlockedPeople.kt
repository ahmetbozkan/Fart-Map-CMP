package com.ahmetbozkan.fartmap.feature.settings.domain

import com.ahmetbozkan.fartmap.core.domain.profile.ProfileRepository
import com.ahmetbozkan.fartmap.core.domain.safety.BlockList
import com.ahmetbozkan.fartmap.core.domain.safety.SafetyRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.onStart

/**
 * Someone the user blocked. [displayName] and [avatarId] are null until their public profile is read, or when there is
 * none.
 */
data class BlockedPerson(val uid: String, val displayName: String?, val avatarId: String? = null)

sealed interface BlockedPeopleUpdate {
    /** Newest block first. [fromCache]: only the phone's copy so far (see [BlockList]). */
    data class Loaded(val people: List<BlockedPerson>, val fromCache: Boolean = false) : BlockedPeopleUpdate

    /** The blocks listener failed; subscribing again retries. */
    data object Failed : BlockedPeopleUpdate
}

/**
 * The user's block list with names and avatars (PRIV-01, `SocialSystems.md` §5): the blocked uids joined with each
 * one's public profile. A row never waits for its profile, and the order never depends on it. The blocks flow ending
 * means its listener failed (the [SafetyRepository] contract), which becomes [BlockedPeopleUpdate.Failed]; profile
 * reads retry by themselves and never end.
 */
class ObserveBlockedPeople(
    private val safety: SafetyRepository,
    private val profiles: ProfileRepository,
) {
    /**
     * A change of the block list re-joins every row; each row starts from what was last seen for it in this
     * collection, so the names and avatars already shown don't blink to the fallback meanwhile.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    operator fun invoke(uid: String): Flow<BlockedPeopleUpdate> = flow {
        // Per collection. A StateFlow, because the join (writer) and the next list's seed (reader) run in different
        // coroutines, possibly on different threads; it's written before each list leaves the join.
        val known = MutableStateFlow<Map<String, BlockedPerson>>(emptyMap())
        emitAll(
            safety.observeBlockList(uid)
                .map<BlockList, BlockList?> { it }
                .onCompletion { cause -> if (cause == null) emit(null) }
                .flatMapLatest { list ->
                    val seed = known.value
                    when {
                        list == null -> flowOf(BlockedPeopleUpdate.Failed)
                        list.uids.isEmpty() -> flowOf(BlockedPeopleUpdate.Loaded(emptyList(), list.fromCache))
                        else -> combine(list.uids.map { person(it, seed[it]) }) { people ->
                            val rows = people.toList()
                            known.value = rows.associateBy { it.uid }
                            BlockedPeopleUpdate.Loaded(rows, list.fromCache)
                        }
                    }
                },
        )
    }

    private fun person(uid: String, last: BlockedPerson?): Flow<BlockedPerson> =
        profiles.observePublicProfile(uid)
            .map { BlockedPerson(uid, it?.displayName, it?.avatarId) }
            .onStart { emit(last ?: BlockedPerson(uid, displayName = null)) }
}
