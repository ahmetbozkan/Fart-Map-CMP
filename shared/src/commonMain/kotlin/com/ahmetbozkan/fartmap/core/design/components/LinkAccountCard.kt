package com.ahmetbozkan.fartmap.core.design.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.ahmetbozkan.fartmap.core.design.FartMapTheme
import com.ahmetbozkan.fartmap.core.design.PillShape
import com.ahmetbozkan.fartmap.core.design.Spacing
import com.ahmetbozkan.fartmap.resources.Res
import com.ahmetbozkan.fartmap.resources.link_card_body
import com.ahmetbozkan.fartmap.resources.link_card_button
import com.ahmetbozkan.fartmap.resources.link_card_title
import org.jetbrains.compose.resources.stringResource

/**
 * The guest's "keep your farts" card (ADR-0018 §3): on Profile (STORY-01-02-04) and Rank (STORY-01-07-04). Never
 * blocks anything; [linking] disables the button and shows progress while a link runs.
 */
@Composable
fun LinkAccountCard(linking: Boolean, onLink: () -> Unit, modifier: Modifier = Modifier) {
    Card(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(Spacing.cardPadding)) {
            Text(text = stringResource(Res.string.link_card_title), style = MaterialTheme.typography.titleMedium)
            Text(
                text = stringResource(Res.string.link_card_body),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(top = Spacing.xs),
            )
            Button(
                onClick = onLink,
                enabled = !linking,
                shape = PillShape,
                modifier = Modifier.padding(top = Spacing.md).heightIn(min = Spacing.minTouchTarget),
            ) {
                if (linking) {
                    CircularProgressIndicator(
                        strokeWidth = Spacing.xxs,
                        modifier = Modifier.padding(end = Spacing.sm).size(Spacing.lg),
                    )
                }
                Text(stringResource(Res.string.link_card_button))
            }
        }
    }
}

@Preview
@Composable
private fun LinkAccountCardPreview() = FartMapTheme { LinkAccountCard(linking = false, onLink = {}) }
