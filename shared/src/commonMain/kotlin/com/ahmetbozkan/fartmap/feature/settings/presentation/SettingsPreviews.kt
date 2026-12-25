package com.ahmetbozkan.fartmap.feature.settings.presentation

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import com.ahmetbozkan.fartmap.core.design.FartMapTheme
import com.ahmetbozkan.fartmap.core.domain.notifications.NotificationChoices
import kotlinx.datetime.LocalDate

private val guest = SettingsState(
    isGuest = true,
    canRestore = true,
    notifications = NotificationChoices(),
    contact = AddressRow.READY,
    terms = AddressRow.READY,
    privacy = AddressRow.READY,
    appVersion = "1.0.0",
)

private val subscriber = guest.copy(
    isGuest = false,
    allAccessUntil = LocalDate(2027, 3, 14),
    showAdPrivacy = true,
    shareTelemetry = true,
)

@Composable
private fun Page(state: SettingsState) = FartMapTheme { SettingsScreen(state, onAction = {}) }

@Preview(heightDp = 1300)
@Composable
private fun GuestPreview() = Page(guest)

@Preview(heightDp = 1300)
@Composable
private fun SubscriberPreview() = Page(subscriber)

@Preview
@Composable
private fun PhoneSilentPreview() =
    Page(guest.copy(isPhoneSilent = true, notifications = NotificationChoices(follows = false)))

@Preview
@Composable
private fun ChoicesUnknownPreview() = Page(guest.copy(notifications = null, isLinking = true, isRestoring = true))

@Preview(heightDp = 1300)
@Composable
private fun DevWithoutAddressesPreview() = Page(
    guest.copy(
        contact = AddressRow.MISSING,
        terms = AddressRow.MISSING,
        privacy = AddressRow.MISSING,
        showComponentGallery = true,
    ),
)

@Preview
@Composable
private fun RestoreQuestionPreview() = Page(guest.copy(restorePrompt = true))

@Preview
@Composable
private fun GuestSignOutPreview() = Page(guest.copy(signOutPrompt = SignOutPrompt.GUEST))

@Preview
@Composable
private fun LinkedSignOutPreview() = Page(subscriber.copy(signOutPrompt = SignOutPrompt.LINKED))

@Preview(heightDp = 1300)
@Composable
private fun SigningOutPreview() = Page(guest.copy(signingOut = true))

@Preview
@Composable
private fun DeletePromptPreview() = Page(guest.copy(deletePrompt = true))

@Preview(heightDp = 1300)
@Composable
private fun DeletingPreview() = Page(guest.copy(deletingAccount = true))
