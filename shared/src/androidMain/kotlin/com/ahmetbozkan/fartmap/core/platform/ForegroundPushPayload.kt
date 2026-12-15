package com.ahmetbozkan.fartmap.core.platform

import com.ahmetbozkan.fartmap.core.navigation.DeepLinkOrigin
import com.ahmetbozkan.fartmap.core.navigation.DeepLinkParser
import com.ahmetbozkan.fartmap.core.navigation.SocialLink
import com.ahmetbozkan.fartmap.core.observability.AnalyticsEvent

/** What to do with a push FCM hands to the app in the foreground (STORY-01-08-07). Pure; host-tested. */
internal sealed interface ForegroundPushDecision {
    /**
     * Post it: [tag] is the FCM tag of the same push (the fart id for a reaction, the server's slot for a follow push),
     * [extras] the tap data -04 reads. [quiet] is the silent update ("+N more", "and N others"): the quiet channel,
     * replacing the same tag without alerting. [follow] picks the `follows` channels over `reactions`.
     */
    data class Show(
        val tag: String,
        val title: String,
        val body: String,
        val extras: Map<String, String>,
        val quiet: Boolean = false,
        val follow: Boolean = false,
    ) : ForegroundPushDecision

    /** Don't post it; [reason] is a category only (never the payload). */
    data class Drop(val reason: String) : ForegroundPushDecision
}

internal object ForegroundPushPayload {
    const val KEY_TYPE = "notification_type"
    const val KEY_FART_ID = "fart_id"
    const val KEY_LINK = "link"
    const val REASON_LINK = "link"
    const val REASON_TYPE = "type"
    const val REASON_FART_ID = "fart_id"
    const val REASON_CONTENT = "content"

    /** The server's follow slots are short hashes; anything else falls back to one tag per type. */
    private val SAFE_TAG = Regex("^[A-Za-z0-9:_-]{1,64}$")

    /**
     * [channelId] is the push's Android channel; only a `_quiet` channel makes it quiet. [tag] is the push's FCM tag,
     * used for follow pushes only (a reaction's tag is its fart id).
     */
    fun decide(
        title: String?,
        body: String?,
        data: Map<String, String>,
        channelId: String? = null,
        tag: String? = null,
    ): ForegroundPushDecision {
        val social = DeepLinkParser.parseSocialPush(data[KEY_LINK], data[KEY_TYPE])
        return if (social != null) {
            decideFollow(title, body, social, channelId, tag)
        } else {
            decideReaction(title, body, data, channelId)
        }
    }

    private fun decideReaction(
        title: String?,
        body: String?,
        data: Map<String, String>,
        channelId: String?,
    ): ForegroundPushDecision {
        val link = DeepLinkParser.parsePush(data[KEY_LINK], data[KEY_TYPE])
            ?: return ForegroundPushDecision.Drop(REASON_LINK)
        val type = (link.origin as? DeepLinkOrigin.Push)?.type
        val claimedId = data[KEY_FART_ID]
        return when {
            type != AnalyticsEvent.NotificationType.REACTION -> ForegroundPushDecision.Drop(REASON_TYPE)
            claimedId != null && claimedId != link.fartId -> ForegroundPushDecision.Drop(REASON_FART_ID)
            title.isNullOrBlank() || body.isNullOrBlank() -> ForegroundPushDecision.Drop(REASON_CONTENT)
            else -> ForegroundPushDecision.Show(
                tag = link.fartId,
                title = title,
                body = body,
                extras = mapOf(
                    KEY_TYPE to type.wireName,
                    KEY_FART_ID to link.fartId,
                    KEY_LINK to "${DeepLinkParser.SCHEME}://${DeepLinkParser.FART_HOST}/${link.fartId}",
                ),
                quiet = channelId == ReactionsNotificationChannel.QUIET_ID,
            )
        }
    }

    private fun decideFollow(
        title: String?,
        body: String?,
        link: SocialLink,
        channelId: String?,
        tag: String?,
    ): ForegroundPushDecision {
        return when {
            !link.type.isFollow -> ForegroundPushDecision.Drop(REASON_TYPE)
            title.isNullOrBlank() || body.isNullOrBlank() -> ForegroundPushDecision.Drop(REASON_CONTENT)
            else -> ForegroundPushDecision.Show(
                tag = tag?.takeIf(SAFE_TAG::matches) ?: "follow:${link.type.wireName}",
                title = title,
                body = body,
                extras = mapOf(KEY_TYPE to link.type.wireName, KEY_LINK to link.canonical()),
                quiet = channelId == FollowsNotificationChannel.QUIET_ID,
                follow = true,
            )
        }
    }

    private fun SocialLink.canonical(): String = when (this) {
        is SocialLink.User -> "${DeepLinkParser.SCHEME}://${DeepLinkParser.USER_HOST}/$uid"
        is SocialLink.Followers -> "${DeepLinkParser.SCHEME}://${DeepLinkParser.FOLLOWERS_HOST}"
    }
}
