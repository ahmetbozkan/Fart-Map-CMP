package com.ahmetbozkan.fartmap.feature.settings.presentation

/**
 * Settings → Delete account (`19-settings-safety/screens/delete-account.md`). [isDeleting] stays true from the
 * confirmed question until the root leaves the shell (or a failure); every action is ignored meanwhile.
 */
data class DeleteAccountState(
    /** The store goes on charging after the account is gone, so this is said before the button. */
    val hasAllAccess: Boolean = false,
    val isOffline: Boolean = false,
    val isAsking: Boolean = false,
    val isDeleting: Boolean = false,
    /** A deletion broke off. How much the server had removed by then isn't known. */
    val isUnfinished: Boolean = false,
)

sealed interface DeleteAccountAction {
    data object Resumed : DeleteAccountAction

    data object DeleteTapped : DeleteAccountAction

    data object Confirm : DeleteAccountAction

    data object Cancel : DeleteAccountAction

    data object OpenSubscriptions : DeleteAccountAction

    /** The phone has nothing that opens the store's page. */
    data object PageNotOpened : DeleteAccountAction

    data object Back : DeleteAccountAction
}

sealed interface DeleteAccountEvent {
    data object Close : DeleteAccountEvent

    data class OpenUrl(val url: String) : DeleteAccountEvent

    data object ShowPageFailed : DeleteAccountEvent
}
