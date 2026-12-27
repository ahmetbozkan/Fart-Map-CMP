package com.ahmetbozkan.fartmap.core.presentation.unlock

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ahmetbozkan.fartmap.core.design.PillShape
import com.ahmetbozkan.fartmap.core.design.Spacing
import com.ahmetbozkan.fartmap.core.design.components.ArtContent
import com.ahmetbozkan.fartmap.core.design.components.Avatar
import com.ahmetbozkan.fartmap.core.design.components.AvatarArt
import com.ahmetbozkan.fartmap.core.design.components.AvatarScale
import com.ahmetbozkan.fartmap.core.design.components.ButtonSize
import com.ahmetbozkan.fartmap.core.design.components.ButtonVariant
import com.ahmetbozkan.fartmap.core.design.components.FartButton
import com.ahmetbozkan.fartmap.core.design.components.LoadingState
import com.ahmetbozkan.fartmap.core.design.components.Notice
import com.ahmetbozkan.fartmap.core.design.components.Skeleton
import com.ahmetbozkan.fartmap.core.design.components.avatarArt
import com.ahmetbozkan.fartmap.core.design.components.soundGlyph
import com.ahmetbozkan.fartmap.core.design.displayCaps
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticType
import com.ahmetbozkan.fartmap.resources.Res
import com.ahmetbozkan.fartmap.resources.link_card_button
import com.ahmetbozkan.fartmap.resources.unlock_ad_failed
import com.ahmetbozkan.fartmap.resources.unlock_ad_good_for
import com.ahmetbozkan.fartmap.resources.unlock_ad_late
import com.ahmetbozkan.fartmap.resources.unlock_ad_limit
import com.ahmetbozkan.fartmap.resources.unlock_ad_limit_tomorrow
import com.ahmetbozkan.fartmap.resources.unlock_ad_none
import com.ahmetbozkan.fartmap.resources.unlock_ad_not_allowed
import com.ahmetbozkan.fartmap.resources.unlock_ad_unlocking
import com.ahmetbozkan.fartmap.resources.unlock_ad_until
import com.ahmetbozkan.fartmap.resources.unlock_ad_until_tomorrow
import com.ahmetbozkan.fartmap.resources.unlock_all_access
import com.ahmetbozkan.fartmap.resources.unlock_already_bought
import com.ahmetbozkan.fartmap.resources.unlock_can_close
import com.ahmetbozkan.fartmap.resources.unlock_close
import com.ahmetbozkan.fartmap.resources.unlock_done
import com.ahmetbozkan.fartmap.resources.unlock_hear_it
import com.ahmetbozkan.fartmap.resources.unlock_included
import com.ahmetbozkan.fartmap.resources.unlock_keep
import com.ahmetbozkan.fartmap.resources.unlock_keep_price
import com.ahmetbozkan.fartmap.resources.unlock_kind_avatar
import com.ahmetbozkan.fartmap.resources.unlock_kind_pack
import com.ahmetbozkan.fartmap.resources.unlock_kind_sound
import com.ahmetbozkan.fartmap.resources.unlock_link_conflict
import com.ahmetbozkan.fartmap.resources.unlock_link_failed
import com.ahmetbozkan.fartmap.resources.unlock_link_line
import com.ahmetbozkan.fartmap.resources.unlock_log_with_it
import com.ahmetbozkan.fartmap.resources.unlock_missing_body
import com.ahmetbozkan.fartmap.resources.unlock_missing_title
import com.ahmetbozkan.fartmap.resources.unlock_no_price
import com.ahmetbozkan.fartmap.resources.unlock_not_now
import com.ahmetbozkan.fartmap.resources.unlock_offline
import com.ahmetbozkan.fartmap.resources.unlock_owned
import com.ahmetbozkan.fartmap.resources.unlock_pack_buy
import com.ahmetbozkan.fartmap.resources.unlock_pack_buy_price
import com.ahmetbozkan.fartmap.resources.unlock_pack_owned
import com.ahmetbozkan.fartmap.resources.unlock_payment_pending
import com.ahmetbozkan.fartmap.resources.unlock_purchase_failed
import com.ahmetbozkan.fartmap.resources.unlock_purchase_late
import com.ahmetbozkan.fartmap.resources.unlock_purchase_unlocking
import com.ahmetbozkan.fartmap.resources.unlock_restore
import com.ahmetbozkan.fartmap.resources.unlock_restore_failed
import com.ahmetbozkan.fartmap.resources.unlock_restore_here
import com.ahmetbozkan.fartmap.resources.unlock_restore_late
import com.ahmetbozkan.fartmap.resources.unlock_restore_moves
import com.ahmetbozkan.fartmap.resources.unlock_restoring
import com.ahmetbozkan.fartmap.resources.unlock_success
import com.ahmetbozkan.fartmap.resources.unlock_watch_ad
import com.ahmetbozkan.fartmap.resources.unlock_wear_failed
import com.ahmetbozkan.fartmap.resources.unlock_wear_it
import com.ahmetbozkan.fartmap.resources.unlock_worn
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

private val OutlineWidth = 1.dp
private val EntryArtSize = 40.dp
internal const val PACK_GLYPH = "🎁" // strings-ok: a decorative glyph, not text

/** The sheet body, stateless (also used by the previews, which can't host a modal window). */
@Composable
fun UnlockSheetContent(
    state: UnlockSheetState,
    onAction: (UnlockSheetAction) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Spacing.sheetPadding)
            .padding(bottom = Spacing.xl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        val preview = state.preview
        when {
            state.step == UnlockStep.Missing -> Missing(onClose)
            // The catalog may never arrive (a failing read is retried silently), so loading always offers a way out.
            preview == null -> {
                LoadingState(modifier = Modifier.fillMaxWidth())
                WideButton(stringResource(Res.string.unlock_close), onClose, ButtonVariant.Text)
            }
            else -> {
                TargetPreview(state, preview, onHear = { onAction(UnlockSheetAction.PreviewSound) })
                // Always composed, so a screen reader announces what changes inside it.
                Column(
                    modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(Spacing.sm),
                ) { StepMessage(state, preview) }
                StepButtons(state, preview, onAction, onClose)
            }
        }
    }
}

@Composable
private fun TargetPreview(state: UnlockSheetState, preview: UnlockPreview, onHear: () -> Unit) = Column(
    modifier = Modifier.fillMaxWidth(),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(Spacing.md),
) {
    val art = when (preview.itemType) {
        CosmeticType.AVATAR -> avatarArt(preview.id)
        CosmeticType.SOUND -> AvatarArt.Glyph(soundGlyph(preview.id))
        null -> AvatarArt.Glyph(PACK_GLYPH)
    }
    // Decorative: the kind and the name are read right after it.
    Avatar(
        content = art,
        size = AvatarScale.Large,
        selected = state.step is UnlockStep.Unlocked,
        modifier = Modifier.clearAndSetSemantics { },
    )
    Text(
        text = stringResource(
            when (preview.itemType) {
                CosmeticType.AVATAR -> Res.string.unlock_kind_avatar
                CosmeticType.SOUND -> Res.string.unlock_kind_sound
                null -> Res.string.unlock_kind_pack
            },
        ).displayCaps(),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Text(
        text = preview.name.displayCaps(),
        style = MaterialTheme.typography.headlineSmall,
        textAlign = TextAlign.Center,
        modifier = Modifier.semantics { heading() },
    )
    // An ad's unlock in the Store still sells the item, so it keeps what helps to decide.
    val done = state.step is UnlockStep.Unlocked && !state.sellsAfterAd()
    if (!done) TargetDetails(preview, onHear)
}

@Composable
private fun ColumnScope.TargetDetails(preview: UnlockPreview, onHear: () -> Unit) {
    preview.description?.let {
        Text(text = it, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
    }
    if (preview.items.isNotEmpty()) PackContents(preview.items)
    if (preview.itemType == CosmeticType.SOUND) {
        FartButton(
            text = stringResource(Res.string.unlock_hear_it),
            onClick = onHear,
            variant = ButtonVariant.Tonal,
            size = ButtonSize.Small,
            leading = "▶", // strings-ok: a decorative glyph, not text
        )
    }
}

@Composable
private fun PackContents(items: List<PackEntry>) = Column(modifier = Modifier.fillMaxWidth()) {
    items.forEachIndexed { index, entry ->
        if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = Spacing.minTouchTarget)
                .semantics(mergeDescendants = true) { },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            PackEntryArt(entry)
            Text(text = entry.name, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
            if (entry.isOwned) UsableBadge(entry.isIncluded)
        }
    }
}

/** A pack item's art in a fixed slot, so the names line up. Decorative: the name is read right after it. */
@Composable
internal fun PackEntryArt(entry: PackEntry) = Box(
    modifier = Modifier.size(EntryArtSize).clearAndSetSemantics { },
    contentAlignment = Alignment.Center,
) {
    ArtContent(
        art = if (entry.type == CosmeticType.AVATAR) avatarArt(entry.id) else AvatarArt.Glyph(soundGlyph(entry.id)),
        pictureSize = EntryArtSize,
        glyphSize = MaterialTheme.typography.titleLarge.fontSize,
    )
}

@Composable
private fun UsableBadge(isIncluded: Boolean) {
    val color = MaterialTheme.colorScheme.primary
    Text(
        text = stringResource(if (isIncluded) Res.string.unlock_included else Res.string.unlock_owned),
        style = MaterialTheme.typography.labelSmall,
        color = color,
        modifier = Modifier
            .border(OutlineWidth, color, PillShape)
            .padding(horizontal = Spacing.sm, vertical = Spacing.xxs),
    )
}

private fun UnlockSheetState.sellsAfterAd() =
    host == UnlockHost.STORE && (step as? UnlockStep.Unlocked)?.path == UnlockPath.AD

// What the step says.

@Composable
internal fun ColumnScope.StepMessage(state: UnlockSheetState, preview: UnlockPreview) {
    when (val step = state.step) {
        is UnlockStep.Unlocked -> UnlockedMessage(state, step)
        is UnlockStep.Unlocking -> UnlockingMessage(step.path)
        is UnlockStep.Late -> if (step.path == UnlockPath.BUY) {
            Notice(stringResource(Res.string.unlock_purchase_late))
            Line(stringResource(Res.string.unlock_restore_moves))
        } else {
            Notice(stringResource(Res.string.unlock_ad_late))
        }
        UnlockStep.Restoring -> Waiting(stringResource(Res.string.unlock_restoring))
        UnlockStep.RestoreLate -> Notice(stringResource(Res.string.unlock_restore_late))
        UnlockStep.PaymentPending -> Notice(stringResource(Res.string.unlock_payment_pending))
        UnlockStep.AlreadyOwned -> Notice(stringResource(Res.string.unlock_already_bought))
        UnlockStep.Choosing, is UnlockStep.Busy -> {
            val owned = preview.ownedCount
            if (owned > 0) {
                Line(pluralStringResource(Res.plurals.unlock_pack_owned, preview.items.size, owned, preview.items.size))
            }
        }
        UnlockStep.Usable, UnlockStep.Loading, UnlockStep.Missing -> Unit
    }
    state.note?.let { Notice(it.text()) }
    if (state.step == UnlockStep.Choosing) LimitsMessage(state)
}

/** Why Buy or the ad isn't offered right now. */
@Composable
private fun ColumnScope.LimitsMessage(state: UnlockSheetState) {
    // The starter offer says it under its buttons, in its own words.
    if (state.host == UnlockHost.STARTER) return
    if (state.isOffline) {
        Line(stringResource(Res.string.unlock_offline))
        return
    }
    if (state.buy == BuyOption.Unavailable) Line(stringResource(Res.string.unlock_no_price))
    (state.ad as? AdOption.LimitReached)?.let { Line(it.text()) }
}

@Composable
private fun ColumnScope.UnlockedMessage(state: UnlockSheetState, step: UnlockStep.Unlocked) {
    val bought = step.path == UnlockPath.BUY
    Text(
        text = stringResource(if (bought) Res.string.unlock_success else Res.string.unlock_ad_good_for),
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.primary,
        textAlign = TextAlign.Center,
    )
    step.until?.let {
        val pattern = if (it.isTomorrow) Res.string.unlock_ad_until_tomorrow else Res.string.unlock_ad_until
        Line(stringResource(pattern, it.text))
    }
    if (state.sellsAfterAd() && state.isOffline) Line(stringResource(Res.string.unlock_offline))
    if (bought && state.isGuest) Line(stringResource(Res.string.unlock_link_line))
}

@Composable
private fun ColumnScope.UnlockingMessage(path: UnlockPath) {
    val text = if (path == UnlockPath.BUY) Res.string.unlock_purchase_unlocking else Res.string.unlock_ad_unlocking
    Waiting(stringResource(text))
    Line(stringResource(Res.string.unlock_can_close))
}

@Composable
private fun Waiting(text: String) =
    Row(
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.heightIn(min = Spacing.minTouchTarget),
    ) {
        CircularProgressIndicator(strokeWidth = Spacing.xxs, modifier = Modifier.size(Spacing.xxl))
        Text(text = text, style = MaterialTheme.typography.titleMedium)
    }

@Composable
private fun AdOption.LimitReached.text(): String {
    val pattern = if (next.isTomorrow) Res.plurals.unlock_ad_limit_tomorrow else Res.plurals.unlock_ad_limit
    return pluralStringResource(pattern, cap, cap, next.text)
}

@Composable
internal fun UnlockNote.text(): String = stringResource(
    when (this) {
        UnlockNote.PURCHASE_FAILED -> Res.string.unlock_purchase_failed
        UnlockNote.AD_FAILED -> Res.string.unlock_ad_failed
        UnlockNote.NO_AD -> Res.string.unlock_ad_none
        UnlockNote.ADS_NOT_ALLOWED -> Res.string.unlock_ad_not_allowed
        UnlockNote.RESTORE_FAILED -> Res.string.unlock_restore_failed
        UnlockNote.LINK_FAILED -> Res.string.unlock_link_failed
        UnlockNote.LINK_CONFLICT -> Res.string.unlock_link_conflict
        UnlockNote.WEAR_FAILED -> Res.string.unlock_wear_failed
    },
)

@Composable
internal fun Line(text: String) = Text(
    text = text,
    style = MaterialTheme.typography.bodyMedium,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    textAlign = TextAlign.Center,
)

// What the step offers.

@Composable
internal fun ColumnScope.StepButtons(
    state: UnlockSheetState,
    preview: UnlockPreview,
    onAction: (UnlockSheetAction) -> Unit,
    onClose: () -> Unit,
) {
    when (val step = state.step) {
        UnlockStep.Choosing, is UnlockStep.Busy -> Options(state, preview, onAction)
        is UnlockStep.Unlocked -> UnlockedButtons(state, step.path, preview, onAction)
        UnlockStep.Usable -> if (preview.itemType == null) {
            WideButton(stringResource(Res.string.unlock_close), onClose, ButtonVariant.Secondary)
        } else {
            ItemActions(state, preview.itemType, onAction)
        }
        is UnlockStep.Late -> LateButtons(state, canRestore = step.path == UnlockPath.BUY, onAction, onClose)
        UnlockStep.RestoreLate -> LateButtons(state, canRestore = true, onAction, onClose)
        UnlockStep.PaymentPending ->
            WideButton(stringResource(Res.string.unlock_close), onClose, ButtonVariant.Secondary)
        UnlockStep.AlreadyOwned -> {
            WideButton(
                text = stringResource(Res.string.unlock_restore_here),
                onClick = { onAction(UnlockSheetAction.Restore) },
                loading = state.isRestoring,
            )
            WideButton(
                text = stringResource(Res.string.unlock_not_now),
                onClick = { onAction(UnlockSheetAction.DeclineRestore) },
                variant = ButtonVariant.Text,
                enabled = !state.isRestoring,
            )
        }
        is UnlockStep.Unlocking, UnlockStep.Restoring, UnlockStep.Loading, UnlockStep.Missing -> Unit
    }
}

@Composable
private fun ColumnScope.LateButtons(
    state: UnlockSheetState,
    canRestore: Boolean,
    onAction: (UnlockSheetAction) -> Unit,
    onClose: () -> Unit,
) {
    if (canRestore) {
        WideButton(
            text = stringResource(Res.string.unlock_restore),
            onClick = { onAction(UnlockSheetAction.Restore) },
            variant = ButtonVariant.Secondary,
            loading = state.isRestoring,
        )
    }
    WideButton(stringResource(Res.string.unlock_close), onClose, ButtonVariant.Text)
}

/** The Store always has a next step; elsewhere only a guest who bought does, the rest return by themselves. */
@Composable
private fun ColumnScope.UnlockedButtons(
    state: UnlockSheetState,
    path: UnlockPath,
    preview: UnlockPreview,
    onAction: (UnlockSheetAction) -> Unit,
) {
    val bought = path == UnlockPath.BUY
    when {
        state.host == UnlockHost.STORE && bought -> StoreActions(state, preview, onAction)
        state.host == UnlockHost.STORE -> {
            WideButton(stringResource(Res.string.unlock_log_with_it), { onAction(UnlockSheetAction.LogWithIt) })
            val price = (state.buy as? BuyOption.Price)?.text ?: return
            WideButton(
                text = stringResource(Res.string.unlock_keep_price, price),
                onClick = { onAction(UnlockSheetAction.Buy) },
                variant = ButtonVariant.Secondary,
                enabled = !state.isOffline,
            )
        }
        bought && state.isGuest -> {
            WideButton(
                text = stringResource(Res.string.unlock_done),
                onClick = { onAction(UnlockSheetAction.Done) },
                enabled = !state.isLinking,
            )
            LinkButton(state, onAction, ButtonVariant.Secondary)
        }
    }
}

/** Buy leads, the ad is second (decision 1), all-access is the quiet last line. While one runs, the others are off. */
@Composable
private fun ColumnScope.Options(
    state: UnlockSheetState,
    preview: UnlockPreview,
    onAction: (UnlockSheetAction) -> Unit,
) {
    val busy = (state.step as? UnlockStep.Busy)?.path
    val pack = preview.itemType == null
    val price = (state.buy as? BuyOption.Price)?.text
    when {
        price != null || (state.isOffline && state.buy == BuyOption.Loading) -> WideButton(
            text = when {
                price == null -> stringResource(if (pack) Res.string.unlock_pack_buy else Res.string.unlock_keep)
                pack -> stringResource(Res.string.unlock_pack_buy_price, price)
                else -> stringResource(Res.string.unlock_keep_price, price)
            },
            onClick = { onAction(UnlockSheetAction.Buy) },
            enabled = !state.isOffline && busy != UnlockPath.AD,
            loading = busy == UnlockPath.BUY,
        )
        state.buy == BuyOption.Loading ->
            Skeleton(modifier = Modifier.fillMaxWidth().heightIn(min = Spacing.minTouchTarget))
    }
    if (state.ad == AdOption.Available) {
        WideButton(
            text = stringResource(Res.string.unlock_watch_ad),
            onClick = { onAction(UnlockSheetAction.WatchAd) },
            variant = ButtonVariant.Secondary,
            enabled = !state.isOffline && busy != UnlockPath.BUY,
            loading = busy == UnlockPath.AD,
        )
    }
    state.allAccessPrice?.takeIf { !state.isOffline }?.let {
        WideButton(
            text = stringResource(Res.string.unlock_all_access, it),
            onClick = { onAction(UnlockSheetAction.OpenPaywall) },
            variant = ButtonVariant.Text,
            enabled = busy == null,
        )
    }
}

/** After buying from the Store: wear or log an item; a pack is just done. A guest also gets the link button. */
@Composable
private fun ColumnScope.StoreActions(
    state: UnlockSheetState,
    preview: UnlockPreview,
    onAction: (UnlockSheetAction) -> Unit,
) {
    if (preview.itemType != null) {
        ItemActions(state, preview.itemType, onAction)
    } else {
        WideButton(stringResource(Res.string.unlock_done), { onAction(UnlockSheetAction.Done) })
    }
    if (state.isGuest) LinkButton(state, onAction, ButtonVariant.Text)
}

/** What a usable item is for: an avatar is worn first, a sound is logged with. */
@Composable
private fun ColumnScope.ItemActions(
    state: UnlockSheetState,
    type: CosmeticType,
    onAction: (UnlockSheetAction) -> Unit,
) {
    if (type == CosmeticType.AVATAR) {
        WideButton(
            text = stringResource(if (state.isWorn) Res.string.unlock_worn else Res.string.unlock_wear_it),
            onClick = { onAction(UnlockSheetAction.WearIt) },
            enabled = !state.isWorn,
        )
    }
    WideButton(
        text = stringResource(Res.string.unlock_log_with_it),
        onClick = { onAction(UnlockSheetAction.LogWithIt) },
        variant = if (type == CosmeticType.AVATAR) ButtonVariant.Secondary else ButtonVariant.Primary,
    )
}

@Composable
internal fun LinkButton(state: UnlockSheetState, onAction: (UnlockSheetAction) -> Unit, variant: ButtonVariant) =
    WideButton(
        text = stringResource(Res.string.link_card_button),
        onClick = { onAction(UnlockSheetAction.LinkAccount) },
        variant = variant,
        loading = state.isLinking,
    )

@Composable
internal fun WideButton(
    text: String,
    onClick: () -> Unit,
    variant: ButtonVariant = ButtonVariant.Primary,
    enabled: Boolean = true,
    loading: Boolean = false,
) = FartButton(
    text = text,
    onClick = onClick,
    modifier = Modifier.fillMaxWidth(),
    variant = variant,
    enabled = enabled,
    loading = loading,
)

@Composable
internal fun ColumnScope.Missing(onClose: () -> Unit) {
    Text(
        text = stringResource(Res.string.unlock_missing_title).displayCaps(),
        style = MaterialTheme.typography.headlineSmall,
        textAlign = TextAlign.Center,
        modifier = Modifier.semantics { heading() },
    )
    Text(
        text = stringResource(Res.string.unlock_missing_body),
        style = MaterialTheme.typography.bodyLarge,
        textAlign = TextAlign.Center,
    )
    WideButton(stringResource(Res.string.unlock_close), onClose, ButtonVariant.Secondary)
}
