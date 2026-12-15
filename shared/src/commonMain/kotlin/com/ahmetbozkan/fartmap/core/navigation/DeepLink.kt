package com.ahmetbozkan.fartmap.core.navigation

import com.ahmetbozkan.fartmap.core.observability.AnalyticsEvent

/**
 * Where a link came from: a tapped push (with its payload type), a plain `fartmap://` URL, "View" on the logged
 * card (the user's own just-logged fart, `10-log-fart/screens/logged-confirmation.md`), or a row of "My farts" on
 * Profile (`16-my-profile`, journey decision 1).
 */
sealed interface DeepLinkOrigin {
    data class Push(val type: AnalyticsEvent.NotificationType) : DeepLinkOrigin

    data object Link : DeepLinkOrigin

    data object LoggedCard : DeepLinkOrigin

    data object Profile : DeepLinkOrigin
}

/** `fartmap://fart/{fartId}` (Architecture.md "Deep links"); [fartId] is already validated. */
data class FartLink(val fartId: String, val origin: DeepLinkOrigin)

/**
 * Pure validation of external input (STORY-01-08-04); never throws. Any app or web page can open `fartmap://`, so the
 * id is checked before it ever reaches a document path: `^[A-Za-z0-9][A-Za-z0-9_-]{0,127}$` covers Firestore auto ids
 * and the dev seed ids, and rules out `/`, `.`/`..`, the reserved `__…__` and very long ids.
 */
object DeepLinkParser {
    const val SCHEME = "fartmap"
    const val FART_HOST = "fart"
    const val MAX_ID_LENGTH = 128

    /** Scheme and host matched ignoring case; group 1 is everything after `fart/`, validated separately. */
    private val LINK_SHAPE = Regex("^$SCHEME://$FART_HOST/(.*)$", RegexOption.IGNORE_CASE)
    private val FART_ID = Regex("^[A-Za-z0-9][A-Za-z0-9_-]{0,${MAX_ID_LENGTH - 1}}$")

    fun isValidFartId(id: String): Boolean = FART_ID.matches(id)

    fun parseUrl(url: String?): FartLink? = parse(url, DeepLinkOrigin.Link)

    /** A push tap's `link` and `notification_type` data (STORY-01-08-03 payload). */
    fun parsePush(link: String?, type: String?): FartLink? =
        parse(link, DeepLinkOrigin.Push(AnalyticsEvent.NotificationType.fromWire(type)))

    /** Why [url] was rejected, as a category only: `scheme` (not a `fartmap://fart/` link) or `id`. */
    internal fun rejectReason(url: String?): String =
        if (fartIdPart(url) == null) REASON_SCHEME else REASON_ID

    private fun parse(raw: String?, origin: DeepLinkOrigin): FartLink? {
        val id = fartIdPart(raw) ?: return null
        return if (isValidFartId(id)) FartLink(id, origin) else null
    }

    /** The unvalidated id part of a `fartmap://fart/…` link (one trailing `/` removed), or null for anything else. */
    private fun fartIdPart(raw: String?): String? =
        raw?.trim()?.let(LINK_SHAPE::matchEntire)?.groupValues?.get(1)?.removeSuffix("/")

    private const val REASON_SCHEME = "scheme"
    private const val REASON_ID = "id"
}
