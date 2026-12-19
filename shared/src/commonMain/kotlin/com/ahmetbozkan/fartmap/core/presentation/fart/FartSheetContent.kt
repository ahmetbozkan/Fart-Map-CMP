package com.ahmetbozkan.fartmap.core.presentation.fart

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.ahmetbozkan.fartmap.core.design.FartMap
import com.ahmetbozkan.fartmap.core.design.FartMapTheme
import com.ahmetbozkan.fartmap.core.design.Spacing
import com.ahmetbozkan.fartmap.core.design.components.Avatar
import com.ahmetbozkan.fartmap.core.design.components.AvatarScale
import com.ahmetbozkan.fartmap.core.design.components.ButtonSize
import com.ahmetbozkan.fartmap.core.design.components.ButtonVariant
import com.ahmetbozkan.fartmap.core.design.components.FartButton
import com.ahmetbozkan.fartmap.core.design.components.FartIconButton
import com.ahmetbozkan.fartmap.core.design.components.OFFICIAL_MARKER_GLYPH
import com.ahmetbozkan.fartmap.core.design.components.Skeleton
import com.ahmetbozkan.fartmap.core.design.components.SupporterChip
import com.ahmetbozkan.fartmap.core.design.components.avatarGlyph
import com.ahmetbozkan.fartmap.core.design.components.flavorName
import com.ahmetbozkan.fartmap.core.domain.reaction.ReactionType
import com.ahmetbozkan.fartmap.core.domain.visibility.VisibilityMode
import com.ahmetbozkan.fartmap.resources.Res
import com.ahmetbozkan.fartmap.resources.fart_detail_supporter
import com.ahmetbozkan.fartmap.resources.fart_detail_supporter_a11y
import com.ahmetbozkan.fartmap.resources.fart_sheet_collapse
import com.ahmetbozkan.fartmap.resources.fart_sheet_more
import com.ahmetbozkan.fartmap.resources.fart_sheet_name_loading
import com.ahmetbozkan.fartmap.resources.fart_sheet_open_author
import com.ahmetbozkan.fartmap.resources.fart_sheet_open_full
import com.ahmetbozkan.fartmap.resources.fart_sheet_you
import com.ahmetbozkan.fartmap.resources.log_visibility_followers
import com.ahmetbozkan.fartmap.resources.log_visibility_private
import com.ahmetbozkan.fartmap.resources.log_visibility_public
import com.ahmetbozkan.fartmap.resources.map_carousel_meta
import com.ahmetbozkan.fartmap.resources.map_detail_block
import com.ahmetbozkan.fartmap.resources.map_detail_delete
import com.ahmetbozkan.fartmap.resources.map_detail_no_words
import com.ahmetbozkan.fartmap.resources.map_detail_play_sound
import com.ahmetbozkan.fartmap.resources.map_detail_report
import com.ahmetbozkan.fartmap.resources.map_detail_when
import com.ahmetbozkan.fartmap.resources.map_detail_when_recent
import com.ahmetbozkan.fartmap.resources.map_official_tag
import com.ahmetbozkan.fartmap.resources.map_official_title
import com.ahmetbozkan.fartmap.resources.share_action
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/**
 * The open fart's sheet body (`screens/fart-sheet-preview.md`). The top part is the half-height preview: avatar, the
 * author line, up to 3 lines of text (all of it when [expanded]), the sound, the reactions and the ⋯ menu.
 * [onPreviewSize] reports that part's height in px, so the host can make it the sheet's half height. At full height
 * ([expanded]) the reaction row and play button give way to the fart detail (`FartDetailFull`, fart-detail chunk 3):
 * stat cards, the sound card ([sound]), the labeled reaction grid and the area footer. An own fart hidden after
 * reports shows the hidden banner at both heights.
 */
@Composable
fun FartSheetContent(
    content: FartDetailContent,
    author: AuthorName,
    own: ReactionType?,
    reactionBreakdown: Map<ReactionType, Int>,
    expanded: Boolean,
    actions: FartSheetActions,
    modifier: Modifier = Modifier,
    sound: SoundLabel = SoundLabel(),
    onPreviewSize: (Int) -> Unit = {},
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .fillMaxHeight(FULL_HEIGHT_FRACTION)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Spacing.screenEdge)
            .padding(bottom = Spacing.xl),
    ) {
        Column(
            modifier = Modifier.onSizeChanged { onPreviewSize(it.height) },
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            GrabHandle(expanded = expanded, actions = actions)
            if (content.isHidden) HiddenBanner(byFilter = content.hiddenByFilter)
            IdentityRow(content = content, author = author, actions = actions)
            DescriptionText(content = content, expanded = expanded)
            if (content.isOwn) VisibilityPill(content.visibility)
            if (!expanded) {
                if (content.hasSound || actions.onShare != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        if (content.hasSound) {
                            FartButton(
                                text = stringResource(Res.string.map_detail_play_sound),
                                onClick = actions.onPlaySound,
                                variant = ButtonVariant.Tonal,
                                size = ButtonSize.Small,
                                leading = PLAY_GLYPH,
                            )
                        }
                        actions.onShare?.let { share -> ShareButton(onClick = share) }
                    }
                }
                ReactionBar(own = own, breakdown = reactionBreakdown, onToggle = actions.onReaction)
                TextButton(
                    onClick = { actions.onSetExpanded(true) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = Spacing.minTouchTarget),
                ) {
                    Text(stringResource(Res.string.fart_sheet_open_full))
                }
            }
        }
        if (expanded) {
            FartDetailFull(
                content = content,
                sound = sound,
                own = own,
                reactionBreakdown = reactionBreakdown,
                actions = actions,
                modifier = Modifier.padding(top = Spacing.md),
            )
        }
    }
}

/** Opens the share preview for your own fart (share-fart screen decision 1). */
@Composable
internal fun ShareButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    FartButton(
        text = stringResource(Res.string.share_action),
        onClick = onClick,
        modifier = modifier,
        variant = ButtonVariant.Tonal,
        size = ButtonSize.Small,
        leading = SHARE_GLYPH,
    )
}

private const val SHARE_GLYPH = "↗" // strings-ok: decorative glyph beside the label

/** Up to 3 lines in the preview, all of it at full height; at full height no words reads "No words. Just vibes." */
@Composable
private fun DescriptionText(content: FartDetailContent, expanded: Boolean) {
    val text = content.description ?: if (expanded) stringResource(Res.string.map_detail_no_words) else return
    Text(
        text = text,
        style = MaterialTheme.typography.bodyLarge,
        color = if (content.description == null) {
            MaterialTheme.colorScheme.onSurfaceVariant
        } else {
            MaterialTheme.colorScheme.onSurface
        },
        maxLines = if (expanded) Int.MAX_VALUE else PREVIEW_LINES,
        overflow = TextOverflow.Ellipsis,
    )
}

/** The grab bar; tapping it (or a screen reader's double tap) toggles between the two heights. */
@Composable
private fun GrabHandle(expanded: Boolean, actions: FartSheetActions) {
    val label = stringResource(if (expanded) Res.string.fart_sheet_collapse else Res.string.fart_sheet_open_full)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = Spacing.minTouchTarget)
            .clickable(onClickLabel = label, role = Role.Button) {
                actions.onSetExpanded(!expanded)
            }
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(width = 36.dp, height = 4.dp)
                .background(MaterialTheme.colorScheme.outlineVariant, CircleShape),
        )
    }
}

private const val AUTHOR_CHEVRON = "›"

@Composable
private fun IdentityRow(content: FartDetailContent, author: AuthorName, actions: FartSheetActions) {
    val openAuthor = actions.onOpenAuthor?.takeIf { !content.isOwn && !content.isOfficial }
    val openLabel = stringResource(Res.string.fart_sheet_open_author)
    Row(
        modifier = if (openAuthor != null) {
            Modifier.clickable(role = Role.Button, onClickLabel = openLabel, onClick = openAuthor)
        } else {
            Modifier
        },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Avatar(
            content = if (content.isOfficial) OFFICIAL_MARKER_GLYPH else avatarGlyph(content.avatarId),
            size = AvatarScale.Small,
            ringColor = ringColor(content),
        )
        Column(modifier = Modifier.weight(1f)) {
            AuthorLine(content = content, author = author)
            Text(
                text = metaText(content),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (openAuthor != null) {
            Text(
                text = AUTHOR_CHEVRON,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.clearAndSetSemantics {},
            )
        }
        MoreMenu(content = content, actions = actions)
    }
}

@Composable
private fun ringColor(content: FartDetailContent) =
    if (content.isOfficial) FartMap.semantic.official else FartMap.flavor.forStep(content.flavorLevel)

@Composable
private fun AuthorLine(content: FartDetailContent, author: AuthorName) {
    val name = when {
        content.isOfficial -> stringResource(Res.string.map_official_title)
        content.isOwn -> stringResource(Res.string.fart_sheet_you)
        author is AuthorName.Known -> author.name
        else -> null
    }
    when {
        name != null -> Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = name,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (content.isOfficial) OfficialTag()
            if (!content.isOfficial && author is AuthorName.Known && author.isSupporter) {
                SupporterChip(
                    text = stringResource(Res.string.fart_detail_supporter),
                    description = stringResource(Res.string.fart_detail_supporter_a11y),
                    modifier = Modifier.padding(start = Spacing.xs),
                )
            }
        }
        author == AuthorName.Loading -> {
            val loading = stringResource(Res.string.fart_sheet_name_loading)
            Skeleton(
                Modifier
                    .padding(vertical = Spacing.xs)
                    .size(width = NAME_PLACEHOLDER_WIDTH, height = 14.dp)
                    .semantics { contentDescription = loading },
            )
        }
        // No name to show: the meta line (flavor first) is the whole identity.
        else -> Unit
    }
}

@Composable
private fun OfficialTag() {
    Text(
        text = stringResource(Res.string.map_official_tag),
        style = MaterialTheme.typography.labelSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .padding(start = Spacing.xs)
            .background(FartMap.semantic.official, MaterialTheme.shapes.extraSmall)
            .padding(horizontal = Spacing.xs),
    )
}

/** Flavor · hour-level age · rough distance; officials have no flavor. */
@Composable
private fun metaText(content: FartDetailContent): String {
    val parts = listOfNotNull(
        if (content.isOfficial) null else stringResource(flavorName(content.flavorLevel)),
        content.age.hourLevelText(),
        content.distance?.text(),
    )
    var meta = parts.first()
    parts.drop(1).forEach { meta = stringResource(Res.string.map_carousel_meta, meta, it) }
    return meta
}

/** ⋯: Delete for your own fart (the route confirms), Report and Block for others', Report for officials. */
@Composable
private fun MoreMenu(content: FartDetailContent, actions: FartSheetActions) {
    var open by remember { mutableStateOf(false) }
    Box {
        FartIconButton(
            icon = MORE_GLYPH,
            contentDescription = stringResource(Res.string.fart_sheet_more),
            onClick = { open = true },
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            if (content.isOwn) {
                MenuItem(Res.string.map_detail_delete, danger = true) {
                    open = false
                    actions.onDelete()
                }
            } else {
                MenuItem(Res.string.map_detail_report) {
                    open = false
                    actions.onReport()
                }
                if (!content.isOfficial) {
                    MenuItem(Res.string.map_detail_block) {
                        open = false
                        actions.onBlock()
                    }
                }
            }
        }
    }
}

@Composable
private fun MenuItem(label: StringResource, danger: Boolean = false, onClick: () -> Unit) {
    DropdownMenuItem(
        text = {
            Text(
                text = stringResource(label),
                color = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
            )
        },
        onClick = onClick,
        modifier = Modifier.heightIn(min = Spacing.minTouchTarget),
    )
}

@Composable
private fun VisibilityPill(mode: VisibilityMode) {
    Text(
        text = stringResource(visibilityLabel(mode)),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
            .padding(horizontal = Spacing.md, vertical = Spacing.xs),
    )
}

@Composable
internal fun whenText(content: FartDetailContent): String =
    if (content.ageUnderHour) {
        stringResource(Res.string.map_detail_when_recent)
    } else {
        stringResource(Res.string.map_detail_when, content.age.agoText())
    }

internal fun visibilityLabel(mode: VisibilityMode): StringResource = when (mode) {
    VisibilityMode.PUBLIC -> Res.string.log_visibility_public
    VisibilityMode.FOLLOWERS -> Res.string.log_visibility_followers
    VisibilityMode.PRIVATE -> Res.string.log_visibility_private
}

/** Full height leaves a strip of the map (or list) showing, so it still reads as a sheet. */
private const val FULL_HEIGHT_FRACTION = 0.92f
private const val PREVIEW_LINES = 3
private const val PLAY_GLYPH = "▶"
private const val MORE_GLYPH = "⋯"
private val NAME_PLACEHOLDER_WIDTH = 110.dp

@Preview
@Composable
@Suppress("MagicNumber") // preview sample data
private fun FartSheetContentOtherPreview() = FartMapTheme {
    FartSheetContent(
        content = FartDetailContent(
            flavorLevel = 4,
            intensityPercent = 70,
            description = "Elevator. Sorry, 4th floor. The doors took forever to close and the poodle knew.",
            age = FartAge(AgeUnit.HOURS, 2),
            ageUnderHour = false,
            isOwn = false,
            visibility = VisibilityMode.PUBLIC,
            hasSound = true,
            distance = DistanceBucket.Km(3),
        ),
        author = AuthorName.Known("gassy_gatsby"),
        own = null,
        reactionBreakdown = mapOf(ReactionType.DEAD to 3, ReactionType.TOXIC to 12, ReactionType.LEGEND to 1),
        expanded = false,
        actions = FartSheetActions(),
    )
}

@Preview
@Composable
@Suppress("MagicNumber") // preview sample data
private fun FartSheetContentOwnPreview() = FartMapTheme {
    FartSheetContent(
        content = FartDetailContent(
            flavorLevel = 2,
            intensityPercent = 40,
            description = null,
            age = FartAge(AgeUnit.HOURS, 5),
            ageUnderHour = false,
            isOwn = true,
            visibility = VisibilityMode.PUBLIC,
        ),
        author = AuthorName.Loading,
        own = ReactionType.LEGEND,
        reactionBreakdown = mapOf(ReactionType.LEGEND to 2),
        expanded = true,
        actions = FartSheetActions(),
        modifier = Modifier.width(360.dp).height(640.dp),
    )
}
