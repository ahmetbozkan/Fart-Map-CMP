package com.ahmetbozkan.fartmap.core.presentation.fart

import com.ahmetbozkan.fartmap.core.domain.reaction.ReactionType

/** What the sheet's buttons do; the host wires them to the reactions, safety and delete flows. */
@Suppress("LongParameterList") // one handler per sheet control, all defaulted
class FartSheetActions(
    val onReaction: (ReactionType) -> Unit = {},
    val onReport: () -> Unit = {},
    val onBlock: () -> Unit = {},
    val onDelete: () -> Unit = {},
    val onPlaySound: () -> Unit = {},
    /** true: to full height ("Open full fart", the grab bar); false: back to the half-height preview. */
    val onSetExpanded: (Boolean) -> Unit = {},
    /** The sound card's "In the Store ›" tag: opens the Store tab (fart-detail decision 7). */
    val onOpenStore: () -> Unit = {},
)
