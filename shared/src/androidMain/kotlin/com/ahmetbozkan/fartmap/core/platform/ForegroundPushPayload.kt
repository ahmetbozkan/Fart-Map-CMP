package com.ahmetbozkan.fartmap.core.platform

import com.ahmetbozkan.fartmap.core.navigation.DeepLinkOrigin
import com.ahmetbozkan.fartmap.core.navigation.DeepLinkParser
import com.ahmetbozkan.fartmap.core.observability.AnalyticsEvent

/** What to do with a push FCM hands to the app in the foreground (STORY-01-08-07). Pure; host-tested. */
internal sealed interface ForegroundPushDecision {
    /**
     * Post it: [tag] is the fart id (the FCM tag of the same push), [extras] the tap data -04 reads. [quiet] is the
     * silent "+N more" update (fart-detail decision 13): the quiet channel, replacing the same tag without alerting.
     */
    data class Show(
        val tag: String,
        val title: String,
        val body: String,
        val extras: Map<String, String>,
        val quiet: Boolean = false,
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

    /** [channelId] is the push's Android channel; only [ReactionsNotificationChannel.QUIET_ID] makes it quiet. */
    fun decide(
        title: String?,
        body: String?,
        data: Map<String, String>,
        channelId: String? = null,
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
}
