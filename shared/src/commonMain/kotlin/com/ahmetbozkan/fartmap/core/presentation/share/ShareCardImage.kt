package com.ahmetbozkan.fartmap.core.presentation.share

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.ahmetbozkan.fartmap.core.domain.share.ShareCardContent
import com.ahmetbozkan.fartmap.core.observability.AppError
import com.ahmetbozkan.fartmap.core.observability.AppResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first

/** The card's layout size; drawn at [ShareCardSpec.SCALE]× it is the 1080 × 1920 PNG. */
object ShareCardSpec {
    val Width = 360.dp
    val Height = 640.dp
    const val SCALE = 3f
    const val WIDTH_PX = 1080
    const val HEIGHT_PX = 1920
}

/** Holds the recorded card so it can be turned into the 1080 × 1920 share image. */
@Stable
class ShareCardCaptureState internal constructor(internal val layer: GraphicsLayer) {
    /** The [ShareCardImage] `drawTag` the layer last recorded; null before the first draw (the layer is empty). */
    internal val lastDrawnTag = MutableStateFlow<Int?>(null)

    /**
     * The card as a PNG, ready for [com.ahmetbozkan.fartmap.core.platform.ShareSheet]. Waits until the layer holds a
     * draw tagged [drawTag], so a capture never reads an empty layer or the previous content; a failed encode is
     * [AppError.Unknown].
     */
    suspend fun capturePng(drawTag: Int): AppResult<ByteArray> {
        lastDrawnTag.first { it == drawTag }
        val png = layer.toImageBitmap().encodePng()
        return if (png != null) AppResult.Success(png) else AppResult.Failure(AppError.Unknown)
    }
}

@Composable
fun rememberShareCardCaptureState(): ShareCardCaptureState {
    val layer = rememberGraphicsLayer()
    return remember(layer) { ShareCardCaptureState(layer) }
}

/**
 * [drawTag] names what is drawn (the share preview passes its render attempt); each draw records it in [state].
 * The [ShareCard] laid out at exactly [ShareCardSpec.WIDTH_PX] × [ShareCardSpec.HEIGHT_PX] pixels whatever the device
 * density or font scale, recorded into [state] at that size, and drawn scaled to fit this 9:16 box. So the preview
 * shows exactly the image that gets shared.
 */
@Composable
fun ShareCardImage(
    content: ShareCardContent,
    mapRotation: Float,
    state: ShareCardCaptureState,
    modifier: Modifier = Modifier,
    drawTag: Int = 0,
) {
    val fullSize = IntSize(ShareCardSpec.WIDTH_PX, ShareCardSpec.HEIGHT_PX)
    Box(
        modifier = modifier
            .aspectRatio(ShareCardSpec.WIDTH_PX.toFloat() / ShareCardSpec.HEIGHT_PX)
            .drawWithContent {
                state.layer.record(size = fullSize) { this@drawWithContent.drawContent() }
                state.lastDrawnTag.value = drawTag
                scale(scale = size.width / fullSize.width, pivot = Offset.Zero) { drawLayer(state.layer) }
            },
    ) {
        CompositionLocalProvider(LocalDensity provides Density(ShareCardSpec.SCALE, fontScale = 1f)) {
            ShareCard(
                content = content,
                mapRotation = mapRotation,
                modifier = Modifier.layout { measurable, constraints ->
                    val placeable = measurable.measure(Constraints.fixed(fullSize.width, fullSize.height))
                    layout(constraints.maxWidth, constraints.maxHeight) { placeable.place(0, 0) }
                },
            )
        }
    }
}

/** Encodes a captured card as PNG bytes (Android `Bitmap.compress`, iOS Skia); null when the encoder fails. */
internal expect fun ImageBitmap.encodePng(): ByteArray?
