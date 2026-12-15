package com.ahmetbozkan.fartmap.feature.profile.presentation

import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticOption
import com.ahmetbozkan.fartmap.core.domain.cosmetics.UnlockTarget
import com.ahmetbozkan.fartmap.core.domain.profile.DisplayNameRules
import com.ahmetbozkan.fartmap.core.domain.profile.NameProblem

/**
 * The Edit profile sheet (`16-my-profile/screens/edit-profile.md`). [name] is what's typed; [originalName] and
 * [originalAvatar] are the values when the sheet opened, so nothing changes until Save (decision 4). [nameProblem] is
 * the inline error (null = fine). [renamesLeft] comes from the rename guard (decision 6). [online] is polled when the
 * sheet opens and on Save (decision 5).
 */
data class EditProfileState(
    val ready: Boolean = false,
    val name: String = "",
    val originalName: String = "",
    val selectedAvatar: String? = null,
    val originalAvatar: String? = null,
    val avatarsLoaded: Boolean = false,
    val avatarOptions: List<CosmeticOption> = emptyList(),
    val nameProblem: NameProblem? = null,
    val renamesLeft: Int = DisplayNameRules.MAX_RENAMES_PER_DAY,
    val online: Boolean = true,
    val saving: Boolean = false,
    val saveFailed: Boolean = false,
    val discardAsk: Boolean = false,
) {
    val nameLength: Int get() = DisplayNameRules.length(name.trim())
    val nameChanged: Boolean get() = name.trim() != originalName
    val avatarChanged: Boolean get() = selectedAvatar != originalAvatar
    val dirty: Boolean get() = nameChanged || avatarChanged

    /** No renames left today: the name field is locked, an avatar-only change can still be saved. */
    val nameLocked: Boolean get() = renamesLeft == 0

    /** Not gated on [online]: Save re-checks the connection, so reconnecting never leaves it stuck. */
    val canSave: Boolean
        get() = ready && !saving && dirty && (!nameChanged || (nameProblem == null && !nameLocked))
}

sealed interface EditProfileAction {
    /** The sheet opens: start from the current name and avatar. */
    data object Open : EditProfileAction
    data class NameChanged(val text: String) : EditProfileAction
    data object ShuffleName : EditProfileAction
    data class AvatarTapped(val avatarId: String) : EditProfileAction

    /** The unlock sheet reported [avatarId] unlocked: it becomes the selection (decision 3). */
    data class AvatarUnlocked(val avatarId: String) : EditProfileAction
    data object Save : EditProfileAction

    /** ✕, swipe down or back: asks "Discard?" when there are changes. */
    data object Close : EditProfileAction
    data object ConfirmDiscard : EditProfileAction
    data object KeepEditing : EditProfileAction
}

sealed interface EditProfileEvent {
    data class OpenUnlock(val target: UnlockTarget.Item) : EditProfileEvent

    /** Saved: close the sheet and say so; [name] is the saved name for the snackbar. */
    data class Saved(val name: String) : EditProfileEvent

    /** Closed without saving. */
    data object Dismiss : EditProfileEvent
}
