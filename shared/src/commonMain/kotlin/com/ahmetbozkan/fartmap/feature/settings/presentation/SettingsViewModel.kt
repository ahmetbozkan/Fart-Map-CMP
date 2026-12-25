package com.ahmetbozkan.fartmap.feature.settings.presentation

import androidx.lifecycle.viewModelScope
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticRepository
import com.ahmetbozkan.fartmap.core.domain.cosmetics.Entitlements
import com.ahmetbozkan.fartmap.core.domain.notifications.NotificationChoicesRepository
import com.ahmetbozkan.fartmap.core.domain.notifications.NotificationKind
import com.ahmetbozkan.fartmap.core.domain.notifications.NotificationPermission
import com.ahmetbozkan.fartmap.core.domain.notifications.PushDeviceRegistration
import com.ahmetbozkan.fartmap.core.domain.preferences.PreferencesRepository
import com.ahmetbozkan.fartmap.core.domain.preferences.TelemetryConsent
import com.ahmetbozkan.fartmap.core.domain.purchases.CosmeticStore
import com.ahmetbozkan.fartmap.core.domain.session.DeleteAccount
import com.ahmetbozkan.fartmap.core.domain.session.LinkOutcome
import com.ahmetbozkan.fartmap.core.domain.session.SessionRepository
import com.ahmetbozkan.fartmap.core.domain.session.SessionState
import com.ahmetbozkan.fartmap.core.domain.session.SignOut
import com.ahmetbozkan.fartmap.core.domain.visibility.AgeBand
import com.ahmetbozkan.fartmap.core.observability.AnalyticsEvent
import com.ahmetbozkan.fartmap.core.observability.AnalyticsTracker
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.core.observability.AppResult
import com.ahmetbozkan.fartmap.core.observability.Logger
import com.ahmetbozkan.fartmap.core.platform.AllAccessOffer
import com.ahmetbozkan.fartmap.core.platform.AppEnvironment
import com.ahmetbozkan.fartmap.core.platform.ContactHandoff
import com.ahmetbozkan.fartmap.core.platform.EmailDraft
import com.ahmetbozkan.fartmap.core.platform.NotificationPermissionProvider
import com.ahmetbozkan.fartmap.core.platform.RewardedAdProvider
import com.ahmetbozkan.fartmap.core.platform.SupportContact
import com.ahmetbozkan.fartmap.core.presentation.StateViewModel
import com.ahmetbozkan.fartmap.core.presentation.unlock.UnlocksUnderway
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/**
 * Settings: the account, purchases, notification choices, sounds, consent, the ways to safety and help, sign-out and
 * account deletion (STORY-01-07-03, same confirm → run → session ends pattern as sign-out).
 *
 * Sign-out asks first; the guest variant carries the ADR-0018 §4 warning. A confirmed sign-out first unregisters the
 * push device (it needs the session; bounded, never blocks) and then runs [SignOut], whose
 * success ends the session; the root then replaces the shell with the auth entry, so no navigation event is sent and
 * the screen stays in `signingOut` until it is gone. A failure keeps the user signed in and shows the error.
 *
 * A notification choice the server refuses is reported by the shell, which collects every refused write.
 */
@OptIn(ExperimentalTime::class, ExperimentalCoroutinesApi::class)
@Suppress("LongParameterList") // one dependency per collaborator, plus the build's addresses and environment
class SettingsViewModel(
    private val sessions: SessionRepository,
    private val preferences: PreferencesRepository,
    private val signOut: SignOut,
    private val deleteAccount: DeleteAccount,
    private val pushDevices: PushDeviceRegistration,
    private val choices: NotificationChoicesRepository,
    private val permission: NotificationPermissionProvider,
    private val cosmetics: CosmeticRepository,
    private val store: CosmeticStore,
    private val underway: UnlocksUnderway,
    private val ads: RewardedAdProvider,
    private val offer: AllAccessOffer,
    private val support: SupportContact,
    private val contact: ContactHandoff,
    private val analytics: AnalyticsTracker,
    private val logger: Logger,
    private val clock: Clock,
    environment: AppEnvironment,
    private val zone: TimeZone = TimeZone.currentSystemDefault(),
) : StateViewModel<SettingsState, SettingsAction, SettingsEvent>(
    SettingsState(
        canRestore = store.isAvailable,
        contact = environment.rowFor(support.email),
        terms = environment.rowFor(offer.links.termsUrl),
        privacy = environment.rowFor(offer.links.privacyUrl),
        appVersion = contact.appVersion,
        showComponentGallery = environment == AppEnvironment.DEV,
    ),
) {
    private val entitlements = MutableStateFlow<Entitlements?>(null)
    private var permissionJob: Job? = null
    private var isAdFormOpen = false

    init {
        viewModelScope.launch {
            preferences.playMarkerSounds.collect { setState { copy(playMarkerSounds = it) } }
        }
        viewModelScope.launch {
            preferences.telemetryConsent.collect { setState { copy(shareTelemetry = it == TelemetryConsent.GRANTED) } }
        }
        viewModelScope.launch {
            sessions.session.collect { session ->
                setState { copy(isGuest = (session as? SessionState.Active)?.kind == SessionState.Kind.ANONYMOUS) }
            }
        }
        forUser { uid -> choices.observe(uid).onEach { setState { copy(notifications = it) } } }
        forUser { uid -> cosmetics.observeEntitlements(uid).onEach(::onEntitlements) }
        checkAdPrivacy()
        activeSession()?.let { underway.restoreOf(it.uid) }?.let(::follow)
    }

    private fun forUser(observe: (uid: String) -> Flow<*>) {
        viewModelScope.launch {
            sessions.session
                .mapNotNull { (it as? SessionState.Active)?.uid }
                .distinctUntilChanged()
                .flatMapLatest(observe)
                .collect { }
        }
    }

    override fun onAction(action: SettingsAction) {
        if (state.value.busy) return
        when (action) {
            SettingsAction.Resumed -> onResumed()
            SettingsAction.LinkGoogle -> linkGoogle()
            SettingsAction.OpenAllAccess, SettingsAction.CloseAllAccess, SettingsAction.RestoreTapped,
            SettingsAction.ConfirmRestore, SettingsAction.CancelRestore -> onPurchases(action)
            SettingsAction.TurnOnNotifications -> turnOnNotifications()
            is SettingsAction.SetNotifications -> setNotifications(action)
            is SettingsAction.SetPlayMarkerSounds -> write(action.enabled != state.value.playMarkerSounds) {
                preferences.setPlayMarkerSounds(action.enabled)
            }
            is SettingsAction.SetShareTelemetry -> write(action.enabled != state.value.shareTelemetry) {
                preferences.setTelemetryConsent(action.enabled)
            }
            SettingsAction.OpenAdPrivacy, SettingsAction.ContactUs, is SettingsAction.OpenLegalPage,
            SettingsAction.PageNotOpened -> onHelp(action)
            SettingsAction.OpenFollowing, SettingsAction.OpenBlockedPeople, SettingsAction.OpenComponentGallery,
            SettingsAction.Back -> navigate(action)
            else -> onLeaving(action)
        }
    }

    /** Navigation out of Settings; the component gallery only opens in dev builds. */
    private fun navigate(action: SettingsAction) {
        when (action) {
            SettingsAction.Back -> sendEvent(SettingsEvent.Close)
            SettingsAction.OpenFollowing -> sendEvent(SettingsEvent.OpenFollowing)
            SettingsAction.OpenBlockedPeople -> sendEvent(SettingsEvent.OpenBlockedPeople)
            else -> if (state.value.showComponentGallery) sendEvent(SettingsEvent.OpenComponentGallery)
        }
    }

    private fun onHelp(action: SettingsAction) {
        when (action) {
            SettingsAction.OpenAdPrivacy -> openAdPrivacy()
            SettingsAction.ContactUs -> contactUs()
            is SettingsAction.OpenLegalPage -> openLegalPage(action.page)
            else -> onPageNotOpened()
        }
    }

    private fun onLeaving(action: SettingsAction) {
        when (action) {
            SettingsAction.SignOutTapped -> askSignOut()
            SettingsAction.ConfirmSignOut -> confirmSignOut()
            SettingsAction.CancelSignOut -> setState { copy(signOutPrompt = null) }
            SettingsAction.DeleteAccountTapped -> if (canLeave()) setState { copy(deletePrompt = true) }
            SettingsAction.ConfirmDeleteAccount -> confirmDeleteAccount()
            SettingsAction.CancelDeleteAccount -> setState { copy(deletePrompt = false) }
            else -> Unit
        }
    }

    private fun activeSession() = sessions.session.value as? SessionState.Active

    private fun onResumed() {
        checkPermission()
        // The paid period may have ended while the app was away.
        entitlements.value?.let(::onEntitlements)
    }

    /** The switch follows the store: a failed write reports the error and the state never moves by itself. */
    private fun write(changed: Boolean, block: suspend () -> AppResult<Unit>) {
        if (!changed) return
        viewModelScope.launch { reportFailure(block()) }
    }

    private fun reportFailure(result: AppResult<Unit>) {
        if (result is AppResult.Failure) sendEvent(SettingsEvent.ShowMessage(result.error))
    }

    // The account.

    private fun linkGoogle() {
        if (state.value.isLinking || !state.value.isGuest) return
        setState { copy(isLinking = true, signOutPrompt = null) }
        viewModelScope.launch {
            val result = sessions.linkGoogle()
            setState { copy(isLinking = false) }
            when (result) {
                is AppResult.Success -> if (result.value == LinkOutcome.LINKED) {
                    analytics.track(AnalyticsEvent.AccountLinked(AnalyticsEvent.LinkProvider.GOOGLE))
                    sendEvent(SettingsEvent.ShowNote(SettingsNote.LINKED))
                }
                is AppResult.Failure -> sendEvent(
                    if (result.error == AppError.Conflict) {
                        SettingsEvent.ShowNote(SettingsNote.LINK_CONFLICT)
                    } else {
                        SettingsEvent.ShowMessage(result.error)
                    },
                )
            }
        }
    }

    // Purchases.

    private fun onEntitlements(now: Entitlements) {
        entitlements.value = now
        val until = now.allAccessUntilMillis?.takeIf { now.hasAllAccess(nowMillis()) }
        setState {
            copy(allAccessUntil = until?.let { Instant.fromEpochMilliseconds(it).toLocalDateTime(zone).date })
        }
    }

    private fun nowMillis() = clock.now().toEpochMilliseconds()

    private fun onPurchases(action: SettingsAction) {
        val canAsk = state.value.canRestore && !state.value.isRestoring && activeSession() != null
        when (action) {
            // Only ever the status page: Settings never sells.
            SettingsAction.OpenAllAccess -> if (entitlements.value?.hasAllAccess(nowMillis()) == true) {
                setState { copy(isAllAccessOpen = true) }
            }
            SettingsAction.CloseAllAccess -> setState { copy(isAllAccessOpen = false) }
            SettingsAction.RestoreTapped -> if (canAsk) setState { copy(restorePrompt = true) }
            SettingsAction.ConfirmRestore -> if (canAsk && state.value.restorePrompt) restore()
            else -> setState { copy(restorePrompt = false) }
        }
    }

    /** Only after the question: it takes the purchases away from the account that has them now. */
    private fun restore() {
        val uid = activeSession()?.uid ?: return
        setState { copy(restorePrompt = false) }
        val before = entitlements.value
        follow(
            before = before,
            restore = underway.restore(uid) {
                val category = (it as? AppResult.Failure)?.error?.category ?: "completed"
                analytics.track(AnalyticsEvent.PurchasesRestored(AnalyticsEvent.RestoreSource.SETTINGS, category))
            },
        )
    }

    /** [before] is what the account had when the restore began, null when that is unknown (a reopened screen). */
    private fun follow(restore: UnlocksUnderway.Restore, before: Entitlements? = null) {
        setState { copy(isRestoring = true) }
        viewModelScope.launch {
            val note = when (val result = restore.result.await()) {
                is AppResult.Success ->
                    if (bringsAnything(restore, before)) SettingsNote.RESTORED else SettingsNote.NOTHING_TO_RESTORE
                is AppResult.Failure -> if (result.error == AppError.NetworkUnavailable) {
                    SettingsNote.RESTORE_OFFLINE
                } else {
                    SettingsNote.RESTORE_FAILED
                }
            }
            setState { copy(isRestoring = false) }
            sendEvent(SettingsEvent.ShowNote(note))
        }
    }

    /**
     * The store only says that it is done. What it found shows in what the server grants, a few seconds later. Someone
     * who already owned things gets the full wait, unless something new arrives.
     */
    private suspend fun bringsAnything(restore: UnlocksUnderway.Restore, before: Entitlements?): Boolean = merge(
        entitlements.filter { it != null && it.ownsAnything() && it.addsTo(before) }.map { true },
        flow {
            restore.settled.join()
            emit(entitlements.value?.ownsAnything() == true)
        },
    ).first()

    private fun Entitlements.addsTo(before: Entitlements?) = before == null ||
        (itemIds - before.itemIds).isNotEmpty() ||
        (allAccessUntilMillis ?: 0) > (before.allAccessUntilMillis ?: 0)

    private fun Entitlements.ownsAnything() = itemIds.isNotEmpty() || hasAllAccess(nowMillis())

    // Notifications.

    private fun checkPermission() {
        viewModelScope.launch {
            val isSilent = permission.status() != NotificationPermission.GRANTED
            setState { copy(isPhoneSilent = isSilent) }
        }
    }

    private fun turnOnNotifications() {
        if (permissionJob?.isActive == true) return
        permissionJob = viewModelScope.launch {
            // Null when the phone's settings opened instead: coming back checks again.
            permission.requestOrOpenSettings()?.let {
                analytics.track(AnalyticsEvent.NotificationPermissionResult(it))
            }
            checkPermission()
        }
    }

    private fun setNotifications(action: SettingsAction.SetNotifications) {
        val uid = activeSession()?.uid ?: return
        val known = state.value.notifications ?: return
        val current = when (action.kind) {
            NotificationKind.REACTIONS -> known.reactions
            NotificationKind.FOLLOWS -> known.follows
        }
        if (action.enabled != current) reportFailure(choices.setEnabled(uid, action.kind, action.enabled))
    }

    // Ads, help and legal.

    private fun checkAdPrivacy() {
        val session = activeSession() ?: return
        viewModelScope.launch {
            val isNeeded = ads.needsPrivacyOptions(underAge = session.ageBand != AgeBand.ADULT)
            setState { copy(showAdPrivacy = isNeeded) }
        }
    }

    private fun openAdPrivacy() {
        if (!state.value.showAdPrivacy || isAdFormOpen) return
        isAdFormOpen = true
        viewModelScope.launch {
            val result = ads.showPrivacyOptions()
            isAdFormOpen = false
            reportFailure(result)
        }
    }

    private fun contactUs() {
        val address = support.email ?: return
        // Room to write above the two facts that help with an answer; nothing else about the user.
        val draft = EmailDraft(
            to = address,
            subject = APP_NAME,
            body = "\n\n\n$APP_NAME ${contact.appVersion}\n${contact.phoneType}",
        )
        viewModelScope.launch {
            if (!contact.compose(draft)) {
                contact.copy(address)
                sendEvent(SettingsEvent.ShowNote(SettingsNote.ADDRESS_COPIED))
            }
        }
    }

    private fun openLegalPage(page: LegalPage) {
        val url = when (page) {
            LegalPage.TERMS -> offer.links.termsUrl
            LegalPage.PRIVACY -> offer.links.privacyUrl
        }
        if (url != null) sendEvent(SettingsEvent.OpenUrl(url))
    }

    private fun onPageNotOpened() {
        logger.warn(feature = "settings", operation = "open_page", event = "page_not_opened", error = AppError.Unknown)
        sendEvent(SettingsEvent.ShowNote(SettingsNote.PAGE_FAILED))
    }

    // Leaving.

    /** Not while linking: the account is about to change under the question. */
    private fun canLeave() = activeSession() != null && !state.value.isLinking

    private fun askSignOut() {
        if (!canLeave()) return
        setState { copy(signOutPrompt = if (isGuest) SignOutPrompt.GUEST else SignOutPrompt.LINKED) }
    }

    private fun confirmSignOut() {
        if (state.value.signOutPrompt == null) return
        setState { copy(signOutPrompt = null, signingOut = true) }
        viewModelScope.launch {
            withContext(NonCancellable) { pushDevices.unregister() }
            val result = signOut()
            if (result is AppResult.Failure && activeSession() != null) {
                setState { copy(signingOut = false) }
                sendEvent(SettingsEvent.ShowMessage(result.error))
            }
        }
    }

    /** Same shape as sign-out: success ends the session (the root leaves), a failure while still Active is shown. */
    private fun confirmDeleteAccount() {
        if (!state.value.deletePrompt) return
        setState { copy(deletePrompt = false, deletingAccount = true) }
        viewModelScope.launch {
            val result = deleteAccount()
            if (result is AppResult.Failure && activeSession() != null) {
                setState { copy(deletingAccount = false) }
                sendEvent(SettingsEvent.ShowMessage(result.error))
            }
        }
    }

    private companion object {
        /** The product's name, the same in every language. */
        const val APP_NAME = "Fart Map"
    }
}

private fun AppEnvironment.rowFor(address: String?): AddressRow = when {
    address != null -> AddressRow.READY
    this == AppEnvironment.DEV -> AddressRow.MISSING
    else -> AddressRow.HIDDEN
}
