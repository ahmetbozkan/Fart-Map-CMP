package com.ahmetbozkan.fartmap.feature.profile.presentation

import androidx.lifecycle.viewModelScope
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticItem
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticRepository
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticType
import com.ahmetbozkan.fartmap.core.domain.cosmetics.UnlockTarget
import com.ahmetbozkan.fartmap.core.domain.cosmetics.cosmeticOptions
import com.ahmetbozkan.fartmap.core.domain.moderation.BannedTermMatcher
import com.ahmetbozkan.fartmap.core.domain.moderation.BannedTermsRepository
import com.ahmetbozkan.fartmap.core.domain.profile.DisplayNameGenerator
import com.ahmetbozkan.fartmap.core.domain.profile.DisplayNameRules
import com.ahmetbozkan.fartmap.core.domain.profile.NameProblem
import com.ahmetbozkan.fartmap.core.domain.profile.ProfileEdit
import com.ahmetbozkan.fartmap.core.domain.profile.ProfileRepository
import com.ahmetbozkan.fartmap.core.domain.profile.PublicProfile
import com.ahmetbozkan.fartmap.core.domain.profile.RenameGuard
import com.ahmetbozkan.fartmap.core.domain.session.SessionRepository
import com.ahmetbozkan.fartmap.core.domain.session.SessionState
import com.ahmetbozkan.fartmap.core.observability.AnalyticsEvent
import com.ahmetbozkan.fartmap.core.observability.AnalyticsTracker
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.core.observability.AppResult
import com.ahmetbozkan.fartmap.core.platform.NetworkStatus
import com.ahmetbozkan.fartmap.core.presentation.StateViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch
import kotlin.random.Random
import kotlin.time.Clock

/**
 * The Edit profile sheet (`16-my-profile/screens/edit-profile.md`): the name and the avatar change together on Save,
 * online only, with the server's verdict awaited (decision 5). The app checks the name rules and the banned list as
 * the user types (UX only: the rules and the name trigger are the gate, decisions 6–7). A locked avatar opens the
 * unlock sheet; once unlocked it becomes the selection (decision 3). `profile_edited` fires per changed field after a
 * successful save (decision 8).
 */
@OptIn(ExperimentalCoroutinesApi::class)
@Suppress("LongParameterList") // the sheet's sources
class EditProfileViewModel(
    sessions: SessionRepository,
    private val profiles: ProfileRepository,
    cosmetics: CosmeticRepository,
    private val bannedTerms: BannedTermsRepository,
    private val network: NetworkStatus,
    private val analytics: AnalyticsTracker,
    private val clock: Clock = Clock.System,
    private val random: Random = Random.Default,
) : StateViewModel<EditProfileState, EditProfileAction, EditProfileEvent>(EditProfileState()) {

    private var uid: String? = null
    private var profile: PublicProfile? = null
    private var guard: RenameGuard? = null
    private var matcher: BannedTermMatcher? = null

    /** The sheet is showing (between Open and Dismiss/Saved). */
    private var opened = false

    private data class Sources(
        val profile: PublicProfile?,
        val catalog: List<CosmeticItem>?,
        val owned: Set<String>?,
        val guard: RenameGuard?,
    )

    init {
        viewModelScope.launch {
            sessions.session
                .map { (it as? SessionState.Active)?.uid }
                .distinctUntilChanged()
                .flatMapLatest { uid ->
                    this@EditProfileViewModel.uid = uid
                    if (uid == null) {
                        flowOf(null)
                    } else {
                        combine(
                            profiles.observePublicProfile(uid).onStart { emit(null) },
                            cosmetics.observeCatalog().map<_, List<CosmeticItem>?> { it }
                                .onStart { emit(null) },
                            cosmetics.observeOwnedItemIds(uid).map<_, Set<String>?> { it }.onStart { emit(null) },
                            profiles.observeRenameGuard(uid).onStart { emit(null) },
                            ::Sources,
                        )
                    }
                }
                .collect(::show)
        }
    }

    private fun show(sources: Sources?) {
        profile = sources?.profile
        guard = sources?.guard
        val catalog = sources?.catalog
        val owned = sources?.owned
        val options = catalog?.let { items -> owned?.let { cosmeticOptions(items, it, CosmeticType.AVATAR) } }
        val left = renamesLeft()
        setState {
            // Out of renames (another device, or a refused save): the typed name goes back; an avatar can still save.
            val revert = left == 0 && ready && !saving && nameChanged
            copy(
                avatarsLoaded = options != null,
                avatarOptions = options.orEmpty(),
                renamesLeft = left,
                name = if (revert) originalName else name,
                nameProblem = if (revert) null else nameProblem,
            )
        }
        // Opened before the profile arrived: start from it now.
        if (opened && !state.value.ready && profile != null) fill()
    }

    private fun renamesLeft(): Int =
        DisplayNameRules.renamesLeft(guard, DisplayNameRules.dayIndex(clock.now().toEpochMilliseconds()))

    override fun onAction(action: EditProfileAction) {
        when (action) {
            EditProfileAction.Open -> open()
            is EditProfileAction.NameChanged -> typeName(action.text)
            EditProfileAction.ShuffleName -> typeName(DisplayNameGenerator.generate(random))
            is EditProfileAction.AvatarTapped -> tapAvatar(action.avatarId)
            is EditProfileAction.AvatarUnlocked -> selectUnlocked(action.avatarId)
            EditProfileAction.Save -> save()
            EditProfileAction.Close -> close()
            EditProfileAction.ConfirmDiscard -> {
                setState { copy(discardAsk = false) }
                dismiss()
            }
            EditProfileAction.KeepEditing -> setState { copy(discardAsk = false) }
        }
    }

    private fun selectUnlocked(avatarId: String) {
        if (state.value.ready) setState { copy(selectedAvatar = avatarId) }
    }

    private fun open() {
        opened = true
        fill()
        if (matcher == null) viewModelScope.launch { matcher = bannedTerms.matcher() }
    }

    private fun fill() {
        val current = profile
        setState {
            copy(
                ready = current != null,
                name = current?.displayName.orEmpty(),
                originalName = current?.displayName.orEmpty(),
                selectedAvatar = current?.avatarId,
                originalAvatar = current?.avatarId,
                nameProblem = null,
                renamesLeft = renamesLeft(),
                online = network.isOnline(),
                saving = false,
                saveFailed = false,
                discardAsk = false,
            )
        }
    }

    private fun dismiss() {
        opened = false
        sendEvent(EditProfileEvent.Dismiss)
    }

    private fun typeName(text: String) {
        val current = state.value
        if (!current.ready || current.saving || current.nameLocked) return
        setState { copy(name = text, nameProblem = problemOf(text), saveFailed = false) }
    }

    private fun problemOf(text: String): NameProblem? {
        if (text.trim() == state.value.originalName) return null
        return DisplayNameRules.validate(text)
            ?: if (matcher?.first(text.trim()) != null) NameProblem.BANNED else null
    }

    private fun tapAvatar(avatarId: String) {
        val current = state.value
        if (!current.ready || current.saving || !current.avatarsLoaded) return
        val option = current.avatarOptions.firstOrNull { it.id == avatarId } ?: return
        if (option.isLocked) {
            sendEvent(EditProfileEvent.OpenUnlock(UnlockTarget.Item(avatarId)))
        } else {
            setState { copy(selectedAvatar = avatarId, saveFailed = false) }
        }
    }

    private fun close() {
        val current = state.value
        if (current.saving) return
        if (current.dirty) setState { copy(discardAsk = true) } else dismiss()
    }

    private fun save() {
        val uid = uid ?: return
        val online = network.isOnline()
        setState { copy(online = online) }
        val typed = state.value
        if (!online || !typed.canSave) return
        // Saving from here on, so a second tap can't send a second batch with the same guard.
        setState { copy(saving = true, saveFailed = false) }
        viewModelScope.launch {
            // The banned list may not have loaded when the name was typed: check once more before saving.
            val loaded = matcher ?: bannedTerms.matcher().also { matcher = it }
            if (typed.nameChanged && loaded.first(typed.name.trim()) != null) {
                setState { copy(saving = false, nameProblem = NameProblem.BANNED) }
                return@launch
            }
            val edit = ProfileEdit(
                displayName = typed.name.trim().takeIf { typed.nameChanged },
                avatarId = typed.selectedAvatar.takeIf { typed.avatarChanged },
                guard = guard,
                todayIndex = DisplayNameRules.dayIndex(clock.now().toEpochMilliseconds()),
            )
            when (val result = profiles.saveProfile(uid, edit)) {
                is AppResult.Success -> saved(edit)
                is AppResult.Failure -> failed(result.error, typed.nameChanged)
            }
        }
    }

    private fun saved(edit: ProfileEdit) {
        if (edit.displayName != null) analytics.track(AnalyticsEvent.ProfileEdited(AnalyticsEvent.ProfileField.NAME))
        if (edit.avatarId != null) analytics.track(AnalyticsEvent.ProfileEdited(AnalyticsEvent.ProfileField.AVATAR))
        val name = edit.displayName ?: state.value.originalName
        setState { copy(saving = false, originalName = name, originalAvatar = selectedAvatar) }
        opened = false
        sendEvent(EditProfileEvent.Saved(name))
    }

    private fun failed(error: AppError, renamed: Boolean) {
        // A refused rename is the day's limit only when the guard says so (it may also be a skewed clock or the avatar);
        // the guard listener then locks the name. Anything else is the generic retry message.
        val limit = renamed && error == AppError.PermissionDenied && renamesLeft() == 0
        setState {
            copy(
                saving = false,
                saveFailed = !limit,
                name = if (limit) originalName else name,
                online = online && error != AppError.NetworkUnavailable,
            )
        }
    }
}
