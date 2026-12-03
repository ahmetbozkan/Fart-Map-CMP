package com.ahmetbozkan.fartmap.core.domain.notifications

/** Whether this install has already shown the notification soft-ask (ADR-0023: asked once). */
interface NotificationPromptMarker {
    /**
     * True exactly once per install: the first call records that the soft-ask was shown and returns true, every later
     * call returns false (`notification_permission_prompted`, device-scoped, kept by sign-out). A storage error reads
     * as false: never nag when the store is broken.
     */
    suspend fun consume(): Boolean
}
