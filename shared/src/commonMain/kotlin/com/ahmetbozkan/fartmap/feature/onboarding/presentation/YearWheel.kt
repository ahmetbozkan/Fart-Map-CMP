package com.ahmetbozkan.fartmap.feature.onboarding.presentation

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ahmetbozkan.fartmap.core.design.Glow
import com.ahmetbozkan.fartmap.core.design.displayCaps
import com.ahmetbozkan.fartmap.core.design.neonGlow
import com.ahmetbozkan.fartmap.resources.Res
import com.ahmetbozkan.fartmap.resources.age_gate_hint
import com.ahmetbozkan.fartmap.resources.age_gate_not_chosen
import com.ahmetbozkan.fartmap.resources.age_gate_year
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * A snapping wheel of [years]; null is the neutral entry. What stands in the middle counts at once, also while it still
 * rolls, so the highlighted year is always the one the button sends. For a screen reader it is one adjustable control
 * that moves a single entry per swipe.
 */
@Composable
internal fun YearWheel(
    years: List<Int?>,
    year: Int?,
    onYearChange: (Int?) -> Unit,
    enabled: Boolean,
    visibleRows: Int,
    modifier: Modifier = Modifier,
) {
    // [year] only says where the list opens. Not saveable: the position is the birth year, which must not reach the
    // system's saved state.
    val list = remember { LazyListState(firstVisibleItemIndex = years.indexOf(year).coerceAtLeast(0)) }
    var isFocused by remember { mutableStateOf(false) }
    val rowHeight = with(LocalDensity.current) { RowTextHeight.toDp() }.coerceAtLeast(MinRowHeight)
    val centered by remember(list, years) { derivedStateOf { list.centeredIndex().coerceIn(years.indices) } }
    val currentOnYearChange by rememberUpdatedState(onYearChange)
    LaunchedEffect(list, years) { snapshotFlow { years[centered] }.collect { currentOnYearChange(it) } }

    Box(
        modifier = modifier
            .width(WheelWidth)
            .height(rowHeight * visibleRows)
            .wheelKeys(years, centered, enabled, list)
            .onFocusChanged { isFocused = it.isFocused }
            .focusable(enabled)
            .wheelSemantics(years, centered, enabled, list),
        contentAlignment = Alignment.Center,
    ) {
        CenterFrame(isChosen = years[centered] != null, isFocused = isFocused, height = rowHeight)
        LazyColumn(
            state = list,
            flingBehavior = rememberSnapFlingBehavior(list),
            userScrollEnabled = enabled,
            contentPadding = PaddingValues(vertical = rowHeight * (visibleRows / 2)),
        ) {
            itemsIndexed(years) { index, entry -> YearRow(entry, abs(index - centered), rowHeight) }
        }
    }
}

/** The first visible item sits on the middle row, because the padding above is exactly half the wheel. */
private fun LazyListState.centeredIndex(): Int {
    val rowSize = layoutInfo.visibleItemsInfo.firstOrNull()?.size ?: 0
    val isPastHalf = rowSize > 0 && firstVisibleItemScrollOffset * 2 > rowSize
    return firstVisibleItemIndex + if (isPastHalf) 1 else 0
}

/** Up and down move one entry, for people with a keyboard. */
@Composable
private fun Modifier.wheelKeys(years: List<Int?>, centered: Int, enabled: Boolean, list: LazyListState): Modifier {
    val scope = rememberCoroutineScope()
    return onKeyEvent { event ->
        val step = when (event.key) {
            Key.DirectionUp -> -1
            Key.DirectionDown -> 1
            else -> 0
        }
        val target = centered + step
        val moves = enabled && step != 0 && event.type == KeyEventType.KeyDown && target in years.indices
        if (moves) scope.launch { list.scrollToItem(target) }
        moves
    }
}

@Composable
private fun Modifier.wheelSemantics(years: List<Int?>, centered: Int, enabled: Boolean, list: LazyListState): Modifier {
    val scope = rememberCoroutineScope()
    val name = stringResource(Res.string.age_gate_hint)
    val value = years[centered]?.toString() ?: stringResource(Res.string.age_gate_not_chosen)
    return clearAndSetSemantics {
        contentDescription = name
        stateDescription = value
        progressBarRangeInfo = ProgressBarRangeInfo(
            current = centered.toFloat(),
            range = 0f..years.lastIndex.toFloat(),
            steps = (years.size - 2).coerceAtLeast(0),
        )
        if (enabled) {
            setProgress { target ->
                val index = target.roundToInt().coerceIn(years.indices)
                scope.launch { list.scrollToItem(index) }
                index != centered
            }
        } else {
            disabled()
        }
    }
}

@Composable
private fun CenterFrame(isChosen: Boolean, isFocused: Boolean, height: Dp) {
    val colors = MaterialTheme.colorScheme
    val frame = Modifier.fillMaxWidth().height(height)
    Box(
        if (isChosen) {
            frame
                .neonGlow(colors.primary, FrameShape, Glow.md)
                .background(colors.surfaceContainer, FrameShape)
                .border(2.dp, if (isFocused) colors.onSurface else colors.primary, FrameShape)
        } else {
            frame.border(2.dp, if (isFocused) colors.onSurface else colors.outline, FrameShape)
        },
    )
}

@Composable
private fun YearRow(year: Int?, distance: Int, height: Dp) {
    val colors = MaterialTheme.colorScheme
    val type = MaterialTheme.typography
    val isCentered = distance == 0
    Box(Modifier.fillMaxWidth().height(height), contentAlignment = Alignment.Center) {
        Text(
            text = year?.toString() ?: stringResource(Res.string.age_gate_year).displayCaps(),
            style = if (isCentered && year != null) type.displaySmall else type.headlineMedium,
            color = when {
                !isCentered -> colors.onSurfaceVariant
                year == null -> colors.onSurface
                else -> colors.primary
            },
            maxLines = 1,
            modifier = Modifier.alpha(if (distance <= 1) 1f else FAR_ALPHA),
        )
    }
}

private val WheelWidth = 232.dp
private val MinRowHeight = 56.dp
private val RowTextHeight = 52.sp
private val FrameShape = RoundedCornerShape(16.dp)
private const val FAR_ALPHA = 0.45f
