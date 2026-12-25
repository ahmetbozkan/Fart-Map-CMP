package com.ahmetbozkan.fartmap.feature.settings.presentation

import com.ahmetbozkan.fartmap.core.domain.notifications.NotificationChoices
import com.ahmetbozkan.fartmap.core.domain.notifications.NotificationKind
import com.ahmetbozkan.fartmap.core.observability.AppError
import kotlinx.datetime.LocalDate

/** Which sign-out confirmation is open: a guest loses access to their farts (ADR-0018 §4), a linked user doesn't. */
enum class SignOutPrompt { GUEST, LINKED }

/** A row that needs a public address (settings decision 12): prod hides it without one, dev marks it as missing. */
enum class AddressRow { HIDDEN, MISSING, READY }

/** The pages behind Help and legal. */
enum class LegalPage { TERMS, PRIVACY }

/**
 * Settings (`19-settings-safety/screens/settings.md`). Every switch only ever shows its stored value. [signingOut] /
 * [deletingAccount] are true from the confirmed sign-out / account deletion (STORY-01-07-03) until the root leaves the
 * shell (or a failure); every action is ignored while either is ([busy]).
 */
data class SettingsState(
    val isGuest: Boolean = false,
    val isLinking: Boolean = false,
    /** False in builds that can't sell anything, so there is nothing to restore either. */
    val canRestore: Boolean = false,
    val restorePrompt: Boolean = false,
    val isRestoring: Boolean = false,
    /** The end of the paid period; null without all-access, so nothing is offered here. */
    val allAccessUntil: LocalDate? = null,
    val isAllAccessOpen: Boolean = false,
    /** This phone doesn't let our notifications through, whatever the account chose. */
    val isPhoneSilent: Boolean = false,
    /** The account's choice; null until it is known. */
    val notifications: NotificationChoices? = null,
    val playMarkerSounds: Boolean = true,
    val shareTelemetry: Boolean = false,
    val showAdPrivacy: Boolean = false,
    val contact: AddressRow = AddressRow.HIDDEN,
    val terms: AddressRow = AddressRow.HIDDEN,
    val privacy: AddressRow = AddressRow.HIDDEN,
    val appVersion: String = "",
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
    /** The screen is in front again: the phone's own settings may have changed meanwhile. */
    data object Resumed : SettingsAction

    /** From the account row or the guest's sign-out question. */
    data object LinkGoogle : SettingsAction

    data object OpenAllAccess : SettingsAction

    data object CloseAllAccess : SettingsAction

    data object RestoreTapped : SettingsAction

    data object ConfirmRestore : SettingsAction

    data object CancelRestore : SettingsAction

    data object TurnOnNotifications : SettingsAction

    data class SetNotifications(val kind: NotificationKind, val enabled: Boolean) : SettingsAction

    data class SetPlayMarkerSounds(val enabled: Boolean) : SettingsAction

    data class SetShareTelemetry(val enabled: Boolean) : SettingsAction

    data object OpenAdPrivacy : SettingsAction

    data object OpenFollowing : SettingsAction

    data object OpenBlockedPeople : SettingsAction

    data object ContactUs : SettingsAction

    data class OpenLegalPage(val page: LegalPage) : SettingsAction

    /** The phone has nothing that opens web pages. */
    data object PageNotOpened : SettingsAction

    data object OpenComponentGallery : SettingsAction

    data object SignOutTapped : SettingsAction

    data object ConfirmSignOut : SettingsAction

    data object CancelSignOut : SettingsAction

    data object DeleteAccountTapped : SettingsAction

    data object ConfirmDeleteAccount : SettingsAction

    data object CancelDeleteAccount : SettingsAction

    data object Back : SettingsAction
}

/** What a snackbar says, beyond a plain [AppError]. */
enum class SettingsNote {
    LINKED,
    LINK_CONFLICT,
    RESTORED,
    NOTHING_TO_RESTORE,
    RESTORE_OFFLINE,
    RESTORE_FAILED,
    ADDRESS_COPIED,
    PAGE_FAILED,
}

sealed interface SettingsEvent {
    data object Close : SettingsEvent

    data object OpenFollowing : SettingsEvent

    data object OpenBlockedPeople : SettingsEvent

    data object OpenComponentGallery : SettingsEvent

    data class OpenUrl(val url: String) : SettingsEvent

    data class ShowNote(val note: SettingsNote) : SettingsEvent

    data class ShowMessage(val error: AppError) : SettingsEvent
}
