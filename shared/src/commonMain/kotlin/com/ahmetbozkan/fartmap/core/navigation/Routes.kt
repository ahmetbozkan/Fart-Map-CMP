package com.ahmetbozkan.fartmap.core.navigation

import com.ahmetbozkan.fartmap.core.domain.session.SessionState
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/** Root graph destinations (ADR-0005: typed, serializable routes). */
@Serializable
sealed interface Route

@Serializable
data object SplashRoute : Route

@Serializable
data object AuthRoute : Route

/** The 13+ age gate before the first Active session (ContentSafety.md §5). */
@Serializable
data object AgeGateRoute : Route

/** A deletion broke off after the server had removed the profile: only finishing it makes sense. */
@Serializable
data object FinishDeletingRoute : Route

/** Shown when an under-13 birth year was declared on this install. */
@Serializable
data object AgeBlockedRoute : Route

@Serializable
data object MainRoute : Route

/** The four root tabs around the 💨 action, Map first and default (ADR-0031). */
@Serializable
sealed interface TabRoute {
    @Serializable
    data object Map : TabRoute

    /** The Feed: Nearby and Following (`15-feed`). */
    @Serializable
    data object Feed : TabRoute

    /** Avatars, sounds and packs (`20-store`). */
    @Serializable
    data object Store : TabRoute

    @Serializable
    data object Profile : TabRoute

    companion object {
        val all: List<TabRoute> = listOf(Map, Feed, Store, Profile)
        val default: TabRoute = Map
    }
}

/**
 * Someone else's profile (`18-other-profiles/screens/someone-profile.md`), pushed over the current tab without the bar.
 * [uid] is validated before it gets here and never the viewer's own; [source] is `AnalyticsEvent.ProfileSource`'s wire
 * name (a String restores everywhere). [returning]: pushed again on the way back from one of their farts (not a new view).
 */
@Serializable
data class UserProfileRoute(val uid: String, val source: String, val returning: Boolean = false)

/**
 * Followers / Following (`18-other-profiles/screens/follow-lists.md`), pushed over the current tab without the bar.
 * [theirUid] empty = the viewer's own two tabs, opened on [tab] (`FollowTab`'s wire name); otherwise [theirUid]'s
 * opted-in Following list.
 */
@Serializable
data class FollowListsRoute(val theirUid: String = "", val tab: String = "followers")

/** Settings (STORY-01-07-01), pushed from the Profile tab without the bottom bar. */
@Serializable
data object SettingsRoute

/** Blocked people (PRIV-01, STORY-01-07-02), pushed from Settings without the bottom bar. */
@Serializable
data object BlockedPeopleRoute

/** Delete account (settings-safety chunk 6), pushed from Settings without the bottom bar. */
@Serializable
data object DeleteAccountRoute

/** The design-system component gallery (design-system chunk 3), pushed from Settings in dev builds only. */
@Serializable
data object ComponentGalleryRoute

/** Session → root destination (Architecture.md §7). [isDeleting]: this account's deletion was started. */
fun SessionState.rootRoute(isDeleting: Boolean = false): Route = when (this) {
    SessionState.Loading -> SplashRoute
    SessionState.SignedOut -> AuthRoute
    is SessionState.NeedsAgeBand -> if (isDeleting) FinishDeletingRoute else AgeGateRoute
    SessionState.AgeBlocked -> AgeBlockedRoute
    is SessionState.Active -> MainRoute
}

/**
 * The root navigation to perform when the session changes from showing [current]. Returns null when the root
 * destination is unchanged, so anonymous → linked keeps the back stack. A non-null result resets the back stack:
 * finishing auth clears the auth graph, and signing out clears the protected graph. While the session is still
 * Loading nothing moves, so a restored screen doesn't flicker through Splash while the session resolves.
 */
fun rootNavigationFor(current: Route?, session: SessionState, isDeleting: Boolean = false): Route? =
    if (session == SessionState.Loading) null else session.rootRoute(isDeleting).takeIf { it != current }

/** Decodes a route from external input (deep links, restored state); anything invalid falls back to the start. */
object RouteCodec {
    private val json = Json { ignoreUnknownKeys = false }

    fun encode(route: Route): String = json.encodeToString(Route.serializer(), route)

    fun decode(raw: String): Route = try {
        json.decodeFromString(Route.serializer(), raw)
    } catch (_: SerializationException) {
        SplashRoute
    } catch (_: IllegalArgumentException) {
        SplashRoute
    }
}
