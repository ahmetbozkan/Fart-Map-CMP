package com.ahmetbozkan.fartmap.core.presentation.unlock

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ahmetbozkan.fartmap.core.design.PillShape
import com.ahmetbozkan.fartmap.core.design.Spacing
import com.ahmetbozkan.fartmap.core.design.components.Avatar
import com.ahmetbozkan.fartmap.core.design.components.AvatarScale
import com.ahmetbozkan.fartmap.core.design.components.ButtonSize
import com.ahmetbozkan.fartmap.core.design.components.ButtonVariant
import com.ahmetbozkan.fartmap.core.design.components.FartButton
import com.ahmetbozkan.fartmap.core.design.components.LoadingState
import com.ahmetbozkan.fartmap.core.design.components.Notice
import com.ahmetbozkan.fartmap.core.design.components.Skeleton
import com.ahmetbozkan.fartmap.core.design.components.avatarGlyph
import com.ahmetbozkan.fartmap.core.design.components.soundGlyph
import com.ahmetbozkan.fartmap.core.design.displayCaps
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticType
import com.ahmetbozkan.fartmap.resources.Res
import com.ahmetbozkan.fartmap.resources.paywall_save
import com.ahmetbozkan.fartmap.resources.starter_always
import com.ahmetbozkan.fartmap.resources.starter_buy
import com.ahmetbozkan.fartmap.resources.starter_kind
import com.ahmetbozkan.fartmap.resources.starter_no_thanks
import com.ahmetbozkan.fartmap.resources.starter_offline
import com.ahmetbozkan.fartmap.resources.starter_success
import com.ahmetbozkan.fartmap.resources.starter_success_sounds
import com.ahmetbozkan.fartmap.resources.starter_wear
import com.ahmetbozkan.fartmap.resources.store_hear
import com.ahmetbozkan.fartmap.resources.unlock_close
import com.ahmetbozkan.fartmap.resources.unlock_done
import com.ahmetbozkan.fartmap.resources.unlock_hear_it
import com.ahmetbozkan.fartmap.resources.unlock_kind_avatar
import com.ahmetbozkan.fartmap.resources.unlock_kind_sound
import com.ahmetbozkan.fartmap.resources.unlock_link_line
import com.ahmetbozkan.fartmap.resources.unlock_no_price
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The starter pack sheet's body (`20-store/screens/starter-pack.md`), stateless. It has its own offer and thank-you; the
 * waiting and problem steps are the unlock sheet's.
 */
@Composable
internal fun StarterPackContent(
    state: UnlockSheetState,
    onAction: (UnlockSheetAction) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) = Column(
    modifier = modifier
        .fillMaxWidth()
        .verticalScroll(rememberScrollState())
        .padding(horizontal = Spacing.sheetPadding)
        .padding(bottom = Spacing.xl),
    horizontalAlignment = Alignment.CenterHorizontally,
    verticalArrangement = Arrangement.spacedBy(Spacing.md),
) {
    val preview = state.preview
    val isOffer = state.step == UnlockStep.Choosing || state.step is UnlockStep.Busy
    if (state.step == UnlockStep.Missing) {
        Missing(onClose)
        return@Column
    }
    if (preview == null) {
        LoadingState(modifier = Modifier.fillMaxWidth())
        WideButton(stringResource(Res.string.unlock_close), onClose, ButtonVariant.Text)
        return@Column
    }
    val isBought = state.step is UnlockStep.Unlocked
    PackAvatar(preview, isBought)
    if (isOffer) Offer(state, preview, onAction) else if (!isBought) Title(preview.name)
    // Always composed, so a screen reader announces what changes inside it.
    Column(
        modifier = Modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.sm),
    ) {
        if (isBought) BoughtMessage(state) else StepMessage(state, preview)
    }
    when {
        isOffer -> OfferButtons(state, onAction, onClose)
        isBought -> BoughtButtons(state, preview, onAction)
        else -> StepButtons(state, preview, onAction, onClose)
    }
}

@Composable
private fun PackAvatar(preview: UnlockPreview, isBought: Boolean) =
    // Decorative: the name is read right after it.
    Avatar(
        content = preview.packAvatar?.let { avatarGlyph(it.id) } ?: PACK_GLYPH,
        size = AvatarScale.Large,
        selected = isBought,
        modifier = Modifier.clearAndSetSemantics { },
    )

@Composable
private fun ColumnScope.BoughtMessage(state: UnlockSheetState) {
    Text(
        text = stringResource(Res.string.starter_success).displayCaps(),
        style = MaterialTheme.typography.headlineSmall,
        color = MaterialTheme.colorScheme.primary,
        textAlign = TextAlign.Center,
        modifier = Modifier.semantics { heading() },
    )
    Line(stringResource(Res.string.starter_success_sounds))
    if (state.isGuest) Line(stringResource(Res.string.unlock_link_line))
    state.note?.let { Notice(it.text()) }
}

@Composable
private fun Title(name: String) = Text(
    text = name.displayCaps(),
    style = MaterialTheme.typography.headlineSmall,
    textAlign = TextAlign.Center,
    modifier = Modifier.semantics { heading() },
)

@Composable
private fun ColumnScope.Offer(
    state: UnlockSheetState,
    preview: UnlockPreview,
    onAction: (UnlockSheetAction) -> Unit,
) {
    Text(
        text = pluralStringResource(Res.plurals.starter_kind, preview.items.size, preview.items.size).displayCaps(),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Title(preview.name)
    state.savingPercent?.let { SavingBadge(it) }
    preview.description?.let {
        Text(text = it, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
    }
    Column(modifier = Modifier.fillMaxWidth()) {
        preview.items.forEachIndexed { index, entry ->
            if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            ItemRow(entry, onHear = { onAction(UnlockSheetAction.PreviewPackSound(entry.id)) })
        }
    }
}

@Composable
private fun SavingBadge(percent: Int) {
    val color = MaterialTheme.colorScheme.primary
    Text(
        text = stringResource(Res.string.paywall_save, percent),
        style = MaterialTheme.typography.labelMedium,
        color = color,
        modifier = Modifier
            .border(1.dp, color, PillShape)
            .padding(horizontal = Spacing.sm, vertical = Spacing.xxs),
    )
}

@Composable
private fun ItemRow(entry: PackEntry, onHear: () -> Unit) {
    val isSound = entry.type == CosmeticType.SOUND
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = Spacing.minTouchTarget).padding(vertical = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Text(
            text = if (isSound) soundGlyph(entry.id) else avatarGlyph(entry.id),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.clearAndSetSemantics { },
        )
        Column(modifier = Modifier.weight(1f).semantics(mergeDescendants = true) { }) {
            Text(text = entry.name, style = MaterialTheme.typography.titleSmall)
            Text(
                text = stringResource(if (isSound) Res.string.unlock_kind_sound else Res.string.unlock_kind_avatar),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (isSound) {
            val hear = stringResource(Res.string.store_hear, entry.name)
            FartButton(
                text = stringResource(Res.string.unlock_hear_it),
                onClick = onHear,
                variant = ButtonVariant.Tonal,
                size = ButtonSize.Small,
                leading = "▶", // strings-ok: a decorative glyph, not text
                modifier = Modifier.semantics { contentDescription = hear },
            )
        }
    }
}

@Composable
private fun ColumnScope.OfferButtons(
    state: UnlockSheetState,
    onAction: (UnlockSheetAction) -> Unit,
    onClose: () -> Unit,
) {
    val isBusy = state.step is UnlockStep.Busy
    when (val buy = state.buy) {
        is BuyOption.Price -> WideButton(
            text = stringResource(Res.string.starter_buy, buy.text),
            onClick = { onAction(UnlockSheetAction.Buy) },
            enabled = !state.isOffline,
            loading = isBusy,
        )
        BuyOption.Loading -> if (!state.isOffline) {
            Skeleton(modifier = Modifier.fillMaxWidth().heightIn(min = Spacing.minTouchTarget))
        }
        BuyOption.Unavailable -> Line(stringResource(Res.string.unlock_no_price))
    }
    WideButton(stringResource(Res.string.starter_no_thanks), onClose, ButtonVariant.Text, enabled = !isBusy)
    Line(stringResource(if (state.isOffline) Res.string.starter_offline else Res.string.starter_always))
}

/** Wearing the avatar leads and closes the sheet; linking keeps it open, so a guest can do both (decision 3). */
@Composable
private fun ColumnScope.BoughtButtons(
    state: UnlockSheetState,
    preview: UnlockPreview,
    onAction: (UnlockSheetAction) -> Unit,
) {
    val avatar = preview.packAvatar
    if (avatar != null) {
        WideButton(
            text = stringResource(Res.string.starter_wear, avatar.name),
            onClick = { onAction(UnlockSheetAction.WearIt) },
            enabled = !state.isLinking,
        )
    }
    if (state.isGuest) LinkButton(state, onAction, ButtonVariant.Secondary)
    WideButton(
        text = stringResource(Res.string.unlock_done),
        onClick = { onAction(UnlockSheetAction.Done) },
        variant = if (state.isGuest) ButtonVariant.Text else ButtonVariant.Secondary,
        enabled = !state.isLinking,
    )
}
