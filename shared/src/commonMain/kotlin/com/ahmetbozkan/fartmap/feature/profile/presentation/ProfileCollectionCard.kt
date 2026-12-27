package com.ahmetbozkan.fartmap.feature.profile.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.ahmetbozkan.fartmap.core.design.FartMapTheme
import com.ahmetbozkan.fartmap.core.design.NumericFamily
import com.ahmetbozkan.fartmap.core.design.PillShape
import com.ahmetbozkan.fartmap.core.design.Spacing
import com.ahmetbozkan.fartmap.core.design.components.ButtonSize
import com.ahmetbozkan.fartmap.core.design.components.ButtonVariant
import com.ahmetbozkan.fartmap.core.design.components.CollectionState
import com.ahmetbozkan.fartmap.core.design.components.CollectionTile
import com.ahmetbozkan.fartmap.core.design.components.FartButton
import com.ahmetbozkan.fartmap.core.design.components.avatarArt
import com.ahmetbozkan.fartmap.core.design.displayCaps
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CollectionPreview
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CollectionTileItem
import com.ahmetbozkan.fartmap.resources.Res
import com.ahmetbozkan.fartmap.resources.profile_collection_all
import com.ahmetbozkan.fartmap.resources.profile_collection_body
import com.ahmetbozkan.fartmap.resources.profile_collection_browse
import com.ahmetbozkan.fartmap.resources.profile_collection_premium
import com.ahmetbozkan.fartmap.resources.profile_collection_remaining
import com.ahmetbozkan.fartmap.resources.profile_collection_store
import com.ahmetbozkan.fartmap.resources.profile_collection_title
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

private const val GLOW_ALPHA = 0.35f
private const val TINT_ALPHA = 0.08f

/**
 * The Collection card (screen decision 15): owned avatars (ON on the worn one) and locked premium ones, then how many
 * looks are still out there with Browse. Store › and Browse open the Store tab; a locked tile opens the unlock sheet.
 * No ad option here, no countdowns, no fake scarcity.
 */
@Composable
internal fun CollectionCard(
    collection: CollectionPreview,
    onStore: () -> Unit,
    onUnlock: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val shape = MaterialTheme.shapes.large
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.primary.copy(alpha = TINT_ALPHA), shape)
            .border(1.dp, colors.primary.copy(alpha = GLOW_ALPHA), shape)
            .padding(Spacing.lg),
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = pluralStringResource(
                    Res.plurals.profile_collection_title,
                    collection.totalCount,
                    collection.ownedCount,
                    collection.totalCount,
                ),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f).semantics { heading() },
            )
            FartButton(
                text = stringResource(Res.string.profile_collection_store),
                onClick = onStore,
                variant = ButtonVariant.Text,
                size = ButtonSize.Small,
            )
        }
        // Packed from the start: with only a few looks, SpaceBetween flung them to opposite edges.
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            collection.tiles.forEach { tile -> Tile(tile, onStore = onStore, onUnlock = onUnlock) }
        }
        BrowseRow(collection.remaining, onStore)
    }
}

/** How many looks are still out there (or that the set is complete), with Browse. */
@Composable
private fun BrowseRow(remaining: Int, onStore: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(colors.surfaceContainerHigh, MaterialTheme.shapes.medium)
            .padding(Spacing.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            if (remaining > 0) {
                Text(
                    text = pluralStringResource(Res.plurals.profile_collection_remaining, remaining, remaining),
                    style = MaterialTheme.typography.titleSmall,
                )
                Text(
                    text = stringResource(Res.string.profile_collection_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            } else {
                Text(
                    text = stringResource(Res.string.profile_collection_all),
                    style = MaterialTheme.typography.titleSmall
                )
            }
        }
        FartButton(
            text = stringResource(Res.string.profile_collection_browse),
            onClick = onStore,
            size = ButtonSize.Small,
        )
    }
}

@Composable
private fun Tile(tile: CollectionTileItem, onStore: () -> Unit, onUnlock: (String) -> Unit) {
    val state = when {
        tile.locked -> CollectionState.Locked
        tile.worn -> CollectionState.Equipped
        else -> CollectionState.Owned
    }
    Box {
        CollectionTile(
            content = avatarArt(tile.id),
            label = tile.name,
            state = state,
            // An owned tile has nothing to unlock: it leads to the Store like the card's other links.
            onClick = { if (tile.locked) onUnlock(tile.id) else onStore() },
        )
        if (tile.locked) {
            Text(
                text = stringResource(Res.string.profile_collection_premium).displayCaps(),
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = NumericFamily,
                    fontWeight = FontWeight.ExtraBold
                ),
                color = MaterialTheme.colorScheme.onSecondary,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(Spacing.xs)
                    .background(MaterialTheme.colorScheme.secondary, PillShape)
                    .padding(horizontal = Spacing.xs)
                    .clearAndSetSemantics {},
            )
        }
    }
}

private val previewCollection = CollectionPreview(
    ownedCount = 2,
    totalCount = 24,
    remaining = 22,
    tiles = listOf(
        CollectionTileItem("avatar_free_bean", "Bean Bandit", worn = true, locked = false),
        CollectionTileItem("avatar_free_cloud", "Cloud Nine", worn = false, locked = false),
        CollectionTileItem("avatar_gas_monarch", "The Gas Monarch", worn = false, locked = true),
        CollectionTileItem("avatar_wind_wizard", "Wind Wizard", worn = false, locked = true),
    ),
)

@Preview
@Composable
private fun CollectionCardPreview() = FartMapTheme { CollectionCard(previewCollection, onStore = {}, onUnlock = {}) }

@Preview
@Composable
private fun CollectionCardCompletePreview() = FartMapTheme {
    CollectionCard(previewCollection.copy(remaining = 0), onStore = {}, onUnlock = {})
}
