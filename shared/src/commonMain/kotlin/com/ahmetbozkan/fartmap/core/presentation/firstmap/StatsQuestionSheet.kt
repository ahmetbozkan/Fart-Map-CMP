package com.ahmetbozkan.fartmap.core.presentation.firstmap

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import com.ahmetbozkan.fartmap.core.design.FartMapTheme
import com.ahmetbozkan.fartmap.core.design.Spacing
import com.ahmetbozkan.fartmap.core.design.components.ButtonVariant
import com.ahmetbozkan.fartmap.core.design.components.FartBottomSheet
import com.ahmetbozkan.fartmap.core.design.components.FartButton
import com.ahmetbozkan.fartmap.core.design.displayCaps
import com.ahmetbozkan.fartmap.resources.Res
import com.ahmetbozkan.fartmap.resources.consent_accept
import com.ahmetbozkan.fartmap.resources.consent_body
import com.ahmetbozkan.fartmap.resources.consent_decline
import com.ahmetbozkan.fartmap.resources.consent_title
import org.jetbrains.compose.resources.stringResource

/**
 * The one-time question about crash reports and usage stats (PRIV-03). Closing it any other way than "Sure, share"
 * means "No thanks". The buttons wait until the sheet has slid up, so a tap meant for the map never answers.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun StatsQuestionSheet(onAnswer: (granted: Boolean) -> Unit) {
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    FartBottomSheet(onDismiss = { onAnswer(false) }, sheetState = sheet) {
        StatsQuestion { granted ->
            if (sheet.currentValue == SheetValue.Expanded && !sheet.isAnimationRunning) onAnswer(granted)
        }
    }
}

/** Both answers look the same, so neither is pushed. */
@Composable
private fun StatsQuestion(onAnswer: (granted: Boolean) -> Unit) {
    val type = MaterialTheme.typography
    Column(
        modifier = Modifier
            .verticalScroll(rememberScrollState())
            .fillMaxWidth()
            .padding(start = Spacing.xl, end = Spacing.xl, bottom = Spacing.xxl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.md),
    ) {
        Text(
            text = stringResource(Res.string.consent_title).displayCaps(),
            style = type.headlineSmall,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() },
        )
        Text(
            text = stringResource(Res.string.consent_body),
            style = type.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Answers(onAnswer)
    }
}

@Composable
private fun Answers(onAnswer: (granted: Boolean) -> Unit) {
    if (LocalDensity.current.fontScale > STACK_FROM_SCALE) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Answer(stringResource(Res.string.consent_decline), { onAnswer(false) }, Modifier.fillMaxWidth())
            Answer(stringResource(Res.string.consent_accept), { onAnswer(true) }, Modifier.fillMaxWidth())
        }
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Answer(stringResource(Res.string.consent_decline), { onAnswer(false) }, Modifier.weight(1f))
            Answer(stringResource(Res.string.consent_accept), { onAnswer(true) }, Modifier.weight(1f))
        }
    }
}

@Composable
private fun Answer(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) =
    FartButton(text = text, onClick = onClick, variant = ButtonVariant.Secondary, modifier = modifier)

private const val STACK_FROM_SCALE = 1.3f

@Preview
@Composable
internal fun StatsQuestionPreview() = FartMapTheme { Surface { StatsQuestion(onAnswer = {}) } }

@Preview(fontScale = 2f)
@Composable
internal fun StatsQuestionLargeTextPreview() = FartMapTheme { Surface { StatsQuestion(onAnswer = {}) } }
