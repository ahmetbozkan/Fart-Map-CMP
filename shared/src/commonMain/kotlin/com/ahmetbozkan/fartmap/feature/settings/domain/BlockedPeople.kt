package com.ahmetbozkan.fartmap.feature.settings.domain

import com.ahmetbozkan.fartmap.core.domain.profile.ProfileRepository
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

/** Someone the user blocked. [displayName] is null until their public profile is read, or when there is none. */
data class BlockedPerson(val uid: String, val displayName: String?)

sealed interface BlockedPeopleUpdate {
    /** Named people first (by name, ignoring case), then the unnamed ones; ties by uid so the order never jumps. */
    data class Loaded(val people: List<BlockedPerson>) : BlockedPeopleUpdate

    /** The blocks listener failed; subscribing again retries. */
    data object Failed : BlockedPeopleUpdate
}

/**
 * The user's block list with names (PRIV-01, `SocialSystems.md` §5): the blocked uids joined with each one's public
 * display name. A row never waits for its name. The blocks flow ending means its listener failed (the
 * [SafetyRepository.observeBlockedUids] contract), which becomes [BlockedPeopleUpdate.Failed]; profile reads retry by
 * themselves and never end.
 */
class ObserveBlockedPeople(
    private val safety: SafetyRepository,
    private val profiles: ProfileRepository,
) {
    /**
     * A change of the blocked set re-joins every row; each row starts from the name last seen for it in this
     * collection, so the names already shown don't blink to the fallback (and the order doesn't jump) meanwhile.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    operator fun invoke(uid: String): Flow<BlockedPeopleUpdate> = flow {
        // Per collection. A StateFlow, because the join (writer) and the next set's seed (reader) run in different
        // coroutines, possibly on different threads; it's written before each list leaves the join.
        val known = MutableStateFlow<Map<String, String?>>(emptyMap())
        emitAll(
            safety.observeBlockedUids(uid)
                .map<Set<String>, Set<String>?> { it }
                .onCompletion { cause -> if (cause == null) emit(null) }
                .flatMapLatest { uids ->
                    val seed = known.value
                    when {
                        uids == null -> flowOf(BlockedPeopleUpdate.Failed)
                        uids.isEmpty() -> flowOf(BlockedPeopleUpdate.Loaded(emptyList()))
                        else -> combine(uids.map { person(it, seed[it]) }) { people ->
                            val rows = people.toList()
                            known.value = rows.associate { it.uid to it.displayName }
                            BlockedPeopleUpdate.Loaded(sorted(rows))
                        }
                    }
                },
        )
    }

    private fun person(uid: String, lastName: String?): Flow<BlockedPerson> =
        profiles.observePublicProfile(uid)
            .map { BlockedPerson(uid, it?.displayName) }
            .onStart { emit(BlockedPerson(uid, lastName)) }

    private fun sorted(people: List<BlockedPerson>): List<BlockedPerson> = people.sortedWith(
        compareBy<BlockedPerson> { it.displayName == null }
            .thenBy { it.displayName?.lowercase() }
            .thenBy { it.uid },
    )
}
