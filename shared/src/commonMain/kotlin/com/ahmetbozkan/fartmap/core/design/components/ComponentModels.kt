package com.ahmetbozkan.fartmap.core.design.components

import androidx.compose.runtime.Immutable

/** One tab in the [FartNavBar]. [icon] is a stand-in glyph until the art bible ships icons; [badge] adds a dot. */
@Immutable
data class NavItem(
    val label: String,
    val icon: String,
    val badge: Boolean = false,
    val badgeDescription: String? = null
)

/** One reaction in a [ReactionRow]: its emoji, spoken [label], server-side [count], and whether it's the user's. */
@Immutable
data class ReactionItem(val emoji: String, val label: String, val count: Int, val mine: Boolean)

@Immutable
/** A question the card grows into (display-ready text). [busy]: the answer is running (OS prompt, linking). */
data class LoggedCardQuestion(
    val emoji: String,
    val title: String,
    val body: String,
    val confirm: String,
    val dismiss: String,
    val busy: Boolean = false,
)
