package com.ahmetbozkan.fartmap.core.presentation.share

import androidx.lifecycle.viewModelScope
import com.ahmetbozkan.fartmap.core.design.components.avatarGlyph
import com.ahmetbozkan.fartmap.core.domain.profile.ProfileRepository
import com.ahmetbozkan.fartmap.core.domain.profile.UserStatsRepository
import com.ahmetbozkan.fartmap.core.domain.profile.UserStatsUpdate
import com.ahmetbozkan.fartmap.core.domain.session.SessionRepository
import com.ahmetbozkan.fartmap.core.domain.session.SessionState
import com.ahmetbozkan.fartmap.core.domain.share.ShareCardContent
import com.ahmetbozkan.fartmap.core.domain.share.ShareSubject
import com.ahmetbozkan.fartmap.core.domain.share.ShareSurface
import com.ahmetbozkan.fartmap.core.observability.AnalyticsEvent
import com.ahmetbozkan.fartmap.core.observability.AnalyticsTracker
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.core.observability.AppResult
import com.ahmetbozkan.fartmap.core.observability.Logger
import com.ahmetbozkan.fartmap.core.platform.LocationProvider
import com.ahmetbozkan.fartmap.core.platform.ShareSheet
import com.ahmetbozkan.fartmap.core.presentation.StateViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import kotlinx.datetime.todayIn
import kotlin.time.Clock

/** Where the card image is: being drawn into the PNG, ready to share, or failed to draw. */
enum class CardRender { DRAWING, READY, FAILED }

/**
 * The share preview (`share-fart` screens/share-preview.md). [content] is null until your name is known.
 * [renderAttempt] keys the capture: a retry or new content asks the sheet to draw and capture again.
 */
data class SharePreviewState(
    val content: ShareCardContent? = null,
    val render: CardRender = CardRender.DRAWING,
    val renderAttempt: Int = 0,
    val saving: Boolean = false,
) {
    val canAct: Boolean get() = content != null && render == CardRender.READY
}

sealed interface SharePreviewAction {
    /** The sheet captured [png] for [attempt]; a stale attempt is ignored. */
    class Captured(val attempt: Int, val png: ByteArray) : SharePreviewAction
    data class CaptureFailed(val attempt: Int) : SharePreviewAction
    data object Retry : SharePreviewAction

    /** [text] is the localized share text (lead line + store links), built by the sheet from string resources. */
    data class Share(val text: String) : SharePreviewAction
    data object Save : SharePreviewAction
    data object OpenSettings : SharePreviewAction
}

sealed interface SharePreviewEvent {
    /** The OS reported a target: close the preview and say so (decision 5). */
    data object Shared : SharePreviewEvent
    data object ShareFailed : SharePreviewEvent
    data object Saved : SharePreviewEvent
    data object SaveDenied : SharePreviewEvent
    data object SaveFailed : SharePreviewEvent
}

/**
 * Builds the card from [subject] plus your display name and streak, holds the captured PNG and hands it to
 * [shareSheet]. Fires `share_card_previewed` once, `share_created` when the OS reports a target for a share it started,
 * and `share_image_saved`. Nothing here writes to the server (epic decision 11).
 */
@OptIn(ExperimentalCoroutinesApi::class)
@Suppress("LongParameterList") // one collaborator per concern: subject, name, streak, sheet, settings, analytics, time
class SharePreviewViewModel(
    private val subject: ShareSubject,
    private val surface: ShareSurface,
    sessions: SessionRepository,
    profiles: ProfileRepository,
    userStats: UserStatsRepository,
    private val shareSheet: ShareSheet,
    private val location: LocationProvider,
    private val analytics: AnalyticsTracker,
    private val logger: Logger,
    private val clock: Clock = Clock.System,
    private val zone: TimeZone = TimeZone.currentSystemDefault(),
) : StateViewModel<SharePreviewState, SharePreviewAction, SharePreviewEvent>(SharePreviewState()) {

    private var png: ByteArray? = null

    /**
     * True from opening the OS sheet until it reports a target. A backed-out sheet reports nothing (Android can't
     * tell), so this stays true and never blocks another tap; it only keeps a stray completion from counting.
     */
    private var shareInFlight = false

    /** The OS sheet is being opened: a second tap in that moment would open a second sheet. */
    private var opening = false

    init {
        analytics.track(AnalyticsEvent.ShareCardPreviewed(surface))
        viewModelScope.launch {
            sessions.session
                .map { (it as? SessionState.Active)?.uid }
                .distinctUntilChanged()
                .filterNotNull()
                .flatMapLatest { uid ->
                    val name = profiles.observePublicProfile(uid).map { it?.displayName }
                    val streak = userStats.observeOwnStats(uid)
                        .map { update -> (update as? UserStatsUpdate.Loaded)?.stats?.displayStreak(clock.todayIn(zone)) ?: 0 }
                        .onStart { emit(0) }
                    combine(name, streak) { displayName, days -> displayName?.let { card(it, days) } }
                }
                .filterNotNull()
                .distinctUntilChanged()
                .collect { content ->
                    png = null
                    setState { copy(content = content, render = CardRender.DRAWING, renderAttempt = renderAttempt + 1) }
                }
        }
        viewModelScope.launch {
            shareSheet.completions.collect { target ->
                if (!shareInFlight) return@collect
                shareInFlight = false
                analytics.track(AnalyticsEvent.ShareCreated(surface, target))
                sendEvent(SharePreviewEvent.Shared)
            }
        }
    }

    override fun onAction(action: SharePreviewAction) {
        when (action) {
            is SharePreviewAction.Captured -> if (action.attempt == state.value.renderAttempt) {
                png = action.png
                setState { copy(render = CardRender.READY) }
            }
            is SharePreviewAction.CaptureFailed -> if (action.attempt == state.value.renderAttempt) {
                logger.warn(feature = FEATURE, operation = "capture", event = "share_card_capture_failed")
                png = null
                setState { copy(render = CardRender.FAILED) }
            }
            SharePreviewAction.Retry -> if (state.value.render == CardRender.FAILED) {
                setState { copy(render = CardRender.DRAWING, renderAttempt = renderAttempt + 1) }
            }
            is SharePreviewAction.Share -> share(action.text)
            SharePreviewAction.Save -> save()
            SharePreviewAction.OpenSettings -> location.openAppSettings()
        }
    }

    private fun share(text: String) {
        val image = png ?: return
        if (!state.value.canAct || opening) return
        opening = true
        shareInFlight = true
        viewModelScope.launch {
            val result = shareSheet.share(image, text)
            opening = false
            if (result is AppResult.Failure) {
                shareInFlight = false
                sendEvent(SharePreviewEvent.ShareFailed)
            }
        }
    }

    private fun save() {
        val image = png ?: return
        if (!state.value.canAct || state.value.saving) return
        setState { copy(saving = true) }
        viewModelScope.launch {
            val result = shareSheet.saveToGallery(image)
            setState { copy(saving = false) }
            when (result) {
                is AppResult.Success -> {
                    analytics.track(AnalyticsEvent.ShareImageSaved(surface))
                    sendEvent(SharePreviewEvent.Saved)
                }
                is AppResult.Failure -> sendEvent(
                    if (result.error == AppError.PermissionDenied) {
                        SharePreviewEvent.SaveDenied
                    } else {
                        SharePreviewEvent.SaveFailed
                    },
                )
            }
        }
    }

    private fun card(displayName: String, streakDays: Int) = ShareCardContent.of(
        avatar = avatarGlyph(subject.avatarId),
        flavorStep = subject.flavorStep,
        intensity = subject.intensity,
        description = subject.description,
        displayName = displayName,
        streakDays = streakDays,
        loggedAtEpochMs = subject.loggedAtEpochMs,
        timeZone = zone,
    )

    private companion object {
        const val FEATURE = "share"
    }
}
