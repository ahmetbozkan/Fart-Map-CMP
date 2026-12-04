package com.ahmetbozkan.fartmap.core.domain.notifications

/** The OS notification permission, as far as asking for it is concerned. */
enum class NotificationPermission {
    /** Notifications are allowed: Android 13+ granted, Android 12 or lower switched on, iOS authorized or similar. */
    GRANTED,

    /** The OS prompt can be shown: Android 13+ not granted, iOS not determined. */
    ASKABLE,

    /** No prompt to show: Android 12 or lower switched off, iOS denied. */
    BLOCKED,
}
