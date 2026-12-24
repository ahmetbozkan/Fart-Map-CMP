package com.ahmetbozkan.fartmap.feature.logfart.presentation

import androidx.lifecycle.viewModelScope
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticItem
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticOption
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticPick
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticRepository
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticType
import com.ahmetbozkan.fartmap.core.domain.cosmetics.UnlockTarget
import com.ahmetbozkan.fartmap.core.domain.cosmetics.cosmeticOptions
import com.ahmetbozkan.fartmap.core.domain.fart.FartRepository
import com.ahmetbozkan.fartmap.core.domain.fart.LoggedFart
import com.ahmetbozkan.fartmap.core.domain.fart.NewFart
import com.ahmetbozkan.fartmap.core.domain.location.DeviceLocation
import com.ahmetbozkan.fartmap.core.domain.location.LocationFuzzer
import com.ahmetbozkan.fartmap.core.domain.location.LocationLookup
import com.ahmetbozkan.fartmap.core.domain.location.LocationPermission
import com.ahmetbozkan.fartmap.core.domain.location.MapLeash
import com.ahmetbozkan.fartmap.core.domain.moderation.BannedTermMatcher
import com.ahmetbozkan.fartmap.core.domain.moderation.BannedTermsRepository
import com.ahmetbozkan.fartmap.core.domain.preferences.PreferencesRepository
import com.ahmetbozkan.fartmap.core.domain.rewards.RewardedUnlockRepository
import com.ahmetbozkan.fartmap.core.domain.rewards.RewardedUnlocks
import com.ahmetbozkan.fartmap.core.domain.rewards.UnlockToken
import com.ahmetbozkan.fartmap.core.domain.rewards.tokensByItem
import com.ahmetbozkan.fartmap.core.domain.session.SessionRepository
import com.ahmetbozkan.fartmap.core.domain.session.SessionState
import com.ahmetbozkan.fartmap.core.domain.visibility.VisibilityMode
import com.ahmetbozkan.fartmap.core.domain.visibility.allowedVisibilities
import com.ahmetbozkan.fartmap.core.domain.visibility.defaultVisibility
import com.ahmetbozkan.fartmap.core.observability.AnalyticsEvent
import com.ahmetbozkan.fartmap.core.observability.AnalyticsEvent.RewardedUnlockConsumed
import com.ahmetbozkan.fartmap.core.observability.AnalyticsTracker
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.core.observability.AppResult
import com.ahmetbozkan.fartmap.core.observability.Logger
import com.ahmetbozkan.fartmap.core.platform.LocationProvider
import com.ahmetbozkan.fartmap.core.platform.NetworkStatus
import com.ahmetbozkan.fartmap.core.platform.hasBundledSound
import com.ahmetbozkan.fartmap.core.presentation.StateViewModel
import com.ahmetbozkan.fartmap.feature.logfart.domain.LogDraftRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.datetime.TimeZone
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.time.ExperimentalTime

/**
 * The log sheet (`screens/log-sheet.md`, one ViewModel per open). Opening never prompts for location: with permission
 * it looks up the fix, without it "Use my location" asks in context (Android: fine, ADR-0032). No fix, no log; the
 * pin moves at most 500 m from the fix in adjust mode. The precise point stays here and in the owner-only write; the
 * map gets only the public projection.
 *
 * Drafts: a dirty form autosaves through [drafts], comes back on the next open of the same account, is cleared on
 * hand-off and kept on failure; closing keeps it silently (journey decision 13).
 *
 * Guards that keep "Let It Rip" off, both UX only (the server enforces): the 60 s cooldown from this device's last
 * log ([PreferencesRepository.lastLogAtEpochMs], ADR-0033) and banned terms in the story ([bannedTerms], decision 10).
 */
@OptIn(ExperimentalTime::class)
@Suppress("LongParameterList", "TooManyFunctions") // one dependency per collaborator; one handler per action
class LogFartViewModel(
    entry: AnalyticsEvent.LogEntry,
    private val sessions: SessionRepository,
    private val preferences: PreferencesRepository,
    private val location: LocationProvider,
    private val network: NetworkStatus,
    private val farts: FartRepository,
    private val cosmetics: CosmeticRepository,
    private val unlocks: RewardedUnlockRepository,
    private val drafts: LogDraftRepository,
    private val bannedTerms: BannedTermsRepository,
    private val analytics: AnalyticsTracker,
    private val logger: Logger,
    private val clock: Clock,
    private val zone: TimeZone = TimeZone.currentSystemDefault(),
    /** "Log with it" from the Store: selected over whatever a restored draft had. */
    private val pick: CosmeticPick? = null,
) : StateViewModel<LogFartState, LogFartAction, LogFartEvent>(initialState(clock.now().toEpochMilliseconds(), zone)) {

    private val openedAtMs = state.value.openedAtEpochMs
    private var isLocating = false

    /** Item id to the rewarded-ad token that pays for it, for items usable only through one. */
    private var tokens: Map<String, UnlockToken> = emptyMap()

    /** Close is running: a second swipe or back must not close twice. */
    private var isLeaving = false
    private val autosave = DraftAutosave(viewModelScope, drafts)
    private var matcher: BannedTermMatcher? = null
    private var storyBlockedTracked = false

    /**
     * An avatar the unlock sheet reported before this sheet's options showed it usable. Only this pending pick closes
     * the avatar picker when it lands; a restored draft's pending avatar doesn't (picker-sheet decision 6).
     */
    private var sheetUnlockedAvatarId: String? = null

    /** The visibility a fresh form starts with (age band + last used), for "Discard". */
    private var freshVisibility: VisibilityMode? = null

    init {
        analytics.track(AnalyticsEvent.LogStarted(entry))
        setState { copy(isOffline = !network.isOnline()) }
        viewModelScope.launch { loadSessionData() }
        viewModelScope.launch { runCooldown() }
        viewModelScope.launch {
            matcher = bannedTerms.matcher()
            refreshStoryFlags()
        }
        locate { locateAtOpen() }
    }

    override fun onAction(action: LogFartAction) {
        refreshOffline()
        when (action) {
            LogFartAction.UseMyLocation -> onUseMyLocation()
            LogFartAction.OpenSettings -> location.openAppSettings()
            LogFartAction.TurnOnPrecise -> onTurnOnPrecise()
            is LogFartAction.AdjustAction -> onAdjustAction(action)
            is LogFartAction.VisibilitySelected -> onVisibilitySelected(action.visibility)
            is LogFartAction.FieldEdit -> onFieldEdit(action)
            is LogFartAction.UnlockedFromSheet -> onUnlockedFromSheet(action.target)
            is LogFartAction.OpenPicker -> onOpenPicker(action.type)
            LogFartAction.ClosePicker -> setState { copy(picker = null) }
            is LogFartAction.PreviewSound -> onPreviewSound(action.soundId)
            LogFartAction.DiscardDraft -> onDiscardDraft()
            LogFartAction.Submit -> onSubmit()
            LogFartAction.Close -> onClose()
        }
    }

    /** Best effort (journey decision 8's offline line): checked on open and on every action, never polled. */
    private fun refreshOffline() {
        val offline = !network.isOnline()
        if (offline != state.value.isOffline) setState { copy(isOffline = offline) }
    }

    /**
     * Applies a field edit while editable. A pick of a usable sound previews it, re-taps included. A locked avatar or
     * sound opens the unlock sheet and leaves the selection as it is. A usable avatar pick closes the avatar picker; a
     * sound pick keeps its picker open (picker-sheet decision 3).
     */
    private fun onFieldEdit(edit: LogFartAction.FieldEdit) {
        if (!state.value.isEditable) return
        val locked = lockedTarget(edit)
        if (locked != null) {
            sendEvent(LogFartEvent.OpenUnlock(locked))
            return
        }
        setState {
            val next = reduce(edit, zone)
            val avatarPicked = edit is LogFartAction.AvatarSelected && avatars.isUsable(edit.id)
            if (avatarPicked && picker == CosmeticType.AVATAR) next.copy(picker = null) else next
        }
        if (edit is LogFartAction.DescriptionChanged) refreshStoryFlags()
        val soundId = (edit as? LogFartAction.SoundSelected)?.id
        if (soundId != null && state.value.sounds.isUsable(soundId)) sendEvent(LogFartEvent.PlaySound(soundId))
    }

    /** Re-checks the story; `story_blocked` once per open, the first time a term blocks it (never the term). */
    private fun refreshStoryFlags() {
        val flags = matcher?.findAll(state.value.description).orEmpty()
        if (flags != state.value.storyFlags) setState { copy(storyFlags = flags) }
        if (flags.isNotEmpty() && !storyBlockedTracked) {
            storyBlockedTracked = true
            analytics.track(AnalyticsEvent.StoryBlocked)
        }
    }

    /** Counts down from the last local hand-off; `log_throttled` when the sheet opens inside the window. */
    private suspend fun runCooldown() {
        val last = preferences.lastLogAtEpochMs() ?: return
        val remainingMs = last + COOLDOWN.inWholeMilliseconds - openedAtMs
        if (remainingMs <= 0) return
        analytics.track(AnalyticsEvent.LogThrottled)
        var seconds = ((remainingMs + MS_PER_SECOND - 1) / MS_PER_SECOND).toInt()
            .coerceAtMost(COOLDOWN.inWholeSeconds.toInt())
        while (seconds > 0) {
            setState { copy(cooldownSeconds = seconds) }
            delay(1.seconds)
            seconds--
        }
        setState { copy(cooldownSeconds = 0) }
    }

    /** "All ›": opens that row's picker sheet, `cosmetic_picker_opened` on every open. Not while uploading. */
    private fun onOpenPicker(type: CosmeticType) {
        if (!state.value.isEditable) return
        setState { copy(picker = type) }
        analytics.track(AnalyticsEvent.CosmeticPickerOpened(type))
    }

    /** ▶ on a picker sound, locked ones included: plays it once, selects nothing, grants nothing. */
    private fun onPreviewSound(soundId: String) {
        if (state.value.sounds.any { it.id == soundId } && hasBundledSound(soundId)) {
            sendEvent(LogFartEvent.PlaySound(soundId))
        }
    }

    private fun lockedTarget(edit: LogFartAction.FieldEdit): UnlockTarget? {
        val current = state.value
        val id = when (edit) {
            is LogFartAction.AvatarSelected -> edit.id.takeIf { current.avatars.isLocked(it) }
            is LogFartAction.SoundSelected -> edit.id?.takeIf { current.sounds.isLocked(it) }
            else -> null
        }
        return id?.let { UnlockTarget.Item(it) }
    }

    /**
     * The sheet saw the item usable in the server mirror. Selected at once when this sheet's options agree, else held
     * as pending and picked by [applyPending] on the next options update. Either way it's a user pick (dirty).
     */
    private fun onUnlockedFromSheet(target: UnlockTarget) {
        val current = state.value
        if (!current.isEditable || target !is UnlockTarget.Item) return
        val id = target.id
        if (!current.avatars.isUsable(id) && current.avatars.any { it.id == id }) sheetUnlockedAvatarId = id
        setState {
            when {
                avatars.isUsable(id) ->
                    copy(avatarId = id, pendingAvatarId = null, isDirty = true).closingAvatarPicker()
                sounds.isUsable(id) -> copy(soundId = id, pendingSoundId = null, isDirty = true)
                avatars.any { it.id == id } -> copy(pendingAvatarId = id, isDirty = true)
                sounds.any { it.id == id } -> copy(pendingSoundId = id, isDirty = true)
                else -> this
            }
        }
    }

    /** Waits as pending until the options show it usable (the unlock may still be on its way to this sheet). */
    private fun applyPick(pick: CosmeticPick) = setState {
        when (pick.type) {
            CosmeticType.AVATAR -> copy(pendingAvatarId = pick.id, isDirty = true)
            CosmeticType.SOUND -> copy(pendingSoundId = pick.id, isDirty = true)
        }
    }

    private suspend fun loadSessionData() {
        val active = sessions.session.filterIsInstance<SessionState.Active>().first()
        val lastUsed = preferences.lastVisibilityMode()
        val fallback = defaultVisibility(lastUsed, active.ageBand)
        freshVisibility = fallback
        setState { copy(allowedVisibilities = allowedVisibilities(active.ageBand), visibility = fallback) }
        restoreDraft(active.uid, fallback)
        pick?.let(::applyPick)
        // Its own job: the options collect below never completes.
        autosave.start(state.map { it.toDraftOrNull(active.uid) })
        combine(
            cosmetics.observeCatalog().map { it to true }.onStart { emit(emptyList<CosmeticItem>() to false) },
            cosmetics.observeOwnedItemIds(active.uid).map { it to true }.onStart { emit(emptySet<String>() to false) },
            unlocks.observeUnlocks(active.uid).map { it to true }.onStart { emit(RewardedUnlocks() to false) },
        ) { (catalog, catalogLoaded), (owned, ownedLoaded), (rewarded, rewardedLoaded) ->
            // Until the owned set is known, an owned item must not look like one that needs a token.
            val tokens = if (ownedLoaded) tokensByItem(rewarded, catalog, owned) else emptyMap()
            OptionsUpdate(
                avatars = cosmeticOptions(catalog, owned + tokens.keys, CosmeticType.AVATAR),
                sounds = cosmeticOptions(catalog, owned + tokens.keys, CosmeticType.SOUND),
                tokens = tokens,
                loaded = catalogLoaded && ownedLoaded && rewardedLoaded,
            )
        }.collect { options ->
            // Handing off spends the fart's tokens, which locks their items again: this form keeps what it sent.
            if (state.value.status in HANDING_OFF) return@collect
            tokens = options.tokens
            setState {
                val next = withOptions(options.avatars, options.sounds).applyPending(options.loaded)
                val unlocked = sheetUnlockedAvatarId
                val unlockLanded = unlocked != null && pendingAvatarId == unlocked && next.avatarId == unlocked
                if (unlockLanded) next.closingAvatarPicker() else next
            }
        }
    }

    /**
     * A draft of this account fills the form unless the user already started typing. Another account's draft, or one
     * holding nothing but defaults, is removed instead.
     */
    private suspend fun restoreDraft(uid: String, fallback: VisibilityMode) {
        val draft = drafts.load() ?: return
        if (draft.ownerUid != uid || !draft.hasContent(fallback)) {
            autosave.clear()
            return
        }
        setState { if (isDirty) this else restore(draft, fallback) }
        refreshStoryFlags()
    }

    /** "Discard" on the restored note: the stored draft goes, the form starts over, the location stays. */
    private fun onDiscardDraft() {
        val current = state.value
        if (!current.isEditable) return
        val uid = activeUid()
        viewModelScope.launch {
            // Clear stops autosave; it starts again on the same snapshots (a fresh form saves nothing until edited).
            autosave.clear()
            if (uid != null) autosave.start(state.map { it.toDraftOrNull(uid) })
        }
        val fresh = initialState(openedAtMs, zone)
        setState {
            fresh.copy(
                location = location,
                deviceFix = deviceFix,
                adjust = adjust,
                visibility = freshVisibility ?: visibility,
                allowedVisibilities = allowedVisibilities,
                avatars = avatars,
                sounds = sounds,
                cooldownSeconds = cooldownSeconds,
                isOffline = isOffline,
            ).withOptions(avatars, sounds)
        }
        refreshStoryFlags()
    }

    private suspend fun locateAtOpen() {
        when (location.permission()) {
            LocationPermission.GRANTED -> lookUp()
            LocationPermission.BLOCKED -> missing(MissingReason.BLOCKED)
            LocationPermission.NOT_DETERMINED, LocationPermission.DENIED -> missing(MissingReason.NEEDS_PERMISSION)
        }
    }

    /** One location flow at a time (open, "Use my location", "Turn on precise"). */
    private fun locate(block: suspend () -> Unit) {
        if (isLocating) return
        isLocating = true
        viewModelScope.launch {
            try {
                block()
            } finally {
                isLocating = false
            }
        }
    }

    private fun onUseMyLocation() = locate {
        when (location.permission()) {
            LocationPermission.GRANTED -> lookUp()
            LocationPermission.BLOCKED -> missing(MissingReason.BLOCKED)
            LocationPermission.NOT_DETERMINED, LocationPermission.DENIED -> askThenLookUp()
        }
    }

    private suspend fun askThenLookUp() {
        val result = location.requestPermission(precise = true)
        trackPermissionResult(result)
        when (result) {
            LocationPermission.GRANTED -> lookUp()
            LocationPermission.BLOCKED -> missing(MissingReason.BLOCKED)
            LocationPermission.DENIED, LocationPermission.NOT_DETERMINED -> missing(MissingReason.NEEDS_PERMISSION)
        }
    }

    /** The OS upgrade prompt or the settings; a precise grant looks the fix up again. */
    private fun onTurnOnPrecise() = locate {
        if (location.upgradeToPrecise()) lookUp()
    }

    /** A fresh fix within [FIX_TIMEOUT], else the cached fix, else Missing. A moved pin is never overwritten. */
    private suspend fun lookUp() {
        val current = state.value.location
        if (current !is LocationStep.Resolved) setState { copy(location = LocationStep.Locating) }
        val lookup = withTimeoutOrNull(FIX_TIMEOUT) { location.currentLocation(precise = true) }
        val found = (lookup as? LocationLookup.Found)?.location ?: location.lastKnownLocation()
        when {
            found != null -> resolveFromDevice(found)
            lookup == LocationLookup.ServicesOff -> missing(MissingReason.SERVICES_OFF)
            lookup == LocationLookup.NotAllowed -> missing(MissingReason.NEEDS_PERMISSION)
            else -> missing(MissingReason.UNAVAILABLE)
        }
    }

    private fun resolveFromDevice(found: DeviceLocation) {
        val current = state.value.location
        if (current is LocationStep.Resolved && current.source == LocationSource.PIN) return
        setState { copy(location = LocationStep.Resolved(found, LocationSource.DEVICE), deviceFix = found) }
    }

    private fun missing(reason: MissingReason) {
        if (state.value.location is LocationStep.Resolved) return
        setState { copy(location = LocationStep.Missing(reason)) }
    }

    private fun trackPermissionResult(result: LocationPermission) {
        val wire = when (result) {
            LocationPermission.GRANTED -> AnalyticsEvent.LocationPermissionResult.Result.GRANTED
            LocationPermission.DENIED -> AnalyticsEvent.LocationPermissionResult.Result.DENIED
            LocationPermission.BLOCKED -> AnalyticsEvent.LocationPermissionResult.Result.BLOCKED
            LocationPermission.NOT_DETERMINED -> null
        }
        if (wire != null) analytics.track(AnalyticsEvent.LocationPermissionResult(wire))
    }

    private fun onAdjustAction(action: LogFartAction.AdjustAction) {
        val current = state.value
        when (action) {
            LogFartAction.StartAdjust -> startAdjust(current)
            is LogFartAction.AdjustMoved -> current.adjust?.let { adjust ->
                setState { copy(adjust = adjust.copy(center = adjust.leash.clamp(action.lat, action.lng))) }
            }
            LogFartAction.ConfirmAdjust -> onConfirmAdjust()
            LogFartAction.CancelAdjust -> setState { copy(adjust = null) }
        }
    }

    /** "Adjust": only with a fix, around the fix (never around a moved pin), starting at the current point. */
    private fun startAdjust(current: LogFartState) {
        val point = (current.location as? LocationStep.Resolved)?.point
        val fix = current.deviceFix
        if (point == null || fix == null || !current.isEditable) return
        setState { copy(adjust = PinAdjust(MapLeash(fix.lat, fix.lng), point)) }
    }

    /** "Use this spot": the clamped centre becomes the point ("Moved by you"); a later fix never overwrites it. */
    private fun onConfirmAdjust() {
        val adjust = state.value.adjust ?: return
        val point = adjust.leash.clamp(adjust.center.lat, adjust.center.lng)
        setState { copy(location = LocationStep.Resolved(point, LocationSource.PIN), adjust = null, isDirty = true) }
    }

    private fun onVisibilitySelected(visibility: VisibilityMode) {
        val current = state.value
        if (visibility !in current.allowedVisibilities || current.status == LogStatus.UPLOADING) return
        if (visibility != current.visibility) setState { copy(visibility = visibility, isDirty = true) }
    }

    /**
     * Back leaves adjust mode first. Otherwise the sheet closes; a dirty form is saved now (not after the autosave
     * delay) before `Closed`, which ends this ViewModel. A failed write is logged by the repository.
     */
    private fun onClose() {
        val current = state.value
        when {
            // Mid hand-off or after it (until Finished): the hand-off closes the sheet itself.
            current.status in HANDING_OFF || isLeaving -> Unit
            current.adjust != null -> setState { copy(adjust = null) }
            else -> {
                isLeaving = true
                val draft = activeUid()?.let { current.toDraftOrNull(it) }
                viewModelScope.launch {
                    if (draft != null && current.isLeavable) autosave.saveNow(draft)
                    leave()
                }
            }
        }
    }

    /** Leaves without a hand-off; `log_abandoned` unless the fart already went out. */
    private fun leave() {
        val current = state.value
        if (current.status != LogStatus.SUCCESS && current.status != LogStatus.OFFLINE) {
            analytics.track(AnalyticsEvent.LogAbandoned(current.abandonStep()))
        }
        sendEvent(LogFartEvent.Closed)
    }

    private fun activeUid(): String? = (sessions.session.value as? SessionState.Active)?.uid

    private fun onSubmit() {
        val current = state.value
        if (!current.canSubmit || lockExpiredPicks(current)) return
        val point = (current.location as LocationStep.Resolved).point
        val visibility = checkNotNull(current.visibility)
        val fart = newFart(current, point, visibility)
        setState { copy(status = LogStatus.UPLOADING, error = null) }
        val offline = !network.isOnline()
        analytics.track(
            AnalyticsEvent.LogSubmitted(
                visibility = visibility,
                hasDescription = fart.descriptionText != null,
                hasSound = fart.soundId != null,
                avatarIsFree = current.avatarIsFree,
                offline = offline,
            ),
        )
        val uid = activeUid()
        val result = if (uid == null) {
            AppResult.Failure(AppError.AuthExpired)
        } else {
            farts.createFart(uid, fart)
        }
        when (result) {
            is AppResult.Success -> {
                trackSpentTokens(fart)
                onHandedOff(result.value, point, visibility, offline, fart.soundId)
            }
            is AppResult.Failure -> onFailed(result.error)
        }
    }

    /** Every field exactly as chosen; the caption is trimmed and blank becomes null. */
    private fun newFart(state: LogFartState, point: DeviceLocation, visibility: VisibilityMode) = NewFart(
        lat = point.lat,
        lng = point.lng,
        timestampEpochMs = state.timestampEpochMs,
        avatarId = state.avatarId,
        flavorLevel = state.flavor,
        intensityValue = state.intensity,
        descriptionText = descriptionOrNull(state.description),
        soundId = state.soundId,
        visibility = visibility,
        timeZoneId = zone.id,
        avatarUnlockTokenId = tokens[state.avatarId]?.id,
        soundUnlockTokenId = state.soundId?.let { tokens[it]?.id },
    )

    /**
     * The tokens expire on a timer that stands still while the phone sleeps. A pick whose token ran out meanwhile would
     * get the whole fart refused, so it is locked again instead, and the user sees the form before sending. True when
     * that happened.
     */
    private fun lockExpiredPicks(current: LogFartState): Boolean {
        val now = clock.now().toEpochMilliseconds()
        val expired = listOfNotNull(current.avatarId, current.soundId)
            .filterTo(mutableSetOf()) { id -> tokens[id]?.let { it.expiresAtMillis <= now } == true }
        if (expired.isEmpty()) return false
        tokens = tokens - expired
        fun List<CosmeticOption>.locked() = map { if (it.id in expired) it.copy(isLocked = true) else it }
        setState { withOptions(avatars.locked(), sounds.locked()) }
        return true
    }

    private fun trackSpentTokens(fart: NewFart) {
        if (fart.avatarUnlockTokenId != null) analytics.track(RewardedUnlockConsumed(CosmeticType.AVATAR))
        if (fart.soundUnlockTokenId != null) analytics.track(RewardedUnlockConsumed(CosmeticType.SOUND))
    }

    private fun onHandedOff(
        fartId: String,
        point: DeviceLocation,
        visibility: VisibilityMode,
        offline: Boolean,
        soundId: String?,
    ) {
        val public = LocationFuzzer.project(fartId, point.lat, point.lng)
        val sent = activeUid()?.let { state.value.toSentDraft(it) }
        setState { copy(status = if (offline) LogStatus.OFFLINE else LogStatus.SUCCESS) }
        val logged = LoggedFart(
            fartId = fartId,
            publicLat = public.publicLat,
            publicLng = public.publicLng,
            visibility = visibility,
            queuedOffline = offline,
            avatarId = state.value.avatarId,
            flavorStep = state.value.flavor,
            intensity = state.value.intensity,
            description = descriptionOrNull(state.value.description),
            loggedAtEpochMs = state.value.timestampEpochMs,
        )
        sendEvent(LogFartEvent.Ripped(soundId))
        viewModelScope.launch {
            // Local DataStore writes, awaited before Finished: the shell closes the sheet on Finished, which ends this
            // ViewModel. A failed write is logged by the repository; the log still went out. The sent copy comes
            // first, so a rejection never finds neither the draft nor the copy.
            if (sent != null) drafts.keepSent(fartId, sent)
            autosave.clear()
            preferences.setLastVisibilityMode(visibility)
            preferences.setLastLogAtEpochMs(clock.now().toEpochMilliseconds())
            sendEvent(LogFartEvent.Finished(logged))
        }
    }

    /** Every field stays, and the draft is saved at once so a process death doesn't lose them. */
    private fun onFailed(error: AppError) {
        logger.warn(feature = FEATURE, operation = "submit", event = "log_submit_failed", error = error)
        setState { copy(status = LogStatus.FAILED, error = error) }
        val draft = activeUid()?.let { state.value.toDraftOrNull(it) }
        if (draft != null) autosave.saveSoon(draft)
    }

    companion object {
        /**
         * The time defaults to when the sheet opened ("Just now"); the placeholder prompt is picked from it too (one per
         * open, deterministic in tests).
         */
        private fun initialState(openedAtMs: Long, zone: TimeZone) = LogFartState(
            openedAtEpochMs = openedAtMs,
            timestampEpochMs = openedAtMs,
            dayPart = dayPartChip(openedAtMs, zone),
            placeholderIndex = ((openedAtMs / MS_PER_SECOND) % PLACEHOLDER_COUNT).toInt(),
        )
        private const val MS_PER_SECOND = 1_000L
        val FIX_TIMEOUT = 12.seconds

        /** ADR-0033: one log per ~60 s, enforced by rules; this is the client's countdown. */
        val COOLDOWN = 60.seconds
        private val HANDING_OFF = setOf(LogStatus.UPLOADING, LogStatus.SUCCESS, LogStatus.OFFLINE)
        private const val FEATURE = "log_fart"
    }
}

/** New row options; [loaded] once the catalog, the owned set and the tokens have all delivered real values. */
private data class OptionsUpdate(
    val avatars: List<CosmeticOption>,
    val sounds: List<CosmeticOption>,
    val tokens: Map<String, UnlockToken>,
    val loaded: Boolean,
)

/** The unlocked avatar is now selected: an open avatar picker closes (picker-sheet decision 6). */
private fun LogFartState.closingAvatarPicker(): LogFartState =
    if (picker == CosmeticType.AVATAR) copy(picker = null) else this
