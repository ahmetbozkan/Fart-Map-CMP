package com.ahmetbozkan.fartmap.core.presentation.share

import android.graphics.Bitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import java.io.ByteArrayOutputStream

// PNG is lossless, so the quality argument is ignored.
private const val PNG_QUALITY = 100

internal actual fun ImageBitmap.encodePng(): ByteArray? = ByteArrayOutputStream().use { out ->
    if (asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, PNG_QUALITY, out)) out.toByteArray() else null
}
