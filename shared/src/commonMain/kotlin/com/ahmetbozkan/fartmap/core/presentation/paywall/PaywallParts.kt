package com.ahmetbozkan.fartmap.core.presentation.paywall

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import com.ahmetbozkan.fartmap.core.design.Spacing
import com.ahmetbozkan.fartmap.core.design.components.ButtonVariant
import com.ahmetbozkan.fartmap.core.design.components.FartButton
import com.ahmetbozkan.fartmap.core.design.components.SupporterChip
import com.ahmetbozkan.fartmap.core.design.displayCaps
import com.ahmetbozkan.fartmap.resources.Res
import com.ahmetbozkan.fartmap.resources.fart_detail_supporter
import com.ahmetbozkan.fartmap.resources.fart_detail_supporter_a11y
import com.ahmetbozkan.fartmap.resources.month_1
import com.ahmetbozkan.fartmap.resources.month_10
import com.ahmetbozkan.fartmap.resources.month_11
import com.ahmetbozkan.fartmap.resources.month_12
import com.ahmetbozkan.fartmap.resources.month_2
import com.ahmetbozkan.fartmap.resources.month_3
import com.ahmetbozkan.fartmap.resources.month_4
import com.ahmetbozkan.fartmap.resources.month_5
import com.ahmetbozkan.fartmap.resources.month_6
import com.ahmetbozkan.fartmap.resources.month_7
import com.ahmetbozkan.fartmap.resources.month_8
import com.ahmetbozkan.fartmap.resources.month_9
import com.ahmetbozkan.fartmap.resources.paywall_date
import com.ahmetbozkan.fartmap.resources.paywall_page_failed
import com.ahmetbozkan.fartmap.resources.paywall_point_badge
import com.ahmetbozkan.fartmap.resources.paywall_point_everything
import com.ahmetbozkan.fartmap.resources.paywall_point_new
import com.ahmetbozkan.fartmap.resources.paywall_purchase_failed
import com.ahmetbozkan.fartmap.resources.paywall_restored
import com.ahmetbozkan.fartmap.resources.paywall_restored_without
import com.ahmetbozkan.fartmap.resources.unlock_link_conflict
import com.ahmetbozkan.fartmap.resources.unlock_link_failed
import com.ahmetbozkan.fartmap.resources.unlock_restore_failed
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

// Decorative glyphs, not text.
private const val EVERYTHING_GLYPH = "😎" // strings-ok: decorative
private const val NEW_GLYPH = "🎁" // strings-ok: decorative
private const val BADGE_GLYPH = "⭐" // strings-ok: decorative

@Composable
internal fun PageTitle(text: String) = Text(
    text = text.displayCaps(),
    style = MaterialTheme.typography.headlineMedium,
    textAlign = TextAlign.Center,
    modifier = Modifier.semantics { heading() },
)

@Composable
internal fun PlanPoints() = Column(
    modifier = Modifier.fillMaxWidth(),
    verticalArrangement = Arrangement.spacedBy(Spacing.sm),
) {
    Point(EVERYTHING_GLYPH, Res.string.paywall_point_everything)
    Point(NEW_GLYPH, Res.string.paywall_point_new)
    Point(BADGE_GLYPH, Res.string.paywall_point_badge) { Badge() }
}

@Composable
private fun Point(glyph: String, text: StringResource, extra: @Composable () -> Unit = {}) = Row(
    horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    verticalAlignment = Alignment.CenterVertically,
) {
    Text(glyph, style = MaterialTheme.typography.titleLarge, modifier = Modifier.clearAndSetSemantics { })
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(text), style = MaterialTheme.typography.bodyLarge)
        extra()
    }
}

@Composable
internal fun Badge() = SupporterChip(
    text = stringResource(Res.string.fart_detail_supporter),
    description = stringResource(Res.string.fart_detail_supporter_a11y),
)

@Composable
internal fun FinePrint(text: String) = Text(
    text = text,
    style = MaterialTheme.typography.bodySmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    textAlign = TextAlign.Center,
)

@Composable
internal fun Line(text: String) = Text(
    text = text,
    style = MaterialTheme.typography.bodyMedium,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    textAlign = TextAlign.Center,
)

@Composable
internal fun Waiting(text: String) = Row(
    horizontalArrangement = Arrangement.spacedBy(Spacing.md),
    verticalAlignment = Alignment.CenterVertically,
    modifier = Modifier.heightIn(min = Spacing.minTouchTarget),
) {
    CircularProgressIndicator(strokeWidth = Spacing.xxs, modifier = Modifier.size(Spacing.xxl))
    Text(text = text, style = MaterialTheme.typography.titleMedium)
}

@Composable
internal fun WideButton(
    text: String,
    onClick: () -> Unit,
    variant: ButtonVariant = ButtonVariant.Primary,
    enabled: Boolean = true,
    loading: Boolean = false,
) = FartButton(text, onClick, Modifier.fillMaxWidth(), variant, enabled = enabled, loading = loading)

@Composable
internal fun PaywallNote.text(): String = stringResource(
    when (this) {
        PaywallNote.PURCHASE_FAILED -> Res.string.paywall_purchase_failed
        PaywallNote.RESTORED -> Res.string.paywall_restored
        PaywallNote.RESTORED_WITHOUT_ALL_ACCESS -> Res.string.paywall_restored_without
        PaywallNote.RESTORE_FAILED -> Res.string.unlock_restore_failed
        PaywallNote.LINK_FAILED -> Res.string.unlock_link_failed
        PaywallNote.LINK_CONFLICT -> Res.string.unlock_link_conflict
        PaywallNote.PAGE_FAILED -> Res.string.paywall_page_failed
    },
)

@Composable
internal fun LocalDate.longText(): String =
    stringResource(Res.string.paywall_date, day, stringResource(monthNames[month.ordinal]), year)

private val monthNames: List<StringResource> = listOf(
    Res.string.month_1,
    Res.string.month_2,
    Res.string.month_3,
    Res.string.month_4,
    Res.string.month_5,
    Res.string.month_6,
    Res.string.month_7,
    Res.string.month_8,
    Res.string.month_9,
    Res.string.month_10,
    Res.string.month_11,
    Res.string.month_12,
)
