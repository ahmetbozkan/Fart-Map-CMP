package com.ahmetbozkan.fartmap.core.observability

import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticType
import com.ahmetbozkan.fartmap.core.domain.feed.FeedSegment
import com.ahmetbozkan.fartmap.core.domain.map.MapFilter
import com.ahmetbozkan.fartmap.core.domain.purchases.PurchaseTarget
import com.ahmetbozkan.fartmap.core.domain.reaction.ReactionType
import com.ahmetbozkan.fartmap.core.domain.safety.ReportReason
import com.ahmetbozkan.fartmap.core.domain.share.ShareSurface
import com.ahmetbozkan.fartmap.core.domain.share.ShareTarget
import com.ahmetbozkan.fartmap.core.domain.visibility.AgeBand
import com.ahmetbozkan.fartmap.core.domain.visibility.VisibilityMode

/**
 * The analytics event contract (Observability.md §6 and the §11 taxonomy). Names and parameters are stable; values
 * are ids, categories and booleans only — never free text, coordinates or tokens. Add events here only together
 * with the §11 table.
 */
sealed interface AnalyticsEvent {
    val name: String
    val params: Map<String, Any>

    /** Start with an active session; [isFirstOpen] is true only for the first one after install. */
    data class AppOpen(val sessionKind: SessionKind, val isFirstOpen: Boolean) : AnalyticsEvent {
        override val name = "app_open"
        override val params: Map<String, Any>
            get() = mapOf("session_kind" to sessionKind.wireName, "is_first_open" to isFirstOpen)
    }

    enum class SessionKind(val wireName: String) { ANONYMOUS("anonymous"), LINKED("linked") }

    /** The Map tab was shown and its first result is in; [markerCount] is sent as a bucket only. */
    data class MapViewed(val markerCount: Int, val filter: MapFilter) : AnalyticsEvent {
        override val name = "map_viewed"
        override val params: Map<String, Any>
            get() = mapOf(
                "marker_count_bucket" to markerCountBucket(markerCount),
                "filter" to filter.wireName.lowercase()
            )
    }

    /** A marker was tapped (the tap that opens the detail sheet from EPIC-01-05 on). */
    data class MarkerOpened(val isOwn: Boolean, val source: MarkerSource) : AnalyticsEvent {
        override val name = "marker_opened"
        override val params: Map<String, Any>
            get() = mapOf("is_own" to isOwn, "source" to source.wireName)
    }

    /** The open fart's sheet reached full height: the fart detail (fart-detail chunk 3). */
    data class FartExpanded(val isOwn: Boolean, val isOfficial: Boolean) : AnalyticsEvent {
        override val name = "fart_expanded"
        override val params: Map<String, Any>
            get() = mapOf("is_own" to isOwn, "is_official" to isOfficial)
    }

    /** A fart's sound played: [SoundTrigger.AUTO] on open, [SoundTrigger.BUTTON] from ▶. [isPaid]: a paid sound. */
    data class SoundPlayed(val trigger: SoundTrigger, val isPaid: Boolean) : AnalyticsEvent {
        override val name = "sound_played"
        override val params: Map<String, Any>
            get() = mapOf("trigger" to trigger.wireName, "is_paid" to isPaid)
    }

    enum class SoundTrigger(val wireName: String) { AUTO("auto"), BUTTON("button") }

    /** A reaction was set on a fart (a replace counts as given). Never the fart or the user. */
    data class ReactionGiven(val type: ReactionType, val isOwnFart: Boolean) : AnalyticsEvent {
        override val name = "reaction_given"
        override val params: Map<String, Any>
            get() = mapOf("type" to type.wireName.lowercase(), "is_own_fart" to isOwnFart)
    }

    /** The user took their reaction back. */
    data class ReactionRemoved(val type: ReactionType, val isOwnFart: Boolean) : AnalyticsEvent {
        override val name = "reaction_removed"
        override val params: Map<String, Any>
            get() = mapOf("type" to type.wireName.lowercase(), "is_own_fart" to isOwnFart)
    }

    /** [PUSH]: opened from a tapped push; [LINK]: from a `fartmap://` URL that isn't a push (STORY-01-08-04). */
    enum class MarkerSource(val wireName: String) {
        MAP("map"),

        /** A row of the Feed tab, or "View on Map" on one (feed decision 12; replaced `social_tab`). */
        FEED("feed"),
        PUSH("push"),
        LINK("link"),

        /** A card in the map's nearby carousel (explore-map journey decision 11). */
        CAROUSEL("carousel"),

        /** "View" on the logged confirmation card (log-fart chunk 5). */
        LOGGED_CARD("logged_card"),

        /** A row of "My farts" on Profile (my-profile journey decision 1). */
        PROFILE("profile"),

        /** A row of "Their farts" on someone's profile (other-profiles screen decision 7). */
        USER_PROFILE("user_profile"),
    }

    /** A tapped push was opened into the app, whatever the outcome (Observability §11 "deep link resolved"). */
    data class NotificationOpened(val type: NotificationType) : AnalyticsEvent {
        override val name = "notification_opened"
        override val params: Map<String, Any>
            get() = mapOf("type" to type.wireName)
    }

    /** A push payload's `notification_type`, as a category; anything unrecognised is [UNKNOWN]. */
    enum class NotificationType(val wireName: String) {
        REACTION("reaction"),
        NEW_FOLLOWER("new_follower"),
        FOLLOW_REQUEST("follow_request"),
        FOLLOW_ACCEPTED("follow_accepted"),
        UNKNOWN("unknown"),
        ;

        /** A follow-graph push (follow-graph decision 5), whose link opens a profile or the Followers list. */
        val isFollow: Boolean get() = this == NEW_FOLLOWER || this == FOLLOW_REQUEST || this == FOLLOW_ACCEPTED

        companion object {
            fun fromWire(raw: String?): NotificationType =
                entries.firstOrNull { it != UNKNOWN && it.wireName == raw } ?: UNKNOWN
        }
    }

    /** A follow the server accepted (follow-graph decision 12): instant ([FollowPath.OPEN]) or a teen's request. No ids. */
    data class FollowCreated(val path: FollowPath) : AnalyticsEvent {
        override val name = "follow_created"
        override val params: Map<String, Any>
            get() = mapOf("path" to path.wireName)
    }

    enum class FollowPath(val wireName: String) { OPEN("open"), REQUEST("request") }

    /** A pending request ended: approved or declined by the target, or cancelled by the requester. No ids. */
    data class FollowRequestResolved(val result: FollowRequestResult) : AnalyticsEvent {
        override val name = "follow_request_resolved"
        override val params: Map<String, Any>
            get() = mapOf("result" to result.wireName)
    }

    enum class FollowRequestResult(val wireName: String) {
        APPROVED("approved"),
        DECLINED("declined"),
        CANCELLED("cancelled"),
    }

    /** The user unfollowed someone. No ids. */
    data object Unfollowed : AnalyticsEvent {
        override val name = "unfollowed"
        override val params: Map<String, Any> get() = emptyMap()
    }

    /** Someone else's profile was opened (other-profiles decision 14); [source] is the way in. Never a uid. */
    data class ProfileViewed(val source: ProfileSource) : AnalyticsEvent {
        override val name = "profile_viewed"
        override val params: Map<String, Any>
            get() = mapOf("source" to source.wireName)
    }

    /**
     * The author row on a fart's map sheet, a tapped follow push, a row of a Followers/Following list, or an author on
     * the Feed (a row or the sheet opened from it, feed decision 4).
     */
    enum class ProfileSource(val wireName: String) {
        MAP_SHEET("map_sheet"),
        PUSH("push"),
        LIST("list"),
        FEED("feed"),
        ;

        companion object {
            /** Unknown input (a restored route from an older build) counts as the map sheet, the main way in. */
            fun fromWire(raw: String?): ProfileSource = entries.firstOrNull { it.wireName == raw } ?: MAP_SHEET
        }
    }

    /**
     * A Feed segment's first page was shown (feed decision 12): on open and on each switch. [widened]: Nearby read the
     * wider area (always false for Following). No ids, no cells.
     */
    data class FeedSegmentViewed(val segment: FeedSegment, val widened: Boolean) : AnalyticsEvent {
        override val name = "feed_segment_viewed"
        override val params: Map<String, Any>
            get() = mapOf("segment" to segment.wireName, "widened" to widened)
    }

    /** "Get this look" opened from someone's avatar (other-profiles screen decision 11). No ids. */
    data object LookViewed : AnalyticsEvent {
        override val name = "look_viewed"
        override val params: Map<String, Any> get() = emptyMap()
    }

    /** A button on "Get this look": wear it (owned or free) or see it in the Store. No ids. */
    data class LookTapped(val target: LookTarget) : AnalyticsEvent {
        override val name = "look_tapped"
        override val params: Map<String, Any>
            get() = mapOf("target" to target.wireName)
    }

    enum class LookTarget(val wireName: String) { WEAR("wear"), STORE("store") }

    /** The user removed one of their followers. No ids. */
    data object FollowerRemoved : AnalyticsEvent {
        override val name = "follower_removed"
        override val params: Map<String, Any> get() = emptyMap()
    }

    /** The owner turned "Show who I follow" on or off (ADR-0012, other-profiles decision 10). */
    data class FollowingListVisibilityChanged(val on: Boolean) : AnalyticsEvent {
        override val name = "following_list_visibility_changed"
        override val params: Map<String, Any>
            get() = mapOf("on" to on)
    }

    /** A foreground location permission request ended with a decision ("center on me", STORY-01-03-04). */
    data class LocationPermissionResult(val result: Result) : AnalyticsEvent {
        override val name = "location_permission_result"
        override val params: Map<String, Any>
            get() = mapOf("result" to result.wireName)

        enum class Result(val wireName: String) { GRANTED("granted"), DENIED("denied"), BLOCKED("blocked") }
    }

    /** The log sheet opened (L1 funnel start); [entry] is where it was opened from (log-fart decision 14). */
    data class LogStarted(val entry: LogEntry) : AnalyticsEvent {
        override val name = "log_started"
        override val params: Map<String, Any>
            get() = mapOf("entry" to entry.wireName)
    }

    /** 💨, the map's "be the first" card, the Feed's empty state, or [REJECTED]: "Open" on a refused log's snackbar. */
    enum class LogEntry(val wireName: String) {
        FAB("fab"),
        MAP_EMPTY("map_empty"),
        FEED_EMPTY("feed_empty"),
        REJECTED("rejected"),

        /** "Log your first" on Profile's empty history (my-profile screen decision 9). */
        PROFILE_EMPTY("profile_empty"),

        /** "Log with it" in the Store (store decision 3). */
        STORE("store"),
    }

    /** The 60 s throttle showed its countdown on the log sheet (ADR-0033); at most once per open. No params. */
    data object LogThrottled : AnalyticsEvent {
        override val name = "log_throttled"
        override val params: Map<String, Any> get() = emptyMap()
    }

    /**
     * The story hit the banned-term filter and "Let It Rip" was blocked (log-fart decision 10); at most once per open.
     * Never the term or the text.
     */
    data object StoryBlocked : AnalyticsEvent {
        override val name = "story_blocked"
        override val params: Map<String, Any> get() = emptyMap()
    }

    /** Log Fart left without a hand-off (L1 leak rate); [step] is how far the user got, never what they typed. */
    data class LogAbandoned(val step: LogStep) : AnalyticsEvent {
        override val name = "log_abandoned"
        override val params: Map<String, Any>
            get() = mapOf("step_reached" to step.wireName)
    }

    /** `location`: no point yet; `details`: a point is resolved; `failed`: the last submit failed. */
    enum class LogStep(val wireName: String) { LOCATION("location"), DETAILS("details"), FAILED("failed") }

    /** "Let It Rip" tapped with a resolved location (Observability.md §11: "submit tapped"). */
    data class LogSubmitted(
        val visibility: VisibilityMode,
        val hasDescription: Boolean,
        val hasSound: Boolean,
        val avatarIsFree: Boolean,
        val offline: Boolean,
    ) : AnalyticsEvent {
        override val name = "log_submitted"
        override val params: Map<String, Any>
            get() = mapOf(
                "visibility" to visibility.wireName.lowercase(),
                "has_description" to hasDescription,
                "has_sound" to hasSound,
                "avatar_is_free" to avatarIsFree,
                "offline" to offline,
            )
    }

    /**
     * The new fart's marker dropped onto the map after a log (logged-confirmation, decision 1). [delay] is the time
     * from the hand-off to the drop, bucketed; [offline] whether the log was queued. No id, no coordinates.
     */
    data class MarkerAppeared(val delay: DelayBucket, val offline: Boolean) : AnalyticsEvent {
        override val name = "marker_appeared"
        override val params: Map<String, Any> get() = mapOf("delay_bucket" to delay.wireName, "offline" to offline)
    }

    enum class DelayBucket(val wireName: String) {
        UNDER_1S("lt_1s"),
        ONE_TO_3S("1_3s"),
        THREE_TO_10S("3_10s"),
        OVER_10S("gt_10s"),
        ;

        companion object {
            private const val ONE_SECOND_MS = 1_000L
            private const val THREE_SECONDS_MS = 3_000L
            private const val TEN_SECONDS_MS = 10_000L

            fun of(millis: Long): DelayBucket = when {
                millis < ONE_SECOND_MS -> UNDER_1S
                millis < THREE_SECONDS_MS -> ONE_TO_3S
                millis < TEN_SECONDS_MS -> THREE_TO_10S
                else -> OVER_10S
            }
        }
    }

    /** The user confirmed deleting their own fart (a band, never a date of birth). */
    data class FartDeleted(val ageBand: AgeBand) : AnalyticsEvent {
        override val name = "fart_deleted"
        override val params: Map<String, Any>
            get() = mapOf(
                "age_bucket" to when (ageBand) {
                    AgeBand.ADULT -> "18_plus"
                    AgeBand.TEEN -> "13_17"
                    AgeBand.UNKNOWN -> "unknown"
                },
            )
    }

    /** The post-first-log nudge to link an account was shown (ADR-0018 §3). */
    data class AccountLinkPrompted(val provider: LinkProvider) : AnalyticsEvent {
        override val name = "account_link_prompted"
        override val params: Map<String, Any>
            get() = mapOf("provider" to provider.wireName)
    }

    /** A guest linked an account from the nudge. */
    data class AccountLinked(val provider: LinkProvider) : AnalyticsEvent {
        override val name = "account_linked"
        override val params: Map<String, Any>
            get() = mapOf("provider" to provider.wireName)
    }

    enum class LinkProvider(val wireName: String) { GOOGLE("google") }

    /** The notification soft-ask became visible after a log (ADR-0023). */
    data object NotificationPermissionPrompted : AnalyticsEvent {
        override val name = "notification_permission_prompted"
        override val params: Map<String, Any>
            get() = emptyMap()
    }

    /** The soft-ask was answered: the OS decision after "Ping me", false after "Not now" or a dismiss. */
    data class NotificationPermissionResult(val granted: Boolean) : AnalyticsEvent {
        override val name = "notification_permission_result"
        override val params: Map<String, Any>
            get() = mapOf("granted" to granted)
    }

    /** A report was submitted (counter-metric, Metrics.md §8). Never the reporter, the target id or any text. */
    data class ReportSubmitted(val targetType: SafetyTarget, val reason: ReportReason) : AnalyticsEvent {
        override val name = "report_submitted"
        override val params: Map<String, Any>
            get() = mapOf("target_type" to targetType.wireName, "reason_code" to reason.wireName.lowercase())
    }

    /** A block was confirmed (counter-metric). Never who blocked whom. */
    data class BlockApplied(val targetType: SafetyTarget) : AnalyticsEvent {
        override val name = "block_applied"
        override val params: Map<String, Any>
            get() = mapOf("target_type" to targetType.wireName)
    }

    enum class SafetyTarget(val wireName: String) { FART("fart"), USER("user") }

    /** The Store tab opened. The name predates the Store, kept so the numbers stay comparable. No parameters. */
    data object WardrobeOpened : AnalyticsEvent {
        override val name = "wardrobe_opened"
        override val params: Map<String, Any> get() = emptyMap()
    }

    /** "All ›" opened the avatar or sound picker sheet on the log sheet (log-fart chunk 4). */
    data class CosmeticPickerOpened(val type: CosmeticType) : AnalyticsEvent {
        override val name = "cosmetic_picker_opened"
        override val params: Map<String, Any> get() = mapOf("type" to type.wireName.lowercase())
    }

    /**
     * The unlock sheet was shown for a locked target. [itemType] null is a pack. [options] says which unlock paths
     * the sheet could offer: `none` until purchases (STORY-01-06-03), then `buy`, then `buy_ad` (STORY-01-06-04).
     */
    data class CosmeticSheetShown(val itemType: CosmeticType?, val options: SheetOptions) : AnalyticsEvent {
        override val name = "cosmetic_sheet_shown"
        override val params: Map<String, Any>
            get() = mapOf("item_type" to (itemType?.wireName?.lowercase() ?: "pack"), "options" to options.wireName)
    }

    enum class SheetOptions(val wireName: String) { NONE("none"), BUY("buy"), AD("ad"), BUY_AD("buy_ad") }

    /** A purchase was started: the store sheet was asked for. Never the product id, a price or a receipt. */
    data class PurchaseStarted(val target: PurchaseTarget) : AnalyticsEvent {
        override val name = "purchase_started"
        override val params: Map<String, Any> get() = purchaseParams(target)
    }

    /** The store confirmed the payment ([resultCategory] `completed`); the unlock follows from the server. */
    data class PurchaseCompleted(val target: PurchaseTarget, val resultCategory: String) : AnalyticsEvent {
        override val name = "purchase_completed"
        override val params: Map<String, Any>
            get() = purchaseParams(target) + ("result_category" to resultCategory)
    }

    /** No payment now: `cancelled`, `payment_pending`, `already_owned`, or an [AppError] category. */
    data class PurchaseFailed(val target: PurchaseTarget, val resultCategory: String) : AnalyticsEvent {
        override val name = "purchase_failed"
        override val params: Map<String, Any>
            get() = purchaseParams(target) + ("result_category" to resultCategory)
    }

    /** The all-access paywall opened, always from a tap (store decision 4); once per open. */
    data class PaywallShown(val source: PaywallSource) : AnalyticsEvent {
        override val name = "paywall_shown"
        override val params: Map<String, Any> get() = mapOf("source" to source.wireName)
    }

    /** The paywall was closed without subscribing. */
    data class PaywallDismissed(val source: PaywallSource) : AnalyticsEvent {
        override val name = "paywall_dismissed"
        override val params: Map<String, Any> get() = mapOf("source" to source.wireName)
    }

    /**
     * [PROFILE] is the own supporter badge and [SETTINGS] the "Manage all-access" row: both open the status page only
     * while all-access runs.
     */
    enum class PaywallSource(val wireName: String) {
        STORE("store"),
        UNLOCK_SHEET("unlock_sheet"),
        PROFILE("profile"),
        SETTINGS("settings"),
    }

    /** The one-time starter pack sheet was shown after the first log (store decision 6). */
    data object StarterOfferShown : AnalyticsEvent {
        override val name = "starter_offer_shown"
        override val params: Map<String, Any> get() = emptyMap()
    }

    /** How the starter pack sheet ended. A failed try isn't an end: `purchase_failed` counts it. */
    data class StarterOfferResult(val result: OfferResult) : AnalyticsEvent {
        override val name = "starter_offer_result"
        override val params: Map<String, Any> get() = mapOf("result_category" to result.wireName)
    }

    enum class OfferResult(val wireName: String) { BOUGHT("bought"), DISMISSED("dismissed") }

    /** "Wear it" or "Log with it" was tapped in the Store or on the unlock sheet (store decision 3). */
    data class CosmeticUsed(val itemType: CosmeticType, val action: CosmeticUse) : AnalyticsEvent {
        override val name = "cosmetic_used"
        override val params: Map<String, Any>
            get() = mapOf("item_type" to itemType.wireName.lowercase(), "action" to action.wireName)
    }

    enum class CosmeticUse(val wireName: String) { WEAR("wear"), LOG("log") }

    /**
     * A restore the user asked for ended: `completed`, or an [AppError] category. The store's own restore for a late
     * purchase isn't counted.
     */
    data class PurchasesRestored(val source: RestoreSource, val resultCategory: String) : AnalyticsEvent {
        override val name = "purchases_restored"
        override val params: Map<String, Any>
            get() = mapOf("source" to source.wireName, "result_category" to resultCategory)
    }

    enum class RestoreSource(val wireName: String) {
        PAYWALL("paywall"),
        UNLOCK_SHEET("unlock_sheet"),
        SETTINGS("settings"),
    }

    /** An ad was asked for ("Watch ad"), after the checks that can end it without one. */
    data class RewardedAdRequested(val itemType: CosmeticType) : AnalyticsEvent {
        override val name = "rewarded_ad_requested"
        override val params: Map<String, Any> get() = mapOf("item_type" to itemType.wireName.lowercase())
    }

    /** The ad was watched to the end; the token follows from the server. */
    data class RewardedAdCompleted(val itemType: CosmeticType) : AnalyticsEvent {
        override val name = "rewarded_ad_completed"
        override val params: Map<String, Any> get() = mapOf("item_type" to itemType.wireName.lowercase())
    }

    /** No reward: `cap_reached`, `dismissed`, `no_ad`, `not_allowed` (consent), or an [AppError] category. */
    data class RewardedAdFailed(val itemType: CosmeticType, val resultCategory: String) : AnalyticsEvent {
        override val name = "rewarded_ad_failed"
        override val params: Map<String, Any>
            get() = mapOf("item_type" to itemType.wireName.lowercase(), "result_category" to resultCategory)
    }

    /** A fart that spends a rewarded token was handed off. */
    data class RewardedUnlockConsumed(val itemType: CosmeticType) : AnalyticsEvent {
        override val name = "rewarded_unlock_consumed"
        override val params: Map<String, Any> get() = mapOf("item_type" to itemType.wireName.lowercase())
    }

    /**
     * The server-kept streak rose while the app was open (my-profile decision 19), fired once by the shell. The
     * length is sent as a bucket only ([lengthBucket] from `streakBucket`).
     */
    data class StreakExtended(val lengthBucket: String) : AnalyticsEvent {
        override val name = "streak_extended"
        override val params: Map<String, Any> get() = mapOf("length_bucket" to lengthBucket)
    }

    /** Profile's Collection card was shown, once per visit (my-profile screen decision 15). No parameters. */
    data object CollectionViewed : AnalyticsEvent {
        override val name = "collection_viewed"
        override val params: Map<String, Any> get() = emptyMap()
    }

    /** The share preview opened (share-fart screen decision 3); once per open. No ids, no location. */
    data class ShareCardPreviewed(val surface: ShareSurface) : AnalyticsEvent {
        override val name = "share_card_previewed"
        override val params: Map<String, Any> get() = mapOf("surface" to surface.analyticsValue)
    }

    /**
     * The OS share sheet reported a target (iOS: completed; Android: the app picked). [target] is the bucket only,
     * never a raw package name or activity type.
     */
    data class ShareCreated(val surface: ShareSurface, val target: ShareTarget) : AnalyticsEvent {
        override val name = "share_created"
        override val params: Map<String, Any>
            get() = mapOf("surface" to surface.analyticsValue, "target" to target.analyticsValue)
    }

    /** The card was saved to the gallery. */
    data class ShareImageSaved(val surface: ShareSurface) : AnalyticsEvent {
        override val name = "share_image_saved"
        override val params: Map<String, Any> get() = mapOf("surface" to surface.analyticsValue)
    }

    /** A tap on Profile's Collection card: Store › / Browse, or a locked tile (which opens the unlock sheet). */
    data class CollectionTapped(val target: CollectionTarget) : AnalyticsEvent {
        override val name = "collection_tapped"
        override val params: Map<String, Any> get() = mapOf("target" to target.wireName)
    }

    enum class CollectionTarget(val wireName: String) { STORE("store"), LOCKED_ITEM("locked_item") }

    /** A successful Edit profile save, one per changed field (edit-profile decision 8). Never the name itself. */
    data class ProfileEdited(val edited: ProfileField) : AnalyticsEvent {
        override val name = "profile_edited"
        override val params: Map<String, Any> get() = mapOf("field" to edited.wireName)
    }

    enum class ProfileField(val wireName: String) { NAME("name"), AVATAR("avatar") }

    companion object {
        private const val FEW = 10
        private const val MANY = 50

        /** `0`, `1_9`, `10_49`, `50_plus` (Observability.md §11). */
        fun markerCountBucket(count: Int): String = when {
            count <= 0 -> "0"
            count < FEW -> "1_9"
            count < MANY -> "10_49"
            else -> "50_plus"
        }
    }
}

/** Sends [AnalyticsEvent]s to the analytics backend. Implemented in `firebaseData`; a no-op when collection is off. */
fun interface AnalyticsTracker {
    fun track(event: AnalyticsEvent)
}

private fun purchaseParams(target: PurchaseTarget): Map<String, Any> = when (target) {
    is PurchaseTarget.Item -> mapOf("item_type" to target.type.wireName.lowercase())
    is PurchaseTarget.Pack -> mapOf("item_type" to "pack")
    is PurchaseTarget.AllAccess -> mapOf("item_type" to "subscription", "plan" to target.period.name.lowercase())
}
