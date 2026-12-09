package com.ahmetbozkan.fartmap.core.design.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ahmetbozkan.fartmap.core.design.FartMap
import com.ahmetbozkan.fartmap.core.design.FlavorColors
import com.ahmetbozkan.fartmap.core.design.NumericFamily
import com.ahmetbozkan.fartmap.core.design.PillShape
import com.ahmetbozkan.fartmap.core.design.Spacing
import com.ahmetbozkan.fartmap.core.design.displayCaps
import com.ahmetbozkan.fartmap.resources.Res
import com.ahmetbozkan.fartmap.resources.component_flavor_description
import com.ahmetbozkan.fartmap.resources.component_intensity_meter
import com.ahmetbozkan.fartmap.resources.log_flavor_1
import com.ahmetbozkan.fartmap.resources.log_flavor_2
import com.ahmetbozkan.fartmap.resources.log_flavor_3
import com.ahmetbozkan.fartmap.resources.log_flavor_4
import com.ahmetbozkan.fartmap.resources.log_flavor_5
import com.ahmetbozkan.fartmap.resources.log_intensity_max
import com.ahmetbozkan.fartmap.resources.log_intensity_min
import com.ahmetbozkan.fartmap.resources.log_intensity_value
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import kotlin.math.roundToInt

private val StepperShape = RoundedCornerShape(12.dp)
private val StepperHeight = 56.dp
private val TrackHeight = 6.dp
private val MeterBarHeight = 8.dp

private val flavorEmoji = listOf("🌸", "🤔", "🧀", "☣️", "💀")
private val flavorNames = listOf(
    Res.string.log_flavor_1,
    Res.string.log_flavor_2,
    Res.string.log_flavor_3,
    Res.string.log_flavor_4,
    Res.string.log_flavor_5,
)

/** Ink on a flavor-colored fill: every flavor is a light neon, so the near-black background reads on all five. */
@Composable
private fun flavorInk(): Color = MaterialTheme.colorScheme.background

/** Emoji for flavor [step] (1..5, clamped). */
fun flavorEmoji(step: Int): String = flavorEmoji[ComponentMath.flavorStep(step) - 1]

/** Name for flavor [step] (1..5, clamped): Fresh, Hmm, Stinky, Toxic, Lethal. */
fun flavorName(step: Int): StringResource = flavorNames[ComponentMath.flavorStep(step) - 1]

/**
 * A flavor badge (`c-badge`): emoji plus caps name on the flavor color, never color alone. [outline] is the hollow
 * variant; [text] overrides the label (e.g. "⚡ 8/10 loud" on the secondary color via [color]).
 */
@Composable
fun FlavorBadge(
    step: Int,
    modifier: Modifier = Modifier,
    outline: Boolean = false,
    text: String? = null,
    color: Color? = null,
) {
    val tint = color ?: FartMap.flavor.forStep(step)
    val label = text ?: "${flavorEmoji(step)} ${stringResource(flavorName(step))}"
    Text(
        text = label.displayCaps(),
        style = TextStyle(fontFamily = NumericFamily, fontWeight = FontWeight.ExtraBold, fontSize = 11.sp),
        color = if (outline) tint else flavorInk(),
        modifier = modifier
            .then(if (outline) Modifier.border(1.dp, tint, PillShape) else Modifier.background(tint, PillShape))
            .padding(horizontal = Spacing.sm + 2.dp, vertical = 3.dp),
    )
}

/** The five-step flavor picker (`c-stepper`). The default selection is the caller's (Stinky on Log a fart). */
@Composable
fun FlavorStepper(
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    Row(modifier = modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        for (step in 1..FlavorColors.FLAVOR_STEPS) {
            val isSelected = step == ComponentMath.flavorStep(selected)
            val tint = FartMap.flavor.forStep(step)
            val name = stringResource(flavorName(step))
            val description = stringResource(
                Res.string.component_flavor_description,
                name,
                step,
                FlavorColors.FLAVOR_STEPS
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = StepperHeight)
                    .background(if (isSelected) tint else colors.surfaceContainerHigh, StepperShape)
                    .border(1.dp, if (isSelected) tint else colors.outlineVariant, StepperShape)
                    .clip(StepperShape)
                    .selectable(selected = isSelected, role = Role.RadioButton, onClick = { onSelect(step) })
                    .clearAndSetSemantics { contentDescription = description }
                    .padding(vertical = Spacing.sm),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(flavorEmoji(step), style = TextStyle(fontSize = 20.sp))
                Text(
                    text = name,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = if (isSelected) flavorInk() else colors.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

/**
 * The intensity slider (`c-slider`), Whisper → Thunderclap, [percent] 0..100. The track fills with the flavor
 * gradient; the screen reader gets the percentage with both ends named.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IntensitySlider(
    percent: Int,
    onChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val flavor = FartMap.flavor
    val value = percent.coerceIn(0, 100)
    val spoken = stringResource(Res.string.log_intensity_value, value)
    Column(modifier = modifier.fillMaxWidth()) {
        Slider(
            value = value / 100f,
            onValueChange = { onChange((it * 100).roundToInt()) },
            modifier = Modifier.fillMaxWidth().semantics { stateDescription = spoken },
            thumb = {
                Box(Modifier.size(28.dp).background(colors.onSurface, CircleShape))
            },
            track = { state ->
                // The gradient spans the whole track and the fill reveals it, so 20 % still reads fresh, not lethal.
                val brush = Brush.horizontalGradient(listOf(flavor.fresh, flavor.stinky, flavor.lethal))
                val empty = colors.surfaceContainerHighest
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(TrackHeight)
                        .clip(PillShape)
                        .drawBehind {
                            drawRect(empty)
                            clipRect(right = size.width * state.value.coerceIn(0f, 1f)) { drawRect(brush) }
                        },
                )
            },
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                stringResource(Res.string.log_intensity_min),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant
            )
            Text(
                stringResource(Res.string.log_intensity_max),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant
            )
        }
    }
}

/** The read-only intensity meter (`c-meter`) on the detail sheet: [percent] lights up to 10 bars in the flavor color. */
@Composable
fun IntensityMeter(
    percent: Int,
    flavorStep: Int,
    modifier: Modifier = Modifier,
) {
    val lit = ComponentMath.litBars(percent)
    val tint = FartMap.flavor.forStep(flavorStep)
    val off = MaterialTheme.colorScheme.surfaceContainerHighest
    val description = stringResource(Res.string.component_intensity_meter, lit, ComponentMath.METER_BARS)
    Row(
        modifier = modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = description },
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        repeat(ComponentMath.METER_BARS) { index ->
            Box(
                Modifier.weight(
                    1f
                ).height(MeterBarHeight).background(if (index < lit) tint else off, RoundedCornerShape(2.dp)),
            )
        }
    }
}
