package com.ahmetbozkan.fartmap.feature.settings.presentation

import com.ahmetbozkan.fartmap.core.observability.AppError

/** Which sign-out confirmation is open: a guest loses access to their farts (ADR-0018 §4), a linked user doesn't. */
enum class SignOutPrompt { GUEST, LINKED }

/**
 * Settings (STORY-01-07-01), pushed from Profile. The two switches only ever show the stored values
 * (`play_marker_sounds_enabled`, `telemetry_consent` = GRANTED). [signingOut] is true from the confirmed sign-out until
 * the root leaves the shell (or a failure); every action is ignored meanwhile.
 */
data class SettingsState(
    val playMarkerSounds: Boolean = true,
    val shareTelemetry: Boolean = false,
    val signOutPrompt: SignOutPrompt? = null,
    val signingOut: Boolean = false,
)

sealed interface SettingsAction {
    data class SetPlayMarkerSounds(val enabled: Boolean) : SettingsAction

    data class SetShareTelemetry(val enabled: Boolean) : SettingsAction

    data object ClearDraft : SettingsAction

    data object OpenBlockedPeople : SettingsAction

    data object SignOutTapped : SettingsAction

    data object ConfirmSignOut : SettingsAction

    data object CancelSignOut : SettingsAction

    data object Back : SettingsAction
}

sealed interface SettingsEvent {
    data object Close : SettingsEvent

    data object DraftCleared : SettingsEvent

    data object OpenBlockedPeople : SettingsEvent

    data class ShowMessage(val error: AppError) : SettingsEvent
}
