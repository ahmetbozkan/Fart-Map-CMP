package com.ahmetbozkan.fartmap.feature.profile.presentation

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import com.ahmetbozkan.fartmap.core.design.Spacing
import com.ahmetbozkan.fartmap.core.domain.follow.FollowCounts
import com.ahmetbozkan.fartmap.resources.Res
import com.ahmetbozkan.fartmap.resources.lists_counts_separator
import com.ahmetbozkan.fartmap.resources.user_followers
import com.ahmetbozkan.fartmap.resources.user_following
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * "42 followers · 17 following" under a name (other-profiles decision 8). A count with an [onFollowers] /
 * [onFollowing] is a 48 dp tap target that opens that list, labelled for screen readers; one without is plain text.
 */
@Composable
internal fun FollowCountsLine(
    counts: FollowCounts,
    modifier: Modifier = Modifier,
    onFollowers: Pair<String, () -> Unit>? = null,
    onFollowing: Pair<String, () -> Unit>? = null,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.xs),
    ) {
        CountPart(pluralStringResource(Res.plurals.user_followers, counts.followers, counts.followers), onFollowers)
        Text(
            text = stringResource(Res.string.lists_counts_separator),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.clearAndSetSemantics {},
        )
        CountPart(pluralStringResource(Res.plurals.user_following, counts.following, counts.following), onFollowing)
    }
}

/** [open]: the screen-reader label for opening the list, and the tap itself. */
@Composable
private fun CountPart(text: String, open: Pair<String, () -> Unit>?) {
    val tappable = open?.let { (label, onClick) ->
        Modifier.heightIn(min = Spacing.minTouchTarget).clickable(role = Role.Button, onClickLabel = label, onClick = onClick)
    } ?: Modifier
    Box(modifier = tappable, contentAlignment = Alignment.CenterStart) {
        Text(
            text = if (open != null) "$text ›" else text, // strings-ok: the chevron marks a link, not translated text
            style = MaterialTheme.typography.bodyMedium,
            color = if (open != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
