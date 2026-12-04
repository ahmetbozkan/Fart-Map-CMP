package com.ahmetbozkan.fartmap.core.navigation

import com.ahmetbozkan.fartmap.core.observability.AnalyticsEvent

/** Where a link came from: a tapped push (with its payload type) or a plain `fartmap://` URL. */
sealed interface DeepLinkOrigin {
    data class Push(val type: AnalyticsEvent.NotificationType) : DeepLinkOrigin

    data object Link : DeepLinkOrigin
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
    private const val SEPARATOR = "://"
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
    private fun fartIdPart(raw: String?): String? {
        val trimmed = raw?.trim().orEmpty()
        val split = trimmed.indexOf(SEPARATOR)
        if (split < 0 || !trimmed.substring(0, split).equals(SCHEME, ignoreCase = true)) return null
        val rest = trimmed.substring(split + SEPARATOR.length)
        val slash = rest.indexOf('/')
        if (slash < 0 || !rest.substring(0, slash).equals(FART_HOST, ignoreCase = true)) return null
        return rest.substring(slash + 1).removeSuffix("/")
    }

    private const val REASON_SCHEME = "scheme"
    private const val REASON_ID = "id"
}
