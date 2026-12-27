package com.ahmetbozkan.fartmap.core.domain.share

import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.math.roundToInt
import kotlin.time.Instant

/**
 * What a share card shows (`share-fart` screens/share-card.md). Built only from your own fart. It holds no coordinates,
 * no time of day, no fart id and no link, so nothing drawn from it can locate you or lead into the app (epic decision 7).
 */
data class ShareCardContent(
    /** The avatar cosmetic worn on the fart; an unknown or null id draws the neutral stand-in. */
    val avatarId: String?,
    /** 1..5. */
    val flavorStep: Int,
    /** 0..100. */
    val intensityPercent: Int,
    /** Your words, trimmed; null shows the no-words voice line. */
    val caption: String?,
    val displayName: String,
    /** Your streak as shown today; the card shows it from [MIN_STREAK_SHOWN] days. */
    val streakDays: Int,
    /** The day the fart was logged, in the device's time zone. Never finer than the day. */
    val day: LocalDate,
) {
    val showStreak: Boolean get() = streakDays >= MIN_STREAK_SHOWN

    companion object {
        const val MIN_STREAK_SHOWN = 2
        private const val MAX_FLAVOR = 5
        private const val MAX_PERCENT = 100

        @Suppress("LongParameterList") // one value per card field; every call site names them
        fun of(
            avatarId: String?,
            flavorStep: Int,
            intensity: Double,
            description: String?,
            displayName: String,
            streakDays: Int,
            loggedAtEpochMs: Long,
            timeZone: TimeZone,
        ): ShareCardContent = ShareCardContent(
            avatarId = avatarId,
            flavorStep = flavorStep.coerceIn(1, MAX_FLAVOR),
            intensityPercent = (intensity * MAX_PERCENT).roundToInt().coerceIn(0, MAX_PERCENT),
            caption = description?.trim()?.takeIf { it.isNotEmpty() },
            displayName = displayName,
            streakDays = streakDays.coerceAtLeast(0),
            day = Instant.fromEpochMilliseconds(loggedAtEpochMs).toLocalDateTime(timeZone).date,
        )
    }
}

/** The store pages the share text links to (ADR-0035: store links only at launch). */
object StoreLinks {
    /** Always the prod package: a dev build's shares still point at the real listing. */
    const val PLAY_STORE_URL = "https://play.google.com/store/apps/details?id=com.ahmetbozkan.fartmap"

    /** The App Store numeric app id; null until the App Store Connect record exists (`planning/OwnerTodo.md`). */
    val APP_STORE_ID: String? = null

    fun appStoreUrl(appId: String?): String? = appId?.let { "https://apps.apple.com/app/id$it" }
}

/** The text that travels with the card image: the localized lead line, then each store link on its own line. */
object ShareText {
    fun build(lead: String, appStoreUrl: String?, playStoreUrl: String = StoreLinks.PLAY_STORE_URL): String =
        listOfNotNull(lead, appStoreUrl, playStoreUrl).joinToString("\n")
}

/** Where a completed share went, bucketed for analytics (`share_created.target`); never a raw package or id. */
enum class ShareTarget(val analyticsValue: String) {
    INSTAGRAM("instagram"),
    TIKTOK("tiktok"),
    SNAPCHAT("snapchat"),
    WHATSAPP("whatsapp"),
    MESSAGES("messages"),
    OTHER("other"),
    ;

    companion object {
        private val messages = setOf(
            "com.google.android.apps.messaging",
            "com.samsung.android.messaging",
            "com.android.mms",
            "com.apple.uikit.activity.message",
        )

        /** [identifier] is an Android package name or an iOS activity type; unknown or null is [OTHER]. */
        fun fromIdentifier(identifier: String?): ShareTarget {
            val id = identifier?.lowercase() ?: return OTHER
            return when {
                "instagram" in id -> INSTAGRAM
                "musically" in id || "tiktok" in id || "aweme" in id || "trill" in id -> TIKTOK
                "snapchat" in id -> SNAPCHAT
                "whatsapp" in id -> WHATSAPP
                messages.any { id.startsWith(it) } -> MESSAGES
                else -> OTHER
            }
        }
    }
}

/**
 * The fart a share preview is drawn from: your own fart's sheet or the post-log card (epic decision 3). Card fields
 * only: no id, no coordinates, nothing that could locate you.
 */
data class ShareSubject(
    val avatarId: String?,
    /** 1..5. */
    val flavorStep: Int,
    /** 0.0..1.0. */
    val intensity: Double,
    val description: String?,
    val loggedAtEpochMs: Long,
)

/** Where a share started (`surface` on the share events). */
enum class ShareSurface(val analyticsValue: String) {
    DETAIL("detail"),
    POST_LOG("post_log"),
}
