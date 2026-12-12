package com.ahmetbozkan.fartmap.core.presentation.fart

import com.ahmetbozkan.fartmap.core.domain.reaction.ReactionType

/** The emoji a reaction shows as (owner-approved with the nearby carousel mockup, 2026-12-12). */
fun ReactionType.emoji(): String = when (this) {
    ReactionType.DEAD -> "😵"
    ReactionType.TOXIC -> "🤢"
    ReactionType.RIP -> "🪦"
    ReactionType.SMELLED -> "👃"
    ReactionType.LEGEND -> "👑"
}

/** The most-used reaction (ties go to the earlier type), or null when nothing was reacted. */
fun Map<ReactionType, Int>.topReaction(): ReactionType? =
    ReactionType.entries.filter { (this[it] ?: 0) > 0 }.maxByOrNull { this[it] ?: 0 }
