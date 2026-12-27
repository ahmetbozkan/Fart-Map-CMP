package com.ahmetbozkan.fartmap.core.presentation.share

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ahmetbozkan.fartmap.core.design.DisplayFamily
import com.ahmetbozkan.fartmap.core.design.FartMap
import com.ahmetbozkan.fartmap.core.design.FartMapTheme
import com.ahmetbozkan.fartmap.core.design.NumericFamily
import com.ahmetbozkan.fartmap.core.design.PillShape
import com.ahmetbozkan.fartmap.core.design.components.ArtContent
import com.ahmetbozkan.fartmap.core.design.components.AvatarArt
import com.ahmetbozkan.fartmap.core.design.components.avatarArt
import com.ahmetbozkan.fartmap.core.design.components.flavorName
import com.ahmetbozkan.fartmap.core.design.displayCaps
import com.ahmetbozkan.fartmap.core.design.neonGlow
import com.ahmetbozkan.fartmap.core.domain.share.ShareCardContent
import com.ahmetbozkan.fartmap.core.presentation.fart.IntensityWord
import com.ahmetbozkan.fartmap.core.presentation.fart.label
import com.ahmetbozkan.fartmap.resources.Res
import com.ahmetbozkan.fartmap.resources.map_detail_no_words
import com.ahmetbozkan.fartmap.resources.share_card_caption
import com.ahmetbozkan.fartmap.resources.share_card_date
import com.ahmetbozkan.fartmap.resources.share_card_description
import com.ahmetbozkan.fartmap.resources.share_card_dropped_by
import com.ahmetbozkan.fartmap.resources.share_card_month_1
import com.ahmetbozkan.fartmap.resources.share_card_month_10
import com.ahmetbozkan.fartmap.resources.share_card_month_11
import com.ahmetbozkan.fartmap.resources.share_card_month_12
import com.ahmetbozkan.fartmap.resources.share_card_month_2
import com.ahmetbozkan.fartmap.resources.share_card_month_3
import com.ahmetbozkan.fartmap.resources.share_card_month_4
import com.ahmetbozkan.fartmap.resources.share_card_month_5
import com.ahmetbozkan.fartmap.resources.share_card_month_6
import com.ahmetbozkan.fartmap.resources.share_card_month_7
import com.ahmetbozkan.fartmap.resources.share_card_month_8
import com.ahmetbozkan.fartmap.resources.share_card_month_9
import com.ahmetbozkan.fartmap.resources.share_card_percent
import com.ahmetbozkan.fartmap.resources.share_card_stores
import com.ahmetbozkan.fartmap.resources.share_card_streak
import com.ahmetbozkan.fartmap.resources.share_card_tagline
import com.ahmetbozkan.fartmap.resources.share_card_wordmark
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

private val MapHeight = 380.dp
private val MarkerSize = 112.dp
private val MarkerRing = 4.dp
private const val CAPTION_MAX_LINES = 4

/**
 * The share card (`share-fart` screens/share-card.md, `mockups/share-card.html`), laid out at [ShareCardSpec.Width] ×
 * [ShareCardSpec.Height]. It is only ever drawn into the share image (see [ShareCardImage]). [mapRotation] turns the
 * made-up map pattern; it never comes from where the fart was logged.
 */
@Composable
fun ShareCard(
    content: ShareCardContent,
    mapRotation: Float,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val tint = FartMap.flavor.forStep(content.flavorStep)
    val word = stringResource(IntensityWord.of(content.intensityPercent).label())
    val flavor = stringResource(flavorName(content.flavorStep))
    val description = stringResource(Res.string.share_card_description, word, flavor, content.displayName)
    Box(
        modifier = modifier
            .size(ShareCardSpec.Width, ShareCardSpec.Height)
            .background(Brush.verticalGradient(listOf(colors.surfaceContainerLow, colors.background)))
            .clearAndSetSemantics { contentDescription = description },
    ) {
        MadeUpMap(
            rotation = mapRotation,
            modifier = Modifier.fillMaxWidth().height(MapHeight),
        )
        Column(modifier = Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            CardTopRow(content)
            Spacer(Modifier.height(70.dp))
            Marker(avatar = avatarArt(content.avatarId), tint = tint)
            Spacer(Modifier.height(44.dp))
            BasicText(
                text = word.displayCaps(),
                maxLines = 1,
                autoSize = TextAutoSize.StepBased(minFontSize = 28.sp, maxFontSize = 52.sp),
                style = TextStyle(
                    color = tint,
                    fontFamily = DisplayFamily,
                    fontWeight = FontWeight.Black,
                    textAlign = TextAlign.Center,
                ),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
            )
            Spacer(Modifier.height(14.dp))
            GradientMeter(percent = content.intensityPercent, modifier = Modifier.padding(horizontal = 44.dp))
            Spacer(Modifier.height(14.dp))
            FlavorRow(flavor = flavor, step = content.flavorStep, percent = content.intensityPercent, tint = tint)
            Spacer(Modifier.height(22.dp))
            Caption(content.caption)
            Spacer(Modifier.height(12.dp))
            DroppedBy(content.displayName)
            if (content.showStreak) {
                Spacer(Modifier.height(12.dp))
                StreakChip(content.streakDays)
            }
            Spacer(Modifier.weight(1f))
            CardFooter()
        }
    }
}

@Composable
private fun CardTopRow(content: ShareCardContent) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = 22.dp, end = 22.dp, top = 22.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(Res.string.share_card_wordmark).displayCaps(),
            color = colors.primary,
            fontFamily = DisplayFamily,
            fontWeight = FontWeight.Black,
            fontSize = 22.sp,
        )
        Text(
            text = stringResource(
                Res.string.share_card_date,
                stringResource(monthNames[content.day.month.ordinal]),
                content.day.day,
            ),
            color = colors.onSurfaceVariant,
            fontFamily = NumericFamily,
            style = MaterialTheme.typography.labelMedium,
        )
    }
}

@Composable
private fun Marker(avatar: AvatarArt, tint: Color) {
    val colors = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .size(MarkerSize)
            .neonGlow(color = tint, shape = CircleShape, radius = 28.dp, alpha = 0.7f)
            .clip(CircleShape)
            .background(colors.surfaceContainerHigh)
            .border(MarkerRing, tint, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        ArtContent(avatar, pictureSize = MarkerSize - MarkerRing * 2, glyphSize = 60.sp)
    }
}

@Composable
private fun GradientMeter(percent: Int, modifier: Modifier = Modifier) {
    val flavor = FartMap.flavor
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    val stops = listOf(flavor.forStep(FLAVOR_LOW), flavor.forStep(FLAVOR_MID), flavor.forStep(FLAVOR_TOP))
    val fill = Brush.horizontalGradient(stops)
    Canvas(modifier = modifier.fillMaxWidth().height(12.dp)) {
        val radius = CornerRadius(size.height / 2)
        drawRoundRect(color = track, cornerRadius = radius)
        drawRoundRect(
            brush = fill,
            size = Size(size.width * percent.coerceIn(0, PERCENT_MAX) / PERCENT_MAX.toFloat(), size.height),
            cornerRadius = radius,
        )
    }
}

@Composable
private fun FlavorRow(flavor: String, step: Int, percent: Int, tint: Color) {
    val colors = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier
                .clip(PillShape)
                .background(tint.copy(alpha = CHIP_FILL_ALPHA))
                .border(1.dp, tint, PillShape)
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                repeat(FLAVOR_TOP) { index ->
                    Box(
                        Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(if (index < step) tint else colors.surfaceContainerHighest),
                    )
                }
            }
            Text(text = flavor, color = tint, style = MaterialTheme.typography.labelLarge)
        }
        Text(
            text = stringResource(Res.string.share_card_percent, percent),
            color = colors.onSurfaceVariant,
            fontFamily = NumericFamily,
            style = MaterialTheme.typography.labelLarge,
        )
    }
}

@Composable
private fun Caption(caption: String?) {
    val colors = MaterialTheme.colorScheme
    Text(
        text = caption?.let { stringResource(Res.string.share_card_caption, it) }
            ?: stringResource(Res.string.map_detail_no_words),
        color = if (caption != null) colors.onSurface else colors.onSurfaceVariant,
        fontStyle = if (caption != null) FontStyle.Normal else FontStyle.Italic,
        fontWeight = FontWeight.SemiBold,
        fontSize = 19.sp,
        lineHeight = 26.sp,
        textAlign = TextAlign.Center,
        maxLines = CAPTION_MAX_LINES,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 30.dp),
    )
}

@Composable
private fun DroppedBy(name: String) {
    val colors = MaterialTheme.colorScheme
    val template = stringResource(Res.string.share_card_dropped_by, name)
    val start = template.indexOf(name)
    val text = buildAnnotatedString {
        append(template)
        if (start >= 0) addStyle(SpanStyle(color = colors.onSurface), start, start + name.length)
    }
    Text(
        text = text,
        color = colors.onSurfaceVariant,
        style = MaterialTheme.typography.titleSmall,
        textAlign = TextAlign.Center,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = Modifier.padding(horizontal = 24.dp),
    )
}

@Composable
private fun StreakChip(days: Int) {
    val colors = MaterialTheme.colorScheme
    Text(
        text = pluralStringResource(Res.plurals.share_card_streak, days, days),
        color = colors.onSecondaryContainer,
        style = MaterialTheme.typography.labelLarge,
        modifier = Modifier
            .clip(PillShape)
            .background(colors.secondaryContainer)
            .padding(horizontal = 14.dp, vertical = 6.dp),
    )
}

@Composable
private fun CardFooter() {
    val colors = MaterialTheme.colorScheme
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        HorizontalDivider(color = colors.outlineVariant)
        Spacer(Modifier.height(16.dp))
        Text(
            text = stringResource(Res.string.share_card_tagline),
            color = colors.onSurface,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 15.sp,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = stringResource(Res.string.share_card_stores),
            color = colors.onSurfaceVariant,
            style = MaterialTheme.typography.labelMedium,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(22.dp))
    }
}

/** A made-up street pattern: fixed shapes in the 360 × 380 design box, turned by [rotation]. No real geography. */
@Composable
private fun MadeUpMap(rotation: Float, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val roadColor = colors.outline.copy(alpha = MAP_ALPHA)
    val block = colors.surfaceContainerHigh.copy(alpha = MAP_ALPHA)
    val blockEdge = colors.outlineVariant.copy(alpha = MAP_ALPHA)
    val dash = colors.surfaceContainerLow
    Canvas(modifier = modifier) {
        val sx = size.width / DESIGN_W
        val sy = size.height / DESIGN_H
        rotate(degrees = rotation) {
            for (b in mapBlocks) {
                val topLeft = Offset(b.left * sx, b.top * sy)
                val blockSize = Size(b.width * sx, b.height * sy)
                val corner = CornerRadius(BLOCK_CORNER * sx)
                drawRoundRect(color = block, topLeft = topLeft, size = blockSize, cornerRadius = corner)
                drawRoundRect(
                    color = blockEdge,
                    topLeft = topLeft,
                    size = blockSize,
                    cornerRadius = corner,
                    style = Stroke(width = 1.dp.toPx()),
                )
            }
            mapRoads.forEachIndexed { index, road ->
                val path = Path().apply {
                    moveTo(road.start.x * sx, road.start.y * sy)
                    cubicTo(
                        road.control1.x * sx,
                        road.control1.y * sy,
                        road.control2.x * sx,
                        road.control2.y * sy,
                        road.end.x * sx,
                        road.end.y * sy,
                    )
                }
                drawPath(path, color = roadColor, style = Stroke(width = 7.dp.toPx(), cap = StrokeCap.Round))
                if (index < DASHED_ROADS) {
                    drawPath(path, color = dash, style = Stroke(width = 2.dp.toPx()))
                }
            }
        }
    }
}

private const val DESIGN_W = 360f
private const val DESIGN_H = 380f
private const val DASHED_ROADS = 3

private const val FLAVOR_LOW = 1
private const val FLAVOR_MID = 3
private const val FLAVOR_TOP = 5
private const val PERCENT_MAX = 100
private const val CHIP_FILL_ALPHA = 0.18f
private const val MAP_ALPHA = 0.55f
private const val BLOCK_CORNER = 6f

// Blocks in the design box (left, top, width, height).
private val mapBlocks = listOf(
    Rect(Offset(20f, 150f), Size(60f, 40f)),
    Rect(Offset(140f, 60f), Size(70f, 50f)),
    Rect(Offset(200f, 180f), Size(90f, 45f)),
    Rect(Offset(40f, 300f), Size(80f, 50f)),
    Rect(Offset(290f, 300f), Size(60f, 40f)),
    Rect(Offset(150f, 250f), Size(50f, 35f)),
)

private data class Road(val start: Offset, val control1: Offset, val control2: Offset, val end: Offset)

// Cubic roads in the design box.
private val mapRoads = listOf(
    Road(Offset(-20f, 120f), Offset(80f, 90f), Offset(160f, 160f), Offset(380f, 110f)),
    Road(Offset(60f, -10f), Offset(90f, 120f), Offset(70f, 240f), Offset(120f, 400f)),
    Road(Offset(-10f, 260f), Offset(120f, 230f), Offset(240f, 300f), Offset(380f, 250f)),
    Road(Offset(250f, -10f), Offset(230f, 140f), Offset(300f, 260f), Offset(270f, 400f)),
    Road(Offset(-10f, 40f), Offset(120f, 50f), Offset(250f, 60f), Offset(380f, 70f)),
)

private val monthNames: List<StringResource> = listOf(
    Res.string.share_card_month_1,
    Res.string.share_card_month_2,
    Res.string.share_card_month_3,
    Res.string.share_card_month_4,
    Res.string.share_card_month_5,
    Res.string.share_card_month_6,
    Res.string.share_card_month_7,
    Res.string.share_card_month_8,
    Res.string.share_card_month_9,
    Res.string.share_card_month_10,
    Res.string.share_card_month_11,
    Res.string.share_card_month_12,
)

private val previewCard = ShareCardContent(
    avatarId = "avatar_free_bean",
    flavorStep = 4,
    intensityPercent = 72,
    caption = "Elevator. 14th floor. Doors open on 9. I stayed in.",
    displayName = "GassyRaccoon",
    streakDays = 12,
    day = LocalDate(2026, 12, 19),
)

@Preview
@Composable
private fun ShareCardFullPreview() = FartMapTheme { ShareCard(previewCard, mapRotation = 0f) }

@Preview
@Composable
private fun ShareCardNoCaptionPreview() = FartMapTheme {
    ShareCard(previewCard.copy(flavorStep = 1, intensityPercent = 8, caption = null, streakDays = 1), mapRotation = 18f)
}

@Preview
@Composable
private fun ShareCardLongPreview() = FartMapTheme {
    ShareCard(
        previewCard.copy(
            flavorStep = 5,
            intensityPercent = 96,
            caption = "Wrote this whole caption at a wedding during the vows because the moment needed to be " +
                "documented for history and the groom's uncle definitely felt it first, then the flower girl",
            displayName = "WindowShakerSupreme",
            streakDays = 230,
        ),
        mapRotation = -12f,
    )
}
