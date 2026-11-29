package com.ahmetbozkan.fartmap.feature.profile.presentation

import androidx.lifecycle.viewModelScope
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticItem
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticRepository
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticType
import com.ahmetbozkan.fartmap.core.domain.cosmetics.StarterCosmetics
import com.ahmetbozkan.fartmap.core.domain.cosmetics.UnlockTarget
import com.ahmetbozkan.fartmap.core.domain.cosmetics.cosmeticOptions
import com.ahmetbozkan.fartmap.core.domain.profile.ProfileRepository
import com.ahmetbozkan.fartmap.core.domain.profile.PublicProfile
import com.ahmetbozkan.fartmap.core.domain.profile.UserStatsRepository
import com.ahmetbozkan.fartmap.core.domain.profile.UserStatsUpdate
import com.ahmetbozkan.fartmap.core.domain.session.LinkOutcome
import com.ahmetbozkan.fartmap.core.domain.session.SessionRepository
import com.ahmetbozkan.fartmap.core.domain.session.SessionState
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.core.observability.AppResult
import com.ahmetbozkan.fartmap.core.presentation.StateViewModel
import com.ahmetbozkan.fartmap.core.presentation.nullUntilFirst
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch

/**
 * The Profile tab (STORY-01-07-05). The header joins the public profile, the server-kept fart count
 * (`user_stats`, Proposed ADR-0027) and the catalog name of the avatar. Edit avatar offers the shared picker options
 * ([cosmeticOptions]: free and owned usable, paid locked); a usable pick is written at once (fire-and-forget, offline
 * too), a locked one opens the unlock sheet, and an unlock reported by the sheet (server mirror only) is worn.
 *
 * Linking is offered only to guests. After a link the session itself turns LINKED (same uid), which hides the card.
 * Cancelling the sheet is silent; failures become typed events and the user can retry.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ProfileViewModel(
    private val sessions: SessionRepository,
    private val profiles: ProfileRepository,
    private val stats: UserStatsRepository,
    private val cosmetics: CosmeticRepository,
) : StateViewModel<ProfileState, ProfileAction, ProfileEvent>(ProfileState()) {

    // The Active uid the header shows. Set in `flatMapLatest` and read by actions; both run on the main dispatcher.
    private var uid: String? = null

    init {
        viewModelScope.launch {
            sessions.session.collect { session ->
                val guest = session is SessionState.Active && session.kind == SessionState.Kind.ANONYMOUS
                setState { copy(canLink = guest) }
            }
        }
        viewModelScope.launch {
            sessions.session
                .map { (it as? SessionState.Active)?.uid }
                .distinctUntilChanged()
                .flatMapLatest { uid ->
                    this@ProfileViewModel.uid = uid
                    if (uid == null) flowOf(null) else snapshots(uid)
                }
                .collect(::show)
        }
    }

    /** One wrapper so "no profile doc" (null inside) differs from "not heard yet" (null wrapper). */
    private data class ProfileRead(val profile: PublicProfile?)

    /** The stats side of the header: a count, or a failure (the listener has ended). */
    private data class FartCount(val value: Int?, val failed: Boolean = false)

    /** Null fields: not arrived yet. */
    private data class Snapshot(
        val profile: ProfileRead?,
        val fartCount: FartCount,
        val catalog: List<CosmeticItem>?,
        val owned: Set<String>?,
    )

    private fun snapshots(uid: String): Flow<Snapshot> = combine(
        profiles.observePublicProfile(uid).map(::ProfileRead).nullUntilFirst(),
        fartCounts(uid),
        cosmetics.observeCatalog().nullUntilFirst(),
        cosmetics.observeOwnedItemIds(uid).nullUntilFirst(),
        ::Snapshot,
    )

    private fun fartCounts(uid: String): Flow<FartCount> = stats.observeOwnStats(uid)
        .map { update ->
            when (update) {
                is UserStatsUpdate.Loaded -> FartCount(update.stats.fartsLogged.coerceAtLeast(0))
                UserStatsUpdate.Failed -> FartCount(value = null, failed = true)
            }
        }
        .onStart { emit(FartCount(null)) }

    private fun show(snapshot: Snapshot?) {
        if (snapshot == null) {
            setState {
                copy(
                    header = ProfileHeaderState(),
                    avatarPickerOpen = false,
                    avatarOptionsLoaded = false,
                    avatarOptions = emptyList(),
                )
            }
            return
        }
        val catalog = snapshot.catalog
        val owned = snapshot.owned
        val profile = snapshot.profile?.profile
        val avatarId = profile?.avatarId
        val header = ProfileHeaderState(
            loaded = snapshot.profile != null,
            displayName = profile?.displayName,
            avatarId = avatarId,
            avatarName = avatarId?.let { avatarName(it, catalog.orEmpty()) },
            fartCount = snapshot.fartCount.value,
            fartCountFailed = snapshot.fartCount.failed,
        )
        val options = if (catalog != null && owned != null) {
            cosmeticOptions(catalog, owned, CosmeticType.AVATAR)
        } else {
            null
        }
        setState {
            copy(
                header = header,
                avatarOptionsLoaded = options != null,
                avatarOptions = options.orEmpty(),
                // The picker can't stay open over a profile that vanished (it can't be updated).
                avatarPickerOpen = avatarPickerOpen && header.displayName != null,
            )
        }
    }

    private fun avatarName(id: String, catalog: List<CosmeticItem>): String? =
        (catalog.firstOrNull { it.id == id } ?: StarterCosmetics.items.firstOrNull { it.id == id })?.name

    override fun onAction(action: ProfileAction) {
        when (action) {
            ProfileAction.LinkGoogle -> linkGoogle()
            ProfileAction.OpenWardrobe -> sendEvent(ProfileEvent.OpenWardrobe)
            ProfileAction.OpenSettings -> sendEvent(ProfileEvent.OpenSettings)
            ProfileAction.EditAvatar -> if (state.value.canEditAvatar) setState { copy(avatarPickerOpen = true) }
            ProfileAction.DismissAvatarPicker -> setState { copy(avatarPickerOpen = false) }
            is ProfileAction.AvatarTapped -> onAvatarTapped(action.avatarId)
            is ProfileAction.AvatarUnlocked -> wear(action.avatarId)
        }
    }

    private fun onAvatarTapped(avatarId: String) {
        val current = state.value
        if (!current.avatarPickerOpen || !current.avatarOptionsLoaded) return
        val option = current.avatarOptions.firstOrNull { it.id == avatarId } ?: return
        when {
            option.isLocked -> sendEvent(ProfileEvent.OpenUnlock(UnlockTarget.Item(avatarId)))
            avatarId == current.header.avatarId -> setState { copy(avatarPickerOpen = false) }
            else -> wear(avatarId)
        }
    }

    private fun wear(avatarId: String) {
        val uid = uid
        if (uid == null || !state.value.canEditAvatar) return
        when (val result = profiles.updateAvatar(uid, avatarId)) {
            is AppResult.Success -> setState { copy(avatarPickerOpen = false) }
            is AppResult.Failure -> sendEvent(ProfileEvent.ShowMessage(result.error))
        }
    }

    private fun linkGoogle() {
        if (state.value.linking || !state.value.canLink) return
        setState { copy(linking = true) }
        viewModelScope.launch {
            val result = sessions.linkGoogle()
            setState { copy(linking = false) }
            when (result) {
                is AppResult.Success -> if (result.value == LinkOutcome.LINKED) sendEvent(ProfileEvent.Linked)
                is AppResult.Failure -> sendEvent(failureEvent(result.error))
            }
        }
    }

    private fun failureEvent(error: AppError): ProfileEvent =
        if (error == AppError.Conflict) ProfileEvent.LinkConflict else ProfileEvent.ShowMessage(error)
}
