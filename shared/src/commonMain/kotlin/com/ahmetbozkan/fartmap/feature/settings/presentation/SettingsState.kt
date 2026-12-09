package com.ahmetbozkan.fartmap.feature.settings.presentation

import com.ahmetbozkan.fartmap.core.observability.AppError

/** Which sign-out confirmation is open: a guest loses access to their farts (ADR-0018 §4), a linked user doesn't. */
enum class SignOutPrompt { GUEST, LINKED }

/**
 * Settings (STORY-01-07-01), pushed from Profile. The two switches only ever show the stored values
 * (`play_marker_sounds_enabled`, `telemetry_consent` = GRANTED). [signingOut] / [deletingAccount] are true from the
 * confirmed sign-out / account deletion (STORY-01-07-03) until the root leaves the shell (or a failure); every action
 * is ignored while either is ([busy]).
 */
data class SettingsState(
    val playMarkerSounds: Boolean = true,
    val shareTelemetry: Boolean = false,
    val signOutPrompt: SignOutPrompt? = null,
    val signingOut: Boolean = false,
    val deletePrompt: Boolean = false,
    val deletingAccount: Boolean = false,
    /** Dev builds only: the Settings row that opens the design-system component gallery. */
    val showComponentGallery: Boolean = false,
) {
    val busy: Boolean get() = signingOut || deletingAccount
}

sealed interface SettingsAction {
    data class SetPlayMarkerSounds(val enabled: Boolean) : SettingsAction

    data class SetShareTelemetry(val enabled: Boolean) : SettingsAction

    data object ClearDraft : SettingsAction

    data object OpenBlockedPeople : SettingsAction

    data object OpenComponentGallery : SettingsAction

    data object SignOutTapped : SettingsAction

    data object ConfirmSignOut : SettingsAction

    data object CancelSignOut : SettingsAction

    data object DeleteAccountTapped : SettingsAction

    data object ConfirmDeleteAccount : SettingsAction

    data object CancelDeleteAccount : SettingsAction

    data object Back : SettingsAction
}

sealed interface SettingsEvent {
    data object Close : SettingsEvent

    data object DraftCleared : SettingsEvent

    data object OpenBlockedPeople : SettingsEvent

    data object OpenComponentGallery : SettingsEvent

    data class ShowMessage(val error: AppError) : SettingsEvent
}
