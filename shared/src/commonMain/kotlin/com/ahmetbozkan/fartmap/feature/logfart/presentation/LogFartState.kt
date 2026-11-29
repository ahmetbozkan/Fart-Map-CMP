package com.ahmetbozkan.fartmap.feature.logfart.presentation

import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticOption
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticType
import com.ahmetbozkan.fartmap.core.domain.cosmetics.UnlockTarget
import com.ahmetbozkan.fartmap.core.domain.cosmetics.cosmeticOptions
import com.ahmetbozkan.fartmap.core.domain.fart.LoggedFart
import com.ahmetbozkan.fartmap.core.domain.location.DeviceLocation
import com.ahmetbozkan.fartmap.core.domain.location.MapCamera
import com.ahmetbozkan.fartmap.core.domain.visibility.VisibilityMode
import com.ahmetbozkan.fartmap.core.observability.AppError

/**
 * The Log Fart screen (CREATE-02 quick log, CREATE-03.1 steps 1–10). [location] is the user's own point (owner-only,
 * ADR-0019): it is shown only as a map thumbnail, never as text. [visibility] is null until the session's age band
 * and the last choice are loaded. [picker] is non-null while the full-screen pin picker is open.
 *
 * Detailed fields (STORY-01-04-03) all have defaults, so "Let It Rip" works without touching them: [timestampEpochMs]
 * (screen-open time), [avatarId], [soundId] (none), [flavor], [intensity], [description]. [avatars] and [sounds] are
 * the picker options; locked ones are shown but can't be selected yet (EPIC-01-06).
 *
 * Drafts (STORY-01-04-04): [isDirty] is true once the user changed something (or the form came from a draft), which
 * turns on autosave and the keep-or-discard question on back. [timePicked] says the time was chosen, so the draft keeps
 * it. [restoredDraft] shows the "picked up where you left off" note. [pendingAvatarId] / [pendingSoundId] hold a
 * restored pick that isn't usable yet (an owned item whose entitlement hasn't loaded).
 */
data class LogFartState(
    val location: LocationStep = LocationStep.Locating,
    val visibility: VisibilityMode? = null,
    val allowedVisibilities: List<VisibilityMode> = emptyList(),
    val status: LogStatus = LogStatus.DRAFT,
    val error: AppError? = null,
    val picker: PinPicker? = null,
    val timestampEpochMs: Long = 0,
    val avatars: List<CosmeticOption> = cosmeticOptions(emptyList(), emptySet(), CosmeticType.AVATAR),
    val sounds: List<CosmeticOption> = cosmeticOptions(emptyList(), emptySet(), CosmeticType.SOUND),
    val avatarId: String = DEFAULT_AVATAR,
    val soundId: String? = null,
    val flavor: Int = DEFAULT_FLAVOR,
    val intensity: Double = DEFAULT_INTENSITY,
    val description: String = "",
    val placeholderIndex: Int = 0,
    val isDirty: Boolean = false,
    val timePicked: Boolean = false,
    val restoredDraft: Boolean = false,
    val pendingAvatarId: String? = null,
    val pendingSoundId: String? = null,
    /** "Play sounds on tap" (STORY-01-05-04): a device preference shown on the sound card, not part of the draft. */
    val playSoundsOnTap: Boolean = true,
) {
    val canSubmit: Boolean
        get() = location is LocationStep.Resolved && visibility != null &&
            (status == LogStatus.DRAFT || status == LogStatus.FAILED)

    /** Every field is frozen while the hand-off runs. */
    val isEditable: Boolean
        get() = status != LogStatus.UPLOADING

    /** ADR-0026 (Proposed; built either way): an approximate device fix suggests moving the pin. */
    val showApproximateHint: Boolean
        get() = location is LocationStep.Resolved && location.source == LocationSource.DEVICE &&
            location.point.isApproximate
}

sealed interface LocationStep {
    /** Looking up the device fix (permission already granted). */
    data object Locating : LocationStep

    data class Resolved(val point: DeviceLocation, val source: LocationSource) : LocationStep

    /** No point yet: the user taps "Use my location" (when the OS may still ask) or places a pin. */
    data class Missing(val reason: MissingReason) : LocationStep
}

enum class LocationSource { DEVICE, PIN }

enum class MissingReason {
    /** Never asked or refused, and the OS may still ask: "Use my location" asks in context. */
    NEEDS_PERMISSION,

    /** Only the system settings can grant it. */
    BLOCKED,

    /** Location services are off for the whole device. */
    SERVICES_OFF,

    /** No fix in time and none cached. */
    UNAVAILABLE,
}

/** The pin picker: the pin stays in the middle and [center] follows the map. */
data class PinPicker(val center: MapCamera)

/** CREATE-03.3 submission states; DRAFT is "editing" (autosaved once dirty, STORY-01-04-04). */
enum class LogStatus { DRAFT, UPLOADING, SUCCESS, FAILED, OFFLINE }

sealed interface LogFartAction {
    /** "Use my location": asks for permission in context if needed, then looks up the fix. */
    data object UseMyLocation : LogFartAction

    data object OpenSettings : LogFartAction

    /** The pin picker's actions. */
    sealed interface PickerAction : LogFartAction

    /** "Adjust location". */
    data object OpenPicker : PickerAction

    data class PickerMoved(val camera: MapCamera) : PickerAction

    /** "Use this spot". */
    data object ConfirmPin : PickerAction

    data object CancelPicker : PickerAction

    data class VisibilitySelected(val visibility: VisibilityMode) : LogFartAction

    /** A detailed-field change (STORY-01-04-03); all of them are ignored while uploading. */
    sealed interface FieldEdit : LogFartAction

    /** The date and time pickers' result, as epoch ms ([combineDateAndTime]). */
    data class DateTimePicked(val epochMs: Long) : FieldEdit

    data class AvatarSelected(val id: String) : FieldEdit

    /** Null is "No sound". */
    data class SoundSelected(val id: String?) : FieldEdit

    data class FlavorSelected(val level: Int) : FieldEdit

    data class IntensityChanged(val value: Float) : FieldEdit

    data class DescriptionChanged(val text: String) : FieldEdit

    /** The "Play sounds on tap" switch; works while uploading and never marks the form dirty. */
    data class PlaySoundsOnTapChanged(val enabled: Boolean) : LogFartAction

    /**
     * The unlock sheet reported [target] usable (server mirror only, STORY-01-06-02): select it, or hold it as pending
     * until this screen's options catch up. Ignored while not editable.
     */
    data class UnlockedFromSheet(val target: UnlockTarget) : LogFartAction

    /** The locked voice row (CREATE-03.2 rule 2). */
    data object VoiceRowTapped : LogFartAction

    /** "Let It Rip", also "Try again" after a failure. */
    data object Submit : LogFartAction

    /** The close button, system back or the iOS swipe. */
    data object Close : LogFartAction

    /** An answer in the keep-or-discard dialog (STORY-01-04-04); ignored unless the form is editable or failed. */
    sealed interface LeaveChoice : LogFartAction

    /** "Keep draft". */
    data object KeepDraftAndLeave : LeaveChoice

    /** "Discard". */
    data object DiscardDraftAndLeave : LeaveChoice
}

sealed interface LogFartEvent {
    /** Handed to the write path; the shell closes the screen and shows the new marker. */
    data class Finished(val logged: LoggedFart) : LogFartEvent

    data object Closed : LogFartEvent

    /** Opens the informational "Premium — coming later" sheet; no purchase or ad option. */
    data object ShowVoiceInfo : LogFartEvent

    /** Back on a dirty form: ask "keep the draft or discard it?". */
    data object ConfirmLeave : LogFartEvent

    /** Preview a picked sound (STORY-01-05-04); the route hands it to `SoundPlayer`. */
    data class PlaySound(val soundId: String) : LogFartEvent

    /** A locked avatar or sound chip was tapped: open the unlock sheet (STORY-01-06-02). */
    data class OpenUnlock(val target: UnlockTarget) : LogFartEvent
}
