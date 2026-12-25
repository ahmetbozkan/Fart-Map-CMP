package com.ahmetbozkan.fartmap.core.presentation.fart

import com.ahmetbozkan.fartmap.core.domain.fart.HiddenReason
import com.ahmetbozkan.fartmap.core.domain.fart.MapFart
import com.ahmetbozkan.fartmap.core.domain.location.DeviceLocation
import com.ahmetbozkan.fartmap.core.domain.visibility.VisibilityMode
import com.ahmetbozkan.fartmap.core.platform.hasBundledSound
import kotlin.math.roundToInt

/**
 * What the detail sheet renders (`FartDetailSheet.md`). Deliberately has no coordinates, so no string built from it
 * can leak a position (ADR-0019). [ageUnderHour] is true for someone else's fart under an hour old: the sheet then
 * says "less than an hour ago" instead of a finer time (hour granularity for others, `FartDetailSheet.md`).
 */
data class FartDetailContent(
    val flavorLevel: Int,
    val intensityPercent: Int,
    /** The author's words, or null when none were written (the sheet shows the no-words line). */
    val description: String?,
    val age: FartAge,
    val ageUnderHour: Boolean,
    val isOwn: Boolean,
    val visibility: VisibilityMode,
    /** The fart has a sound the app can play: the sheet shows "Play sound" (STORY-01-05-04). */
    val hasSound: Boolean = false,
    /** A landmark joke by the reserved official author: gold look, no flavor, no person behind it. */
    val isOfficial: Boolean = false,
    val avatarId: String? = null,
    /** Rough distance from the user's own fix; null while that is unknown (never asked for just for this). */
    val distance: DistanceBucket? = null,
    /** The fart's sound cosmetic id when it can play (the sound card's name and Store tag); null otherwise. */
    val soundId: String? = null,
    /** The author's own fart was hidden after reports: the sheet shows the hidden banner (fart-detail decision 9). */
    val isHidden: Boolean = false,
    /** Hidden by the banned-term check, not by reports: the banner says so (log-sheet decision 13). */
    val hiddenByFilter: Boolean = false,
) {
    /** "Ask us to look". Not for the word filter: its banner already promises that someone looks. */
    val canAppeal: Boolean get() = isHidden && !hiddenByFilter

    /** The intensity card's word (fart-detail screen decision 4). */
    val intensityWord: IntensityWord get() = IntensityWord.of(intensityPercent)
}

/** The five intensity words, quietest first; each starts at [minPercent] (fart-detail screen decision 4). */
@Suppress("MagicNumber") // the thresholds are the decision (every 20 %)
enum class IntensityWord(val minPercent: Int) {
    WHISPER(0),
    TOOT(20),
    RUMBLE(40),
    RATTLER(60),
    WINDOW_SHAKER(80),
    ;

    companion object {
        fun of(percent: Int): IntensityWord = entries.last { percent >= it.minPercent || it == WHISPER }
    }
}

/** Builds the sheet's content from the loaded fart. [uid] decides ownership; [me] gives the rough distance. */
fun MapFart.toDetailContent(uid: String?, nowEpochMs: Long, me: DeviceLocation? = null): FartDetailContent {
    val own = uid != null && authorUid == uid
    val age = fartAge(nowEpochMs, timestampEpochMs)
    return FartDetailContent(
        flavorLevel = flavorLevel,
        intensityPercent = (intensity * PERCENT).roundToInt().coerceIn(0, PERCENT.toInt()),
        description = description?.takeIf { it.isNotBlank() },
        age = age,
        ageUnderHour = !own && (age.unit == AgeUnit.JUST_NOW || age.unit == AgeUnit.MINUTES),
        isOwn = own,
        visibility = visibility,
        hasSound = hasBundledSound(soundId),
        soundId = soundId?.takeIf { hasBundledSound(it) },
        isHidden = own && isHidden,
        hiddenByFilter = own && isHidden && hiddenReason == HiddenReason.BANNED_TERM,
        isOfficial = isOfficial,
        avatarId = avatarId,
        distance = distanceFrom(me),
    )
}

private const val PERCENT = 100.0
