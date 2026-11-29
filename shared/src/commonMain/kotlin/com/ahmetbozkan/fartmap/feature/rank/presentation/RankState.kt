package com.ahmetbozkan.fartmap.feature.rank.presentation

import com.ahmetbozkan.fartmap.core.domain.profile.UserStats
import com.ahmetbozkan.fartmap.core.observability.AppError

/**
 * Rank tab, Phase 1 (STORY-01-07-04, `RankTabScreen.md`): the user's own server-kept counters, the leaderboard
 * teaser and, for guests, the link card. [stats] is set in [RankPhase.EMPTY] and [RankPhase.LOADED]. [canLink] is
 * true only for an Active anonymous session; [linking] is true while a link runs.
 */
data class RankState(
    val phase: RankPhase = RankPhase.LOADING,
    val stats: UserStats? = null,
    val canLink: Boolean = false,
    val linking: Boolean = false,
)

enum class RankPhase { LOADING, EMPTY, LOADED, ERROR }

sealed interface RankAction {
    data object Retry : RankAction

    data object LinkGoogle : RankAction
}

sealed interface RankEvent {
    data object Linked : RankEvent

    /** The Google account already belongs to another Fart Map account; the guest session stays. */
    data object LinkConflict : RankEvent

    data class ShowMessage(val error: AppError) : RankEvent
}
