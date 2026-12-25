package com.ahmetbozkan.fartmap.core.presentation.fart

import com.ahmetbozkan.fartmap.core.domain.reaction.ReactionType

/** What the sheet's buttons do; the host wires them to the reactions, safety and delete flows. */
@Suppress("LongParameterList") // one handler per sheet control, all defaulted
data class FartSheetActions(
    val onReaction: (ReactionType) -> Unit = {},
    val onReport: () -> Unit = {},
    val onBlock: () -> Unit = {},
    val onDelete: () -> Unit = {},
    val onPlaySound: () -> Unit = {},
    /** true: to full height ("Open full fart", the grab bar); false: back to the half-height preview. */
    val onSetExpanded: (Boolean) -> Unit = {},
    /** The sound card's "In the Store ›" tag: opens the Store at this sound (store decision 6). */
    val onOpenStore: () -> Unit = {},
    /**
     * The author row: opens their profile (other-profiles screen decision 12). Null where the host offers no profile
     * (the Feed until its epic); the row is never tappable on an official marker or the viewer's own fart.
     */
    val onOpenAuthor: (() -> Unit)? = null,
    /** [Share] opens the share preview (share-fart decision 1): set only for your own fart that isn't hidden. */
    val onShare: (() -> Unit)? = null,
    /** "Ask us to look": only on your own fart hidden after reports, and only where there is an address to write to. */
    val appeal: FartAppeal? = null,
)
