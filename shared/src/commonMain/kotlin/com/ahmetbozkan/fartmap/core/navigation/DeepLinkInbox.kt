package com.ahmetbozkan.fartmap.core.navigation

import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.core.observability.Logger
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The latest opened link, held in memory until the main shell takes it (STORY-01-08-04). Platform shells offer raw
 * input; only validated links are kept. Koin single; no persistence (the notification is the durable copy), and it
 * survives sign-out so a link tapped while signed out opens after sign-in (eligibility is re-checked then).
 */
class DeepLinkInbox(private val logger: Logger) {
    private val _pending = MutableStateFlow<FartLink?>(null)
    val pending: StateFlow<FartLink?> = _pending.asStateFlow()

    private val _social = MutableStateFlow<SocialLink?>(null)

    /** A tapped follow push's target, held until `other-profiles`' screens take it (a newer one replaces it). */
    val social: StateFlow<SocialLink?> = _social.asStateFlow()

    fun offerUrl(url: String?) = offer(DeepLinkParser.parseUrl(url), url)

    /** A follow push's profile or Followers link is kept only with a follow type; anything else goes the fart way. */
    fun offerPush(link: String?, type: String?) {
        val social = DeepLinkParser.parseSocialPush(link, type)?.takeIf { it.type.isFollow }
        if (social != null) _social.value = social else offer(DeepLinkParser.parsePush(link, type), link)
    }

    /** Clears only if [link] is still the pending one (a newer link survives). */
    fun consume(link: FartLink) {
        _pending.compareAndSet(link, null)
    }

    /** Clears only if [link] is still the pending follow target. */
    fun consume(link: SocialLink) {
        _social.compareAndSet(link, null)
    }

    /** The platform couldn't read its input at all. Only the exception's class name is logged. */
    fun rejectUnreadable(cause: Throwable) = reject("extras", cause::class.simpleName.orEmpty())

    // Never logs the raw input or the id: only a reason category.
    private fun offer(parsed: FartLink?, raw: String?) {
        if (parsed != null) {
            _pending.value = parsed
        } else {
            reject(DeepLinkParser.rejectReason(raw))
        }
    }

    private fun reject(reason: String, exception: String? = null) {
        logger.warn(
            feature = FEATURE,
            operation = "offer",
            event = "deep_link_rejected",
            error = AppError.ValidationFailed(FEATURE),
            attributes = listOfNotNull("reason" to reason, exception?.let { "exception" to it }).toMap(),
        )
    }

    private companion object {
        const val FEATURE = "deep_link"
    }
}
