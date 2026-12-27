package com.ahmetbozkan.fartmap.core.design.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.ahmetbozkan.fartmap.core.design.FartMap
import com.ahmetbozkan.fartmap.core.design.FartMapTheme
import com.ahmetbozkan.fartmap.core.design.Glow
import com.ahmetbozkan.fartmap.core.design.Spacing
import com.ahmetbozkan.fartmap.core.design.motionAware
import com.ahmetbozkan.fartmap.core.design.neonGlow

/**
 * The logged confirmation (`LoggedCard`, `10-log-fart/mockups/logged-confirmation.html`): the avatar, a voice [line]
 * and its [detail], and [viewLabel] (opens the fart's sheet). While [autoHideMs] is set and there is no [question], a
 * thin bar shows the time left before the caller hides it. A [question] grows out of the card below a divider and
 * waits for [onConfirm] or [onDismiss]. Swiping down dismisses (not while busy). [offline] switches to the warning tone.
 * Announced politely as it appears and as it grows.
 */
@Composable
@Suppress("LongParameterList") // one parameter per visible part of the card
fun LoggedCard(
    avatar: AvatarArt,
    line: String,
    detail: String,
    viewLabel: String,
    onView: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    offline: Boolean = false,
    autoHideMs: Int? = null,
    question: LoggedCardQuestion? = null,
    onConfirm: () -> Unit = {},
    /** [Share] beside [View] (share-fart screen decision 2); hidden while the card asks its [question]. */
    shareLabel: String? = null,
    onShare: (() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val accent = if (offline) FartMap.semantic.warning else colors.primary
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    val busy = question?.busy == true
    var drag by remember { mutableFloatStateOf(0f) }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer { translationY = drag }
            .then(if (offline) Modifier else Modifier.neonGlow(accent, CardShape, Glow.sm))
            .background(colors.surfaceContainerHigh, CardShape)
            .border(1.dp, accent, CardShape)
            .pointerInput(busy) {
                if (busy) return@pointerInput
                detectVerticalDragGestures(
                    onDragEnd = { if (drag > DISMISS_DRAG_PX) currentOnDismiss() else drag = 0f },
                    onDragCancel = { drag = 0f },
                ) { _, dy -> drag = (drag + dy).coerceAtLeast(0f) }
            }
            .animateContentSize(motionAware(spring()))
            .padding(start = Spacing.md, end = Spacing.sm, top = Spacing.md, bottom = Spacing.md)
            .semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
            Avatar(content = avatar, size = AvatarScale.Small)
            Column(modifier = Modifier.weight(1f)) {
                Text(line, style = MaterialTheme.typography.titleSmall, color = colors.onSurface)
                Text(detail, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
            }
            if (shareLabel != null && onShare != null && question == null) {
                FartButton(
                    text = shareLabel,
                    onClick = onShare,
                    variant = ButtonVariant.Tonal,
                    size = ButtonSize.Small,
                    enabled = !busy,
                )
            }
            FartButton(
                text = viewLabel,
                onClick = onView,
                variant = ButtonVariant.Tonal,
                size = ButtonSize.Small,
                enabled = !busy,
            )
        }
        if (question == null && autoHideMs != null) FadeBar(autoHideMs, accent)
        AnimatedVisibility(visible = question != null, enter = expandVertically() + fadeIn()) {
            if (question != null) QuestionBlock(question, onConfirm, onDismiss)
        }
    }
}

@Composable
private fun FadeBar(durationMs: Int, color: Color) {
    val left = remember { Animatable(1f) }
    LaunchedEffect(durationMs) { left.animateTo(0f, tween(durationMs, easing = LinearEasing)) }
    val track = MaterialTheme.colorScheme.outlineVariant
    Box(
        modifier = Modifier
            .padding(top = Spacing.sm, end = Spacing.xs)
            .fillMaxWidth()
            .height(FadeBarHeight)
            .background(track, BarShape),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(left.value)
                .height(FadeBarHeight)
                .background(color, BarShape),
        )
    }
}

@Composable
private fun QuestionBlock(question: LoggedCardQuestion, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Column(modifier = Modifier.padding(top = Spacing.md, end = Spacing.xs)) {
        HorizontalDivider(color = colors.outlineVariant)
        Row(modifier = Modifier.padding(top = Spacing.md), verticalAlignment = Alignment.Top) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    question.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.onSurface,
                    modifier = Modifier.semantics { heading() },
                )
                Text(
                    question.body,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.padding(top = Spacing.xs),
                )
            }
            Text(
                question.emoji,
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(start = Spacing.sm)
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = Spacing.md),
            horizontalArrangement = Arrangement.spacedBy(Spacing.sm, Alignment.End),
        ) {
            FartButton(
                text = question.dismiss,
                onClick = onDismiss,
                variant = ButtonVariant.Text,
                size = ButtonSize.Small,
                enabled = !question.busy,
            )
            FartButton(
                text = question.confirm,
                onClick = onConfirm,
                variant = ButtonVariant.Tonal,
                size = ButtonSize.Small,
                loading = question.busy,
            )
        }
    }
}

private val CardShape = RoundedCornerShape(20.dp)
private val BarShape = RoundedCornerShape(2.dp)
private val FadeBarHeight = 3.dp
private const val DISMISS_DRAG_PX = 120f

@Preview
@Composable
private fun LoggedCardPreview() = FartMapTheme {
    LoggedCard(
        avatar = avatarArt("avatar_free_bean"),
        line = "Dropped. Nature is healing.", // strings-ok: preview
        detail = "Stinky · Public", // strings-ok: preview
        viewLabel = "View", // strings-ok: preview
        onView = {},
        onDismiss = {},
        autoHideMs = 5_000,
    )
}

@Preview
@Composable
private fun LoggedCardOfflinePreview() = FartMapTheme {
    LoggedCard(
        avatar = avatarArt("avatar_free_bean"),
        line = "Queued. It'll post when you're back online.", // strings-ok: preview
        detail = "Stinky · Public", // strings-ok: preview
        viewLabel = "View", // strings-ok: preview
        onView = {},
        onDismiss = {},
        offline = true,
        autoHideMs = 5_000,
    )
}

@Preview
@Composable
private fun LoggedCardQuestionPreview() = FartMapTheme {
    LoggedCard(
        avatar = avatarArt("avatar_free_bean"),
        line = "Logged. The world felt it.", // strings-ok: preview
        detail = "Your first one. Welcome to the map.", // strings-ok: preview
        viewLabel = "View", // strings-ok: preview
        onView = {},
        onDismiss = {},
        question = LoggedCardQuestion(
            emoji = "🔔",
            title = "Want to know when someone reacts?", // strings-ok: preview
            body = "We'll nudge you when someone reacts to your fart. That's it, no spam.", // strings-ok: preview
            confirm = "Ping me", // strings-ok: preview
            dismiss = "Not now", // strings-ok: preview
        ),
    )
}

@Preview
@Composable
private fun LoggedCardLinkingPreview() = FartMapTheme {
    LoggedCard(
        avatar = avatarArt("avatar_free_bean"),
        line = "Silent but legendary.", // strings-ok: preview
        detail = "Stinky · Public", // strings-ok: preview
        viewLabel = "View", // strings-ok: preview
        onView = {},
        onDismiss = {},
        question = LoggedCardQuestion(
            emoji = "🔗",
            title = "Keep this one forever?", // strings-ok: preview
            body = "You're a guest. Link Google and your farts survive a lost or new phone.", // strings-ok: preview
            confirm = "Link Google", // strings-ok: preview
            dismiss = "Not now", // strings-ok: preview
            busy = true,
        ),
    )
}
