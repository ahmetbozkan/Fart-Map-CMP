package com.ahmetbozkan.fartmap.feature.logfart.presentation

import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticOption
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticType
import com.ahmetbozkan.fartmap.core.domain.cosmetics.UnlockTarget
import com.ahmetbozkan.fartmap.core.domain.cosmetics.cosmeticOptions
import com.ahmetbozkan.fartmap.core.domain.fart.LoggedFart
import com.ahmetbozkan.fartmap.core.domain.location.DeviceLocation
import com.ahmetbozkan.fartmap.core.domain.location.MapLeash
import com.ahmetbozkan.fartmap.core.domain.moderation.BannedTermMatch
import com.ahmetbozkan.fartmap.core.domain.visibility.VisibilityMode
import com.ahmetbozkan.fartmap.core.observability.AppError

/**
 * The log sheet (`docs/breakdown/epics/10-log-fart/screens/log-sheet.md`). [location] is the user's own point
 * (owner-only, ADR-0019): shown only as a map thumbnail, never as text. No fix, no log (ADR-0032): there is no manual
 * pin, only [adjust] within 500 m of [deviceFix]. [visibility] is null until the age band and the last choice load.
 *
 * Every detail field has a default, so "Let It Rip" works untouched (quick log): [timestampEpochMs] (the open time,
 * [whenChip]), [avatarId], [soundId] (none), [flavor], [intensity], [description]. [avatars] and [sounds] are the row
 * options; locked ones show a lock and open the unlock sheet.
 *
 * Drafts: [isDirty] once the user changed something (or the form came from a draft); closing keeps it silently and
 * [restoredDraft] shows "Picked up where you left off" on the next open. [pendingAvatarId] / [pendingSoundId] hold a
 * restored pick that isn't usable yet.
 *
 * [picker] is the open "All" picker sheet (`screens/picker-sheet.md`), null when none is open.
 *
 * Guards: [cooldownSeconds] counts down the 60 s throttle from this device's last log (ADR-0033, the server stays
 * authoritative); [storyFlags] are banned terms found in the story (decision 10); both keep "Let It Rip" off.
 */
data class LogFartState(
    val location: LocationStep = LocationStep.Locating,
    val deviceFix: DeviceLocation? = null,
    val adjust: PinAdjust? = null,
    val visibility: VisibilityMode? = null,
    val allowedVisibilities: List<VisibilityMode> = emptyList(),
    val status: LogStatus = LogStatus.DRAFT,
    val error: AppError? = null,
    val openedAtEpochMs: Long = 0,
    val timestampEpochMs: Long = 0,
    val whenChip: WhenChip = WhenChip.JUST_NOW,
    /** The third "When" chip for this open: [WhenChip.MORNING] or [WhenChip.LAST_NIGHT]. */
    val dayPart: WhenChip = WhenChip.MORNING,
    val avatars: List<CosmeticOption> = cosmeticOptions(emptyList(), emptySet(), CosmeticType.AVATAR),
    val sounds: List<CosmeticOption> = cosmeticOptions(emptyList(), emptySet(), CosmeticType.SOUND),
    val avatarId: String = DEFAULT_AVATAR,
    val soundId: String? = null,
    val flavor: Int = DEFAULT_FLAVOR,
    val intensity: Double = DEFAULT_INTENSITY,
    val description: String = "",
    val storyFlags: List<BannedTermMatch> = emptyList(),
    val placeholderIndex: Int = 0,
    val isDirty: Boolean = false,
    val timePicked: Boolean = false,
    val restoredDraft: Boolean = false,
    val pendingAvatarId: String? = null,
    val pendingSoundId: String? = null,
    val cooldownSeconds: Int = 0,
    val isOffline: Boolean = false,
    val picker: CosmeticType? = null,
) {
    val canSubmit: Boolean
        get() = location is LocationStep.Resolved && visibility != null && adjust == null &&
            cooldownSeconds == 0 && storyFlags.isEmpty() &&
            (status == LogStatus.DRAFT || status == LogStatus.FAILED)

    /** Every field is frozen while the hand-off runs. */
    val isEditable: Boolean
        get() = status != LogStatus.UPLOADING

    /** "Roughly here": an approximate device fix (Android Approximate, iOS Precise off), logging still allowed. */
    val isApproximate: Boolean
        get() = location is LocationStep.Resolved && location.source == LocationSource.DEVICE &&
            location.point.isApproximate

    /** The map's leash while adjusting; null otherwise. */
    val leash: MapLeash? get() = adjust?.leash
}

sealed interface LocationStep {
    /** Looking up the device fix (permission already granted). */
    data object Locating : LocationStep

    data class Resolved(val point: DeviceLocation, val source: LocationSource) : LocationStep

    /** No point yet, for [reason]. There is no manual fallback (ADR-0032). */
    data class Missing(val reason: MissingReason) : LocationStep
}

/** DEVICE: the fix itself; PIN: moved by the user within the leash ("Moved by you"). */
enum class LocationSource { DEVICE, PIN }

enum class MissingReason {
    /** Never asked or refused, and the OS may still ask: "Use my location" asks in context. */
    NEEDS_PERMISSION,

    /** Only the system settings can grant it. */
    BLOCKED,

    /** Location services are off for the whole device. */
    SERVICES_OFF,

    /** No fix in time and none cached: "Try again". */
    UNAVAILABLE,
}

/** Adjust mode: the map's camera centre is the pin; [leash] is the 500 m circle around the device fix. */
data class PinAdjust(val leash: MapLeash, val center: DeviceLocation)

/** What the map behind the sheet shows in adjust mode: the 500 m [leash] and where the camera starts ([start]). */
data class LogMapAdjust(val leash: MapLeash, val start: DeviceLocation)

/** The "When" chips (log-sheet decision 5). [MORNING] and [LAST_NIGHT] never show together. */
enum class WhenChip { JUST_NOW, HOUR_AGO, MORNING, LAST_NIGHT, PICKED }

/** Submission states; DRAFT is "editing" (autosaved once dirty). */
enum class LogStatus { DRAFT, UPLOADING, SUCCESS, FAILED, OFFLINE }

sealed interface LogFartAction {
    /** "Use my location" and "Try again": asks in context if needed (Android: fine), then looks up the fix. */
    data object UseMyLocation : LogFartAction

    data object OpenSettings : LogFartAction

    /** "Turn on precise" on an approximate fix. */
    data object TurnOnPrecise : LogFartAction

    /** Adjust mode on the Map tab's map. */
    sealed interface AdjustAction : LogFartAction

    /** "Adjust" on the location card (only with a fix). */
    data object StartAdjust : AdjustAction

    /** The map came to rest at [lat]/[lng]; clamped to the leash. */
    data class AdjustMoved(val lat: Double, val lng: Double) : AdjustAction

    /** "Use this spot". */
    data object ConfirmAdjust : AdjustAction

    /** "Cancel", or back while adjusting. */
    data object CancelAdjust : AdjustAction

    data class VisibilitySelected(val visibility: VisibilityMode) : LogFartAction

    /** A detail-field change; all of them are ignored while uploading. */
    sealed interface FieldEdit : LogFartAction

    /** A "When" chip other than "Pick…". */
    data class WhenSelected(val chip: WhenChip) : FieldEdit

    /** "Pick…"'s time picker result: the most recent past occurrence of [hour]:[minute] (within 24 h). */
    data class TimePicked(val hour: Int, val minute: Int) : FieldEdit

    data class AvatarSelected(val id: String) : FieldEdit

    /** Null is "No sound". */
    data class SoundSelected(val id: String?) : FieldEdit

    data class FlavorSelected(val level: Int) : FieldEdit

    data class IntensityChanged(val value: Float) : FieldEdit

    data class DescriptionChanged(val text: String) : FieldEdit

    /** "All ›" on the avatar or sound row: opens that row's picker sheet. */
    data class OpenPicker(val type: CosmeticType) : LogFartAction

    /** "Done", swipe down or back on the picker sheet. */
    data object ClosePicker : LogFartAction

    /** ▶ on a locked sound in the picker: plays it once without selecting it (picker-sheet decision 5). */
    data class PreviewSound(val soundId: String) : LogFartAction

    /** The unlock sheet reported [target] usable (server mirror only): select it, or hold it as pending. */
    data class UnlockedFromSheet(val target: UnlockTarget) : LogFartAction

    /** "Discard" on the restored-draft note: back to a fresh form, the location kept. */
    data object DiscardDraft : LogFartAction

    /** "Let It Rip", also "Try again" after a failure. */
    data object Submit : LogFartAction

    /** Swipe down or system back: leaves adjust mode first, else closes and keeps the draft silently. */
    data object Close : LogFartAction
}

sealed interface LogFartEvent {
    /** The rip moment (log-sheet decision 11): heavy haptic and [soundId] once (nothing for "No sound"). */
    data class Ripped(val soundId: String?) : LogFartEvent

    /** Handed to the write path; the shell closes the sheet and the map shows the new marker. */
    data class Finished(val logged: LoggedFart) : LogFartEvent

    data object Closed : LogFartEvent

    /** Preview a picked sound; the host hands it to `SoundPlayer`. */
    data class PlaySound(val soundId: String) : LogFartEvent

    /** A locked avatar or sound was tapped: open the unlock sheet. */
    data class OpenUnlock(val target: UnlockTarget) : LogFartEvent
}
