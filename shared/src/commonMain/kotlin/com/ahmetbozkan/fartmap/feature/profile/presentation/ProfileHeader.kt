package com.ahmetbozkan.fartmap.feature.profile.presentation

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import com.ahmetbozkan.fartmap.core.design.FartMapTheme
import com.ahmetbozkan.fartmap.core.design.PillShape
import com.ahmetbozkan.fartmap.core.design.Spacing
import com.ahmetbozkan.fartmap.core.design.components.Avatar
import com.ahmetbozkan.fartmap.core.design.components.AvatarScale
import com.ahmetbozkan.fartmap.core.design.components.ButtonSize
import com.ahmetbozkan.fartmap.core.design.components.ButtonVariant
import com.ahmetbozkan.fartmap.core.design.components.FartButton
import com.ahmetbozkan.fartmap.core.design.components.Notice
import com.ahmetbozkan.fartmap.core.design.components.SupporterChip
import com.ahmetbozkan.fartmap.core.design.components.avatarGlyph
import com.ahmetbozkan.fartmap.core.domain.follow.FollowCounts
import com.ahmetbozkan.fartmap.resources.Res
import com.ahmetbozkan.fartmap.resources.fart_detail_supporter
import com.ahmetbozkan.fartmap.resources.fart_detail_supporter_a11y
import com.ahmetbozkan.fartmap.resources.lists_open_followers
import com.ahmetbozkan.fartmap.resources.lists_open_following
import com.ahmetbozkan.fartmap.resources.profile_edit
import com.ahmetbozkan.fartmap.resources.profile_name_loading
import com.ahmetbozkan.fartmap.resources.profile_name_pending
import com.ahmetbozkan.fartmap.resources.profile_name_reset_notice
import com.ahmetbozkan.fartmap.resources.profile_name_reset_ok
import com.ahmetbozkan.fartmap.resources.profile_supporter_open
import com.ahmetbozkan.fartmap.resources.profile_wearing
import org.jetbrains.compose.resources.stringResource

/**
 * The identity block: the worn avatar, the name, the avatar worn, then Edit profile (opens the edit sheet). Avatar art
 * is an emoji stand-in until the art bible ships images.
 */
@Composable
internal fun ProfileHeader(
    header: ProfileHeaderState,
    canEdit: Boolean,
    onEdit: () -> Unit,
    modifier: Modifier = Modifier,
    counts: FollowCounts? = null,
    onOpenLists: (FollowTab) -> Unit = {},
    onOpenAllAccess: () -> Unit = {},
) {
    val name = when {
        !header.loaded -> stringResource(Res.string.profile_name_loading)
        header.displayName == null -> stringResource(Res.string.profile_name_pending)
        else -> header.displayName
    }
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.lg),
    ) {
        Avatar(
            content = avatarGlyph(header.avatarId),
            size = AvatarScale.Large,
            modifier = Modifier.clearAndSetSemantics {}
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(Spacing.xxs)) {
            Text(text = name, style = MaterialTheme.typography.titleLarge, modifier = Modifier.semantics { heading() })
            if (header.isSupporter) SupporterBadge(onClick = onOpenAllAccess)
            header.avatarName?.let {
                Text(
                    text = stringResource(Res.string.profile_wearing, it),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            counts?.let {
                FollowCountsLine(
                    counts = it,
                    onFollowers = stringResource(Res.string.lists_open_followers) to { onOpenLists(FollowTab.FOLLOWERS) },
                    onFollowing = stringResource(Res.string.lists_open_following) to { onOpenLists(FollowTab.FOLLOWING) },
                )
            }
            FartButton(
                text = stringResource(Res.string.profile_edit),
                onClick = onEdit,
                enabled = canEdit,
                variant = ButtonVariant.Tonal,
                size = ButtonSize.Small,
                leading = EDIT_GLYPH,
                modifier = Modifier.padding(top = Spacing.xs),
            )
        }
    }
}

/**
 * The supporter badge under the name on both profiles (`20-store/screens/starter-pack.md` decision 4), on its own line so
 * a long name can wrap. [onClick] null: just a label (someone else's).
 */
@Composable
internal fun SupporterBadge(onClick: (() -> Unit)?, modifier: Modifier = Modifier) {
    val tap = if (onClick == null) {
        Modifier
    } else {
        Modifier
            .minimumInteractiveComponentSize()
            .clip(PillShape)
            .clickable(
                role = Role.Button,
                onClickLabel = stringResource(Res.string.profile_supporter_open),
                onClick = onClick,
            )
    }
    SupporterChip(
        text = stringResource(Res.string.fart_detail_supporter),
        description = stringResource(Res.string.fart_detail_supporter_a11y),
        modifier = modifier.then(tap),
    )
}

private const val EDIT_GLYPH = "✏️"

/** The server swapped a blocked name for a generated one (edit-profile decision 7): said once, plainly. */
@Composable
internal fun NameResetNotice(onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
        Notice(text = stringResource(Res.string.profile_name_reset_notice), icon = NOTICE_GLYPH)
        FartButton(
            text = stringResource(Res.string.profile_name_reset_ok),
            onClick = onDismiss,
            variant = ButtonVariant.Text,
            size = ButtonSize.Small,
            modifier = Modifier.align(Alignment.End),
        )
    }
}

private const val NOTICE_GLYPH = "🧹"

@Preview
@Composable
private fun NameResetNoticePreview() = FartMapTheme { NameResetNotice(onDismiss = {}) }
