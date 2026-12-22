package com.ahmetbozkan.fartmap.core.design.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.ahmetbozkan.fartmap.core.design.FartMap
import com.ahmetbozkan.fartmap.core.design.FartMapTheme
import com.ahmetbozkan.fartmap.core.design.Spacing
import com.ahmetbozkan.fartmap.core.design.displayCaps
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.resources.Res
import com.ahmetbozkan.fartmap.resources.component_offline
import com.ahmetbozkan.fartmap.resources.error_auth_expired
import com.ahmetbozkan.fartmap.resources.error_conflict
import com.ahmetbozkan.fartmap.resources.error_network
import com.ahmetbozkan.fartmap.resources.error_permission
import com.ahmetbozkan.fartmap.resources.error_store_unavailable
import com.ahmetbozkan.fartmap.resources.error_timeout
import com.ahmetbozkan.fartmap.resources.error_unknown
import com.ahmetbozkan.fartmap.resources.error_validation
import com.ahmetbozkan.fartmap.resources.feed_nearby_empty_body
import com.ahmetbozkan.fartmap.resources.state_loading
import com.ahmetbozkan.fartmap.resources.state_retry
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

/** User-facing copy for a typed error, in the product voice. */
fun AppError.messageResource(): StringResource = when (this) {
    AppError.NetworkUnavailable -> Res.string.error_network
    AppError.Timeout -> Res.string.error_timeout
    AppError.PermissionDenied -> Res.string.error_permission
    is AppError.ValidationFailed -> Res.string.error_validation
    AppError.Conflict -> Res.string.error_conflict
    AppError.AuthExpired -> Res.string.error_auth_expired
    AppError.StoreUnavailable -> Res.string.error_store_unavailable
    AppError.Unknown -> Res.string.error_unknown
}

@Composable
fun LoadingState(modifier: Modifier = Modifier) {
    val description = stringResource(Res.string.state_loading)
    CenteredColumn(modifier) {
        CircularProgressIndicator(
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.semantics { contentDescription = description },
        )
    }
}

/** A shimmering placeholder block (`c-skeleton`) for lists while they load; still under reduced motion. */
@Composable
fun Skeleton(modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val tones = listOf(colors.surfaceContainerHigh, colors.surfaceContainerHighest, colors.surfaceContainerHigh)
    // The shimmer is read only while drawing, so it never recomposes; under reduced motion no transition runs.
    val shift: State<Float> = if (FartMap.reducedMotion) {
        remember { mutableFloatStateOf(0f) }
    } else {
        rememberInfiniteTransition().animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(SHIMMER_MS, easing = LinearEasing)),
        )
    }
    Box(
        modifier = modifier
            .clip(MaterialTheme.shapes.small)
            .drawBehind {
                val x = SHIMMER_SPAN * shift.value
                drawRect(Brush.linearGradient(tones, start = Offset(x - SHIMMER_SPAN, 0f), end = Offset(x, 0f)))
            }
            .clearAndSetSemantics {},
    )
}

/** A typed error with a retry (`c-state`), in the product voice. [art] is the illustration slot (art bible). */
@Composable
fun ErrorState(
    error: AppError,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    art: (@Composable () -> Unit)? = null,
) {
    CenteredColumn(modifier) {
        art?.invoke()
        Text(
            text = stringResource(error.messageResource()),
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
        )
        FartButton(
            text = stringResource(Res.string.state_retry),
            onClick = onRetry,
            variant = ButtonVariant.Secondary,
            modifier = Modifier.padding(top = Spacing.lg),
        )
    }
}

/**
 * Empty or not-yet-built content (`c-state`). [title] (display caps) and [body] are humorous copy from string
 * resources; [art] is the illustration slot and [action] an optional call to action such as "💨 Drop one".
 */
@Composable
fun EmptyState(
    title: String,
    modifier: Modifier = Modifier,
    body: String? = null,
    art: (@Composable () -> Unit)? = null,
    action: (@Composable () -> Unit)? = null,
) {
    CenteredColumn(modifier) {
        art?.invoke()
        Text(
            text = title.displayCaps(),
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
            modifier = Modifier.semantics { heading() },
        )
        if (body != null) {
            Text(
                text = body,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = Spacing.sm),
            )
        }
        if (action != null) {
            Box(Modifier.padding(top = Spacing.lg)) { action() }
        }
    }
}

/** The offline banner (`c-offline`): a warning-tinted strip that says what still works. [text] overrides the copy. */
@Composable
fun OfflineBanner(modifier: Modifier = Modifier, text: String? = null) {
    val warning = FartMap.semantic.warning
    val shape = MaterialTheme.shapes.small
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(warning.copy(alpha = OFFLINE_TINT_ALPHA), shape)
            .border(1.dp, warning.copy(alpha = OFFLINE_BORDER_ALPHA), shape)
            .padding(horizontal = Spacing.md, vertical = Spacing.sm),
        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("📡", modifier = Modifier.clearAndSetSemantics {})
        Text(
            text = text ?: stringResource(Res.string.component_offline),
            style = MaterialTheme.typography.labelMedium,
            color = warning,
        )
    }
}

private const val SHIMMER_MS = 1500
private const val SHIMMER_SPAN = 1200f
private const val OFFLINE_TINT_ALPHA = 0.14f
private const val OFFLINE_BORDER_ALPHA = 0.5f

@Composable
private fun CenteredColumn(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(
        modifier = modifier.fillMaxSize().padding(horizontal = Spacing.screenEdge),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) { content() }
}

@Preview
@Composable
private fun LoadingStatePreview() = FartMapTheme { LoadingState() }

@Preview
@Composable
private fun ErrorStatePreview() = FartMapTheme { ErrorState(AppError.NetworkUnavailable, onRetry = {}) }

@Preview
@Composable
private fun EmptyStatePreview() = FartMapTheme {
    EmptyState(
        "Nothing here yet",
        body = stringResource(Res.string.feed_nearby_empty_body)
    )
}
