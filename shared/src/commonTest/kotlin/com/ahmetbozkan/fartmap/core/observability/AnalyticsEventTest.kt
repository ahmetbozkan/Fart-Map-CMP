package com.ahmetbozkan.fartmap.core.observability

import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticType
import com.ahmetbozkan.fartmap.core.domain.feed.FeedSegment
import com.ahmetbozkan.fartmap.core.domain.map.MapFilter
import com.ahmetbozkan.fartmap.core.domain.purchases.PlanPeriod
import com.ahmetbozkan.fartmap.core.domain.purchases.PurchaseTarget
import com.ahmetbozkan.fartmap.core.domain.visibility.VisibilityMode
import com.ahmetbozkan.fartmap.core.observability.AnalyticsEvent.LocationPermissionResult
import com.ahmetbozkan.fartmap.core.observability.AnalyticsEvent.MapViewed
import com.ahmetbozkan.fartmap.core.observability.AnalyticsEvent.MarkerOpened
import com.ahmetbozkan.fartmap.core.observability.AnalyticsEvent.MarkerSource
import kotlin.test.Test
import kotlin.test.assertEquals

class AnalyticsEventTest {

    @Test
    fun markerCountsAreBucketed() {
        val buckets = listOf(0, 1, 9, 10, 49, 50, 5000).map(AnalyticsEvent::markerCountBucket)

        assertEquals(listOf("0", "1_9", "1_9", "10_49", "10_49", "50_plus", "50_plus"), buckets)
    }

    @Test
    fun mapViewedCarriesOnlyTheBucketAndTheFilter() {
        val event = MapViewed(markerCount = 12, filter = MapFilter.FOLLOWERS)

        assertEquals("map_viewed", event.name)
        assertEquals(mapOf<String, Any>("marker_count_bucket" to "10_49", "filter" to "followers"), event.params)
    }

    @Test
    fun followEventsCarryOnlyCategories() {
        assertEquals("follow_created", AnalyticsEvent.FollowCreated(AnalyticsEvent.FollowPath.OPEN).name)
        assertEquals(
            mapOf<String, Any>("path" to "request"),
            AnalyticsEvent.FollowCreated(AnalyticsEvent.FollowPath.REQUEST).params,
        )
        val resolved = AnalyticsEvent.FollowRequestResolved(AnalyticsEvent.FollowRequestResult.DECLINED)
        assertEquals("follow_request_resolved", resolved.name)
        assertEquals(mapOf<String, Any>("result" to "declined"), resolved.params)
        assertEquals("unfollowed", AnalyticsEvent.Unfollowed.name)
        assertEquals(emptyMap(), AnalyticsEvent.Unfollowed.params)
        assertEquals("follower_removed", AnalyticsEvent.FollowerRemoved.name)
        assertEquals(emptyMap(), AnalyticsEvent.FollowerRemoved.params)
    }

    @Test
    fun profileAndLookEventsCarryOnlyCategories() {
        assertEquals("profile_viewed", AnalyticsEvent.ProfileViewed(AnalyticsEvent.ProfileSource.PUSH).name)
        assertEquals(
            mapOf("source" to "push"),
            AnalyticsEvent.ProfileViewed(AnalyticsEvent.ProfileSource.PUSH).params,
        )
        assertEquals(
            listOf(AnalyticsEvent.ProfileSource.LIST, AnalyticsEvent.ProfileSource.MAP_SHEET),
            listOf("list", "nope").map(AnalyticsEvent.ProfileSource::fromWire),
        )
        assertEquals("look_viewed", AnalyticsEvent.LookViewed.name)
        assertEquals(emptyMap(), AnalyticsEvent.LookViewed.params)
        assertEquals(mapOf("target" to "store"), AnalyticsEvent.LookTapped(AnalyticsEvent.LookTarget.STORE).params)
    }

    @Test
    fun purchaseEventsNameTheKindAndThePlanButNeverTheProduct() {
        fun params(target: PurchaseTarget) = AnalyticsEvent.PurchaseStarted(target).params

        assertEquals(mapOf<String, Any>("item_type" to "sound"), params(PurchaseTarget.Item("s", CosmeticType.SOUND)))
        assertEquals(mapOf<String, Any>("item_type" to "pack"), params(PurchaseTarget.Pack("p", setOf("s"))))
        val annual = PurchaseTarget.AllAccess("all_access:annual", PlanPeriod.ANNUAL)
        assertEquals(mapOf<String, Any>("item_type" to "subscription", "plan" to "annual"), params(annual))
        assertEquals(
            mapOf<String, Any>("item_type" to "subscription", "plan" to "annual", "result_category" to "cancelled"),
            AnalyticsEvent.PurchaseFailed(annual, "cancelled").params,
        )
    }

    @Test
    fun storeEventsCarryOnlyCategories() {
        val events = listOf(
            AnalyticsEvent.PaywallShown(AnalyticsEvent.PaywallSource.STORE),
            AnalyticsEvent.PaywallDismissed(AnalyticsEvent.PaywallSource.UNLOCK_SHEET),
            AnalyticsEvent.StarterOfferShown,
            AnalyticsEvent.StarterOfferResult(AnalyticsEvent.OfferResult.DISMISSED),
            AnalyticsEvent.CosmeticUsed(CosmeticType.AVATAR, AnalyticsEvent.CosmeticUse.WEAR),
            AnalyticsEvent.PurchasesRestored(AnalyticsEvent.RestoreSource.PAYWALL, "completed"),
        )

        assertEquals(
            listOf<Pair<String, Map<String, Any>>>(
                "paywall_shown" to mapOf("source" to "store"),
                "paywall_dismissed" to mapOf("source" to "unlock_sheet"),
                "starter_offer_shown" to emptyMap(),
                "starter_offer_result" to mapOf("result_category" to "dismissed"),
                "cosmetic_used" to mapOf("item_type" to "avatar", "action" to "wear"),
                "purchases_restored" to mapOf("source" to "paywall", "result_category" to "completed"),
            ),
            events.map { it.name to it.params },
        )
    }

    @Test
    fun followPushTypesParseFromTheirWireNames() {
        val types = listOf("new_follower", "follow_request", "follow_accepted", "reaction", "nope", null)
            .map(AnalyticsEvent.NotificationType::fromWire)

        assertEquals(
            listOf(
                AnalyticsEvent.NotificationType.NEW_FOLLOWER,
                AnalyticsEvent.NotificationType.FOLLOW_REQUEST,
                AnalyticsEvent.NotificationType.FOLLOW_ACCEPTED,
                AnalyticsEvent.NotificationType.REACTION,
                AnalyticsEvent.NotificationType.UNKNOWN,
                AnalyticsEvent.NotificationType.UNKNOWN,
            ),
            types,
        )
    }

    @Test
    fun markerOpenedCarriesOwnershipAndSource() {
        val event = MarkerOpened(isOwn = true, source = MarkerSource.MAP)

        assertEquals("marker_opened", event.name)
        assertEquals(mapOf<String, Any>("is_own" to true, "source" to "map"), event.params)
    }

    @Test
    fun markerOpenedFromTheFeedUsesItsWireName() {
        val event = MarkerOpened(isOwn = false, source = MarkerSource.FEED)

        assertEquals("feed", event.params["source"])
    }

    @Test
    fun feedSegmentViewedCarriesOnlyTheSegmentAndWhetherItWidened() {
        val event = AnalyticsEvent.FeedSegmentViewed(FeedSegment.NEARBY, widened = true)

        assertEquals("feed_segment_viewed", event.name)
        assertEquals(mapOf("segment" to "nearby", "widened" to true), event.params)
        assertEquals("feed", AnalyticsEvent.ProfileSource.fromWire("feed").wireName)
    }

    @Test
    fun markerOpenedFromTheNearbyCarouselUsesItsWireName() {
        val event = MarkerOpened(isOwn = false, source = MarkerSource.CAROUSEL)

        assertEquals("carousel", event.params["source"])
    }

    @Test
    fun locationPermissionResultCarriesOnlyTheResult() {
        val wires = LocationPermissionResult.Result.entries.map { LocationPermissionResult(it).params }

        val denied = LocationPermissionResult(LocationPermissionResult.Result.DENIED)
        assertEquals("location_permission_result", denied.name)
        assertEquals(
            listOf<Map<String, Any>>(
                mapOf("result" to "granted"),
                mapOf("result" to "denied"),
                mapOf("result" to "blocked"),
            ),
            wires,
        )
    }

    @Test
    fun notificationPermissionEventsUseTheirWireNames() {
        val prompted = AnalyticsEvent.NotificationPermissionPrompted
        val result = AnalyticsEvent.NotificationPermissionResult(granted = true)

        assertEquals("notification_permission_prompted", prompted.name)
        assertEquals(emptyMap<String, Any>(), prompted.params)
        assertEquals("notification_permission_result", result.name)
        assertEquals(mapOf<String, Any>("granted" to true), result.params)
    }

    @Test
    fun logStartedCarriesTheEntry() {
        val event = AnalyticsEvent.LogStarted(AnalyticsEvent.LogEntry.FAB)

        assertEquals("log_started", event.name)
        assertEquals(mapOf<String, Any>("entry" to "fab"), event.params)
    }

    @Test
    fun logSubmittedCarriesCategoriesAndBooleansOnly() {
        val event = AnalyticsEvent.LogSubmitted(
            visibility = VisibilityMode.FOLLOWERS,
            hasDescription = false,
            hasSound = false,
            avatarIsFree = true,
            offline = true,
        )

        assertEquals("log_submitted", event.name)
        assertEquals(
            mapOf<String, Any>(
                "visibility" to "followers",
                "has_description" to false,
                "has_sound" to false,
                "avatar_is_free" to true,
                "offline" to true,
            ),
            event.params,
        )
    }

    @Test
    fun logAbandonedCarriesOnlyTheStepReached() {
        assertEquals("log_abandoned", AnalyticsEvent.LogAbandoned(AnalyticsEvent.LogStep.LOCATION).name)
        assertEquals(
            listOf("location", "details", "failed"),
            AnalyticsEvent.LogStep.entries.map { AnalyticsEvent.LogAbandoned(it).params["step_reached"] },
        )
        assertEquals(setOf("step_reached"), AnalyticsEvent.LogAbandoned(AnalyticsEvent.LogStep.FAILED).params.keys)
    }
}
