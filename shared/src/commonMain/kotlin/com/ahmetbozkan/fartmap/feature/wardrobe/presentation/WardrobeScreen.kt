package com.ahmetbozkan.fartmap.feature.wardrobe.presentation

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.ahmetbozkan.fartmap.core.design.FartMapTheme
import com.ahmetbozkan.fartmap.core.design.Spacing
import com.ahmetbozkan.fartmap.core.design.components.LoadingState
import com.ahmetbozkan.fartmap.core.design.components.localizedList
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticItem
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticPack
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticPick
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticStatus
import com.ahmetbozkan.fartmap.core.domain.cosmetics.CosmeticType
import com.ahmetbozkan.fartmap.core.domain.cosmetics.UnlockTarget
import com.ahmetbozkan.fartmap.core.platform.SoundPlayer
import com.ahmetbozkan.fartmap.core.presentation.unlock.CosmeticUnlockSheet
import com.ahmetbozkan.fartmap.core.presentation.unlock.UnlockHost
import com.ahmetbozkan.fartmap.feature.wardrobe.domain.WardrobeEntry
import com.ahmetbozkan.fartmap.feature.wardrobe.domain.WardrobePackEntry
import com.ahmetbozkan.fartmap.resources.Res
import com.ahmetbozkan.fartmap.resources.ic_arrow_back
import com.ahmetbozkan.fartmap.resources.ic_lock
import com.ahmetbozkan.fartmap.resources.unlock_hear_it
import com.ahmetbozkan.fartmap.resources.unlock_pack_contents
import com.ahmetbozkan.fartmap.resources.wardrobe_back
import com.ahmetbozkan.fartmap.resources.wardrobe_hear_it
import com.ahmetbozkan.fartmap.resources.wardrobe_no_packs
import com.ahmetbozkan.fartmap.resources.wardrobe_offline
import com.ahmetbozkan.fartmap.resources.wardrobe_open_unlock
import com.ahmetbozkan.fartmap.resources.wardrobe_section_avatars
import com.ahmetbozkan.fartmap.resources.wardrobe_section_packs
import com.ahmetbozkan.fartmap.resources.wardrobe_section_sounds
import com.ahmetbozkan.fartmap.resources.wardrobe_status_free
import com.ahmetbozkan.fartmap.resources.wardrobe_status_locked
import com.ahmetbozkan.fartmap.resources.wardrobe_status_owned
import com.ahmetbozkan.fartmap.resources.wardrobe_title
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

/**
 * The Wardrobe (MON-01), pushed from Profile. Hosts the unlock sheet for the tapped locked row; the open target is
 * plain `remember` state (a rotation closes the sheet, one tap reopens it).
 */
@OptIn(ExperimentalComposeUiApi::class)
@Composable
fun WardrobeHost(
    onClose: (() -> Unit)?,
    onLogWith: (CosmeticPick) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: WardrobeViewModel = koinViewModel(),
    soundPlayer: SoundPlayer = koinInject(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val currentOnClose by rememberUpdatedState(onClose)
    var unlockTarget by remember { mutableStateOf<UnlockTarget?>(null) }
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is WardrobeEvent.OpenUnlock -> unlockTarget = event.target
                is WardrobeEvent.PlaySound -> soundPlayer.play(event.soundId)
                WardrobeEvent.Close -> currentOnClose?.invoke()
            }
        }
    }
    // As a tab ([onClose] null) system Back belongs to the shell (back to Map), not to this screen.
    BackHandler(enabled = onClose != null) { viewModel.onAction(WardrobeAction.Back) }
    WardrobeScreen(state = state, onAction = viewModel::onAction, modifier = modifier, showBack = onClose != null)
    unlockTarget?.let { target ->
        CosmeticUnlockSheet(
            target = target,
            host = UnlockHost.STORE,
            onDismiss = { unlockTarget = null },
            // The row's badge follows the owned set by itself; the sheet just closes.
            onUnlock = { unlockTarget = null },
            onLogWith = {
                unlockTarget = null
                onLogWith(it)
            },
        )
    }
}

@Composable
fun WardrobeScreen(
    state: WardrobeState,
    onAction: (WardrobeAction) -> Unit,
    modifier: Modifier = Modifier,
    showBack: Boolean = true,
) {
    Surface(modifier = modifier.fillMaxSize()) {
        Column(modifier = Modifier.fillMaxSize()) {
            TopBar(onBack = if (showBack) ({ onAction(WardrobeAction.Back) }) else null)
            if (state.loading) {
                LoadingState(modifier = Modifier.fillMaxSize())
            } else {
                WardrobeList(state = state, onAction = onAction)
            }
        }
    }
}

@Composable
private fun TopBar(onBack: (() -> Unit)?) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = Spacing.topBarHeight)
            .padding(start = if (onBack == null) Spacing.screenEdge else Spacing.xs, end = Spacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // A tab (the Store tab, explore-map app-shell) has no back arrow; a pushed screen does.
        if (onBack != null) {
            IconButton(onClick = onBack, modifier = Modifier.size(Spacing.minTouchTarget)) {
                Icon(
                    painter = painterResource(Res.drawable.ic_arrow_back),
                    contentDescription = stringResource(Res.string.wardrobe_back),
                )
            }
        }
        Text(text = stringResource(Res.string.wardrobe_title), style = MaterialTheme.typography.titleLarge)
    }
}

@Composable
private fun WardrobeList(state: WardrobeState, onAction: (WardrobeAction) -> Unit) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(Spacing.listItemGap),
        contentPadding = PaddingValues(Spacing.screenEdge),
    ) {
        if (state.offline) {
            item(key = "offline") { Note(stringResource(Res.string.wardrobe_offline)) }
        }
        itemSection("avatars", Res.string.wardrobe_section_avatars, state.avatars, onAction)
        itemSection("sounds", Res.string.wardrobe_section_sounds, state.sounds, onAction)
        item(key = "packs_header") { SectionHeader(Res.string.wardrobe_section_packs) }
        if (!state.packsLoaded) {
            item(key = "packs_loading") { LoadingState(modifier = Modifier.fillMaxWidth()) }
        } else if (state.packs.isEmpty()) {
            item(key = "no_packs") { Note(stringResource(Res.string.wardrobe_no_packs)) }
        } else {
            items(state.packs, key = { "pack:${it.pack.id}" }) { entry ->
                PackRow(entry, onTap = { onAction(WardrobeAction.EntryTapped(UnlockTarget.Pack(entry.pack.id))) })
            }
        }
    }
}

private fun LazyListScope.itemSection(
    key: String,
    title: StringResource,
    entries: List<WardrobeEntry>,
    onAction: (WardrobeAction) -> Unit,
) {
    item(key = "${key}_header") { SectionHeader(title) }
    items(entries, key = { "item:${it.item.id}" }) { entry ->
        ItemRow(
            entry = entry,
            onTap = { onAction(WardrobeAction.EntryTapped(UnlockTarget.Item(entry.item.id))) },
            onHear = { onAction(WardrobeAction.PreviewSound(entry.item.id)) },
        )
    }
}

@Composable
private fun SectionHeader(title: StringResource) {
    Text(
        text = stringResource(title),
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(top = Spacing.sm).semantics { heading() },
    )
}

@Composable
private fun Note(text: String) {
    Text(text = text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun ItemRow(entry: WardrobeEntry, onTap: () -> Unit, onHear: () -> Unit) {
    RowCard(
        name = entry.item.name,
        description = entry.item.description,
        status = entry.status,
        onTap = onTap,
    ) {
        if (entry.item.type == CosmeticType.SOUND) {
            val hear = stringResource(Res.string.wardrobe_hear_it, entry.item.name)
            OutlinedButton(
                onClick = onHear,
                modifier = Modifier.heightIn(min = Spacing.minTouchTarget).semantics { contentDescription = hear },
            ) {
                Text(stringResource(Res.string.unlock_hear_it))
            }
        }
    }
}

@Composable
private fun PackRow(entry: WardrobePackEntry, onTap: () -> Unit) {
    RowCard(name = entry.pack.name, description = entry.pack.description, status = entry.status, onTap = onTap) {
        if (entry.itemNames.isNotEmpty()) {
            Text(
                text = stringResource(Res.string.unlock_pack_contents, localizedList(entry.itemNames)),
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

/** A row card: only a locked row is clickable (it opens the sheet); usable rows aren't equipped here. */
@Composable
private fun RowCard(
    name: String,
    description: String?,
    status: CosmeticStatus,
    onTap: () -> Unit,
    extra: @Composable () -> Unit,
) {
    val locked = status == CosmeticStatus.LOCKED
    val unlockLabel = stringResource(Res.string.wardrobe_open_unlock)
    val tap = if (locked) {
        Modifier.clickable(onClickLabel = unlockLabel, role = Role.Button, onClick = onTap)
    } else {
        Modifier
    }
    Card(modifier = Modifier.fillMaxWidth().heightIn(min = Spacing.minTouchTarget).then(tap)) {
        Column(
            modifier = Modifier.padding(Spacing.cardPadding),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(text = name, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                StatusBadge(status)
            }
            description?.let { Text(text = it, style = MaterialTheme.typography.bodyMedium) }
            extra()
        }
    }
}

/** Text plus a lock icon for locked: never colour alone. */
@Composable
private fun StatusBadge(status: CosmeticStatus) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        if (status == CosmeticStatus.LOCKED) {
            Icon(painterResource(Res.drawable.ic_lock), contentDescription = null, modifier = Modifier.size(Spacing.lg))
        }
        Text(
            text = stringResource(
                when (status) {
                    CosmeticStatus.FREE -> Res.string.wardrobe_status_free
                    CosmeticStatus.OWNED -> Res.string.wardrobe_status_owned
                    CosmeticStatus.LOCKED -> Res.string.wardrobe_status_locked
                },
            ),
            style = MaterialTheme.typography.labelLarge,
            color = if (status == CosmeticStatus.LOCKED) {
                MaterialTheme.colorScheme.onSurfaceVariant
            } else {
                MaterialTheme.colorScheme.primary
            },
        )
    }
}

private val previewState = WardrobeState(
    loading = false,
    packsLoaded = true,
    avatars = listOf(
        WardrobeEntry(CosmeticItem("a1", CosmeticType.AVATAR, "Bean Bandit", true, true, 10), CosmeticStatus.FREE),
        WardrobeEntry(
            CosmeticItem("a2", CosmeticType.AVATAR, "King", false, true, 20, description = "Long may he reign."),
            CosmeticStatus.LOCKED,
        ),
    ),
    sounds = listOf(
        WardrobeEntry(CosmeticItem("s1", CosmeticType.SOUND, "Tuba", false, true, 10), CosmeticStatus.OWNED),
    ),
    packs = listOf(
        WardrobePackEntry(
            CosmeticPack("p1", "Royal Court", "Crowns for bums.", listOf("a2", "s1"), 1, true),
            listOf("King", "Tuba"),
            CosmeticStatus.LOCKED,
        ),
    ),
)

@Preview
@Composable
private fun WardrobeLoadingPreview() = FartMapTheme { WardrobeScreen(WardrobeState(), {}) }

@Preview
@Composable
private fun WardrobeSuccessPreview() = FartMapTheme { WardrobeScreen(previewState, {}) }

@Preview
@Composable
private fun WardrobeOfflineNoPacksPreview() =
    FartMapTheme { WardrobeScreen(previewState.copy(offline = true, packs = emptyList()), {}) }
