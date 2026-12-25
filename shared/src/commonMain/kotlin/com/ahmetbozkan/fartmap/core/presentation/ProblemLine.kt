package com.ahmetbozkan.fartmap.core.presentation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.ahmetbozkan.fartmap.core.design.Spacing
import com.ahmetbozkan.fartmap.core.design.components.Notice

/**
 * The line above a first-run page's button that says why the last try failed; it stays until the next one. Keep it
 * composed with a null [text], so a screen reader announces the line when it appears.
 */
@Composable
internal fun ProblemLine(text: String?, isOffline: Boolean, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().semantics { liveRegion = LiveRegionMode.Polite }) {
        if (text != null) {
            Notice(
                text = text,
                icon = if (isOffline) OFFLINE_ICON else FAILED_ICON,
                outline = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(bottom = Spacing.md),
            )
        }
    }
}

private const val OFFLINE_ICON = "📡" // strings-ok: a decorative glyph, not text
private const val FAILED_ICON = "💨" // strings-ok: a decorative glyph, not text
