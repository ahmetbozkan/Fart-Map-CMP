package com.ahmetbozkan.fartmap.core.design.components.gallery

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.ahmetbozkan.fartmap.core.design.FartMap
import com.ahmetbozkan.fartmap.core.design.FartMapTheme
import com.ahmetbozkan.fartmap.core.design.Spacing
import com.ahmetbozkan.fartmap.core.design.components.Avatar
import com.ahmetbozkan.fartmap.core.design.components.AvatarArt
import com.ahmetbozkan.fartmap.core.design.components.AvatarScale
import com.ahmetbozkan.fartmap.core.design.components.ButtonSize
import com.ahmetbozkan.fartmap.core.design.components.ButtonVariant
import com.ahmetbozkan.fartmap.core.design.components.ChoiceRow
import com.ahmetbozkan.fartmap.core.design.components.ClusterMarker
import com.ahmetbozkan.fartmap.core.design.components.CollectionState
import com.ahmetbozkan.fartmap.core.design.components.CollectionTile
import com.ahmetbozkan.fartmap.core.design.components.DetailStatCard
import com.ahmetbozkan.fartmap.core.design.components.DiaryRow
import com.ahmetbozkan.fartmap.core.design.components.EmptyState
import com.ahmetbozkan.fartmap.core.design.components.ErrorState
import com.ahmetbozkan.fartmap.core.design.components.FartButton
import com.ahmetbozkan.fartmap.core.design.components.FartCard
import com.ahmetbozkan.fartmap.core.design.components.FartChip
import com.ahmetbozkan.fartmap.core.design.components.FartIconButton
import com.ahmetbozkan.fartmap.core.design.components.FartMarker
import com.ahmetbozkan.fartmap.core.design.components.FartNavBar
import com.ahmetbozkan.fartmap.core.design.components.FartSnackbar
import com.ahmetbozkan.fartmap.core.design.components.FartTextField
import com.ahmetbozkan.fartmap.core.design.components.FartTopBar
import com.ahmetbozkan.fartmap.core.design.components.FlavorBadge
import com.ahmetbozkan.fartmap.core.design.components.FlavorDots
import com.ahmetbozkan.fartmap.core.design.components.FlavorStepper
import com.ahmetbozkan.fartmap.core.design.components.IdleNudgeBubble
import com.ahmetbozkan.fartmap.core.design.components.IntensityGauge
import com.ahmetbozkan.fartmap.core.design.components.IntensityMeter
import com.ahmetbozkan.fartmap.core.design.components.IntensitySlider
import com.ahmetbozkan.fartmap.core.design.components.LogFartAction
import com.ahmetbozkan.fartmap.core.design.components.LoggedCard
import com.ahmetbozkan.fartmap.core.design.components.LoggedCardQuestion
import com.ahmetbozkan.fartmap.core.design.components.MapHudBar
import com.ahmetbozkan.fartmap.core.design.components.NavItem
import com.ahmetbozkan.fartmap.core.design.components.NearbyFartCard
import com.ahmetbozkan.fartmap.core.design.components.Notice
import com.ahmetbozkan.fartmap.core.design.components.OfflineBanner
import com.ahmetbozkan.fartmap.core.design.components.ReactionGrid
import com.ahmetbozkan.fartmap.core.design.components.ReactionItem
import com.ahmetbozkan.fartmap.core.design.components.ReactionRow
import com.ahmetbozkan.fartmap.core.design.components.SectionHeader
import com.ahmetbozkan.fartmap.core.design.components.SegmentedControl
import com.ahmetbozkan.fartmap.core.design.components.Skeleton
import com.ahmetbozkan.fartmap.core.design.components.SoundPlayerRow
import com.ahmetbozkan.fartmap.core.design.components.StatCard
import com.ahmetbozkan.fartmap.core.design.components.SupporterChip
import com.ahmetbozkan.fartmap.core.design.components.YouAreHere
import com.ahmetbozkan.fartmap.core.design.components.avatarArt
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.resources.Res
import com.ahmetbozkan.fartmap.resources.component_gallery_title
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs
import kotlin.math.sin

/**
 * Every core component in every state, mirroring `docs/breakdown/design/components.html`. Dev builds reach it from
 * Settings; previews show it per section. The sample copy is fake data for review, not product strings.
 */
@Composable
fun ComponentGalleryScreen(onBack: () -> Unit, modifier: Modifier = Modifier) {
    Surface(modifier = modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            FartTopBar(
                title = stringResource(Res.string.component_gallery_title),
                onBack = onBack,
                modifier = Modifier.padding(horizontal = Spacing.sm),
            )
            Column(
                modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(Spacing.screenEdge),
                verticalArrangement = Arrangement.spacedBy(Spacing.xxl),
            ) {
                ButtonsSection()
                SelectionSection()
                CardsSection()
                BarsSection()
                AvatarsSection()
                FlavorSection()
                InputsSection()
                ChoicesSection()
                ListsSection()
                MarkersSection()
                StatesSection()
            }
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
        SectionHeader(title = title)
        content()
    }
}

@Composable
private fun ButtonsSection() = Section("Buttons") {
    FartButton("💨 Release it", onClick = {}, modifier = Modifier.fillMaxWidth())
    FartButton("Releasing…", onClick = {}, loading = true, modifier = Modifier.fillMaxWidth())
    FartButton("Pick a spot first", onClick = {}, enabled = false, modifier = Modifier.fillMaxWidth())
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm)
    ) {
        FartButton("Share", onClick = {}, variant = ButtonVariant.Secondary)
        FartButton("Center map", onClick = {}, variant = ButtonVariant.Tonal, leading = "🗺")
        FartButton("See all", onClick = {}, variant = ButtonVariant.Text)
        FartButton("Delete this fart", onClick = {}, variant = ButtonVariant.Destructive)
        FartButton("Follow", onClick = {}, size = ButtonSize.Small)
        FartIconButton("⚙", contentDescription = "Settings", onClick = {})
        FartIconButton("◎", contentDescription = "Center on me", onClick = {}, glass = true)
    }
}

@Composable
private fun SelectionSection() = Section("Chips & segmented") {
    var chip by remember { mutableStateOf(true) }
    var segment by remember { mutableIntStateOf(2) }
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm)
    ) {
        FartChip("Classic toot", selected = false, onClick = {}, leading = "🔊")
        FartChip("Public", selected = chip, onClick = { chip = !chip }, leading = "🌍")
        FartChip("Record", selected = false, onClick = {}, leading = "🎙", enabled = false)
    }
    SegmentedControl(listOf("My Farts", "Friends", "Global"), selectedIndex = segment, onSelect = { segment = it })
}

@Composable
private fun CardsSection() = Section("Cards & stats") {
    FartCard { Text("A plain card. Groups a block of the Log a fart page.") }
    FartCard(raised = true) { Text("A raised card, for content sitting on a surface.") }
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        StatCard("💨", "Total", "128", modifier = Modifier.weight(1f))
        StatCard("🔥", "Streak", "3 days", warm = true, modifier = Modifier.weight(1f))
    }
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        StatCard("📍", "Nearby", "24", accent = true, modifier = Modifier.weight(1f))
        StatCard("😂", "Reactions", "2.4k", modifier = Modifier.weight(1f))
    }
    LoggedCard(
        avatar = avatarArt("avatar_free_bean"),
        line = "Dropped. Nature is healing.",
        detail = "Stinky · Public",
        viewLabel = "View",
        onView = {},
        onDismiss = {},
        autoHideMs = 5_000,
    )
    LoggedCard(
        avatar = avatarArt("avatar_free_bean"),
        line = "Logged. The world felt it.",
        detail = "Your first one. Welcome to the map.",
        viewLabel = "View",
        onView = {},
        onDismiss = {},
        question = LoggedCardQuestion("🔔", "Want to know when someone reacts?", "No spam.", "Ping me", "Not now"),
    )
}

@Composable
private fun BarsSection() = Section("Top bars, tab bar & 💨") {
    var tab by remember { mutableIntStateOf(0) }
    var nudge by remember { mutableStateOf(true) }
    MapHudBar(avatar = avatarArt("avatar_gas_monarch"), streak = "3", total = "128", onSettings = {})
    MapHudBar(avatar = avatarArt("avatar_free_bean"), streak = null, total = "42", onSettings = {}, onAvatar = {})
    FartTopBar(title = "Settings", onBack = {})
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        if (nudge) IdleNudgeBubble(onDismiss = { nudge = false })
        Box(Modifier.height(Spacing.xxxl + Spacing.sm))
        FartNavBar(
            items = listOf(
                NavItem("Map", "🗺️"),
                NavItem("Feed", "📰", badge = true, badgeDescription = "new"),
                NavItem("Store", "🛍️"),
                NavItem("Profile", "😎"),
            ),
            selectedIndex = tab,
            onSelect = { tab = it },
            centerAction = { LogFartAction(onClick = {}) },
        )
    }
}

@Composable
private fun AvatarsSection() = Section("Avatars & collection") {
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md), verticalAlignment = Alignment.CenterVertically) {
        Avatar(avatarArt("avatar_free_cloud"), size = AvatarScale.Small)
        Avatar(avatarArt("avatar_free_cloud"))
        Avatar(avatarArt("avatar_gas_monarch"), size = AvatarScale.Large)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
        Avatar(avatarArt("avatar_gas_monarch"), selected = true, label = "The Gas Monarch", onClick = {})
        Avatar(avatarArt("avatar_free_cloud"), label = "Cloud Nine", onClick = {})
        Avatar(avatarArt("avatar_methane_astronaut"), locked = true, label = "Methane Astronaut", onClick = {})
        Avatar(avatarArt("avatar_toot_bot"), locked = true, label = "Toot-Bot 3000", onClick = {})
    }
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.md)) {
        CollectionTile(avatarArt("avatar_gas_monarch"), "The Gas Monarch", CollectionState.Equipped, onClick = {})
        CollectionTile(avatarArt("avatar_free_cloud"), "Cloud Nine", CollectionState.Owned, onClick = {})
        CollectionTile(AvatarArt.Glyph("🎺"), "Trumpet sound", CollectionState.Locked, onClick = {})
    }
}

@Composable
private fun FlavorSection() = Section("Flavor & intensity") {
    var flavor by remember { mutableIntStateOf(3) }
    var intensity by remember { mutableIntStateOf(62) }
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        verticalArrangement = Arrangement.spacedBy(Spacing.sm)
    ) {
        for (step in 1..5) FlavorBadge(step)
        FlavorBadge(step = 1, outline = true, text = "⚡ 8/10 loud", color = MaterialTheme.colorScheme.secondary)
    }
    FlavorStepper(selected = flavor, onSelect = { flavor = it })
    IntensitySlider(percent = intensity, onChange = { intensity = it })
    IntensityMeter(percent = intensity, flavorStep = flavor)
    // The fart detail's cards (fart-detail chunk 3).
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        DetailStatCard("Flavor", "Spicy", "$flavor/5", "Flavor, level $flavor of 5", Modifier.weight(1f)) {
            FlavorDots(step = flavor)
        }
        DetailStatCard("Intensity", "Rattler", "$intensity%", "Intensity $intensity percent", Modifier.weight(1f)) {
            IntensityGauge(percent = intensity)
        }
    }
    SupporterChip(text = "⭐ Supporter", description = "Supporter")
}

@Composable
private fun ChoicesSection() = Section("Choice rows & notice") {
    var picked by remember { mutableIntStateOf(1) }
    Column(Modifier.selectableGroup()) {
        ChoiceRow("Puts a minor at risk", picked == 0, { picked = 0 }, hint = "Anything that could hurt a kid or teen")
        ChoiceRow("Harassment, threats or hate", picked == 1, { picked = 1 }, hint = "Aimed at a person or a group")
        ChoiceRow("Something else", picked == 2, { picked = 2 })
    }
    Notice(text = "If someone is in danger right now, contact local emergency services first.")
}

@Composable
private fun InputsSection() = Section("Text field, reactions, player") {
    var story by remember { mutableStateOf("") }
    var mine by remember { mutableIntStateOf(0) }
    var playing by remember { mutableStateOf(true) }
    FartTextField(value = story, onValueChange = { story = it }, placeholder = "Silent but deadly?", maxLength = 280)
    FartTextField(value = "A very long story about…", onValueChange = {}, maxLength = 20)
    ReactionRow(
        items = listOf("😂" to 42, "🤢" to 17, "💨" to 9, "🫡" to 3).mapIndexed { i, (emoji, count) ->
            ReactionItem(emoji = emoji, label = emoji, count = count + if (i == mine) 1 else 0, mine = i == mine)
        },
        onToggle = { mine = if (mine == it) -1 else it },
    )
    ReactionGrid(
        items = listOf("😵" to 3, "🤢" to 12, "🪦" to 0, "👃" to 0, "👑" to 1).mapIndexed { i, (emoji, count) ->
            ReactionItem(emoji = emoji, label = "Label $i", count = count + if (i == mine) 1 else 0, mine = i == mine)
        },
        onToggle = { mine = if (mine == it) -1 else it },
    )
    SoundPlayerRow(
        playing = playing,
        onToggle = { playing = !playing },
        waveform = sampleWave,
        progress = 0.36f,
        time = "0:01 / 0:03",
    )
}

@Composable
private fun ListsSection() = Section("Rows & nearby card") {
    DiaryRow(flavorStep = 4, title = "Ferry queue incident", subtitle = "Toxic · 12 min", trailing = "😂 42")
    DiaryRow(flavorStep = 3, title = "Elevator, floor 9", subtitle = "Stinky · Yesterday", trailing = "😂 8")
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
        NearbyFartCard(
            avatar = avatarArt("avatar_methane_astronaut"),
            ringColor = FartMap.flavor.forStep(4),
            title = "Toxic",
            snippet = "Elevator. Sorry, 4th floor.",
            meta = "Under an hour ago · < 1 km",
            reaction = "🤢" to "12",
            contentDescription = "Toxic fart",
            onClick = {},
        )
        NearbyFartCard(
            avatar = AvatarArt.Glyph("🏛️"),
            ringColor = FartMap.semantic.official,
            title = "Fart Map Official",
            tag = "Official",
            meta = "3 hours ago",
            contentDescription = "Fart Map Official landmark",
            onClick = {},
        )
    }
}

@Composable
private fun MarkersSection() = Section("Map markers") {
    Row(
        modifier = Modifier.fillMaxWidth().background(
            MaterialTheme.colorScheme.surfaceContainerLowest
        ).padding(Spacing.lg),
        horizontalArrangement = Arrangement.spacedBy(Spacing.lg),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        FartMarker(avatarArt("avatar_free_cloud"), flavorStep = 3, contentDescription = "Fart, Stinky, 12 minutes ago")
        FartMarker(
            avatarArt("avatar_gas_monarch"),
            flavorStep = 4,
            contentDescription = "Your fart, Toxic",
            mine = true,
        )
        FartMarker(
            avatarArt("avatar_gas_monarch"),
            flavorStep = 1,
            contentDescription = "Your fart, Fresh, posting",
            mine = true,
            pending = true,
        )
        ClusterMarker(12)
    }
    YouAreHere()
}

@Composable
private fun StatesSection() = Section("Loading, empty, error, offline") {
    Skeleton(Modifier.fillMaxWidth().height(56.dp))
    Skeleton(Modifier.width(240.dp).height(56.dp))
    Box(Modifier.fillMaxWidth().height(300.dp)) {
        EmptyState(
            title = "Suspiciously fresh air",
            body = "Nobody's let one rip around here yet. Be the first.",
            art = {
                Box(
                    Modifier.size(96.dp).background(FartMap.flavor.fresh.copy(alpha = 0.2f), MaterialTheme.shapes.large)
                )
            },
            action = { FartButton("💨 Drop one", onClick = {}) },
        )
    }
    Box(Modifier.fillMaxWidth().height(220.dp)) { ErrorState(AppError.NetworkUnavailable, onRetry = {}) }
    OfflineBanner()
    FartSnackbar(message = "Logged. The world felt it.", actionText = "View", onAction = {})
}

private val sampleWave = List(30) { 0.2f + abs(sin(it * 1.7f)) * 0.8f }

@Preview
@Composable
private fun GalleryPreview() = FartMapTheme { ComponentGalleryScreen(onBack = {}) }

@Preview
@Composable
private fun BarsPreview() = FartMapTheme { Surface { Column(Modifier.padding(Spacing.lg)) { BarsSection() } } }

@Preview
@Composable
private fun FlavorPreview() = FartMapTheme { Surface { Column(Modifier.padding(Spacing.lg)) { FlavorSection() } } }

@Preview
@Composable
private fun StatesPreview() = FartMapTheme { Surface { Column(Modifier.padding(Spacing.lg)) { StatesSection() } } }
