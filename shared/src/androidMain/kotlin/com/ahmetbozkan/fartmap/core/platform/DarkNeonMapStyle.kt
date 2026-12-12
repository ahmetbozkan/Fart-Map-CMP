package com.ahmetbozkan.fartmap.core.platform

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.ahmetbozkan.fartmap.core.design.FartMapColors

/**
 * The Google Maps style JSON of the dark neon map (`screens/map.md`, `mockups/map.html`), built from the Neon Gas tokens
 * so the map and the UI share one palette: near-black land, dim green-grey streets, deep teal water, dark green parks,
 * quiet labels. Business POIs and transit are hidden; markers are the only bright things on the map.
 */
internal fun darkNeonStyle(): String {
    val c = FartMapColors
    val rules = listOf(
        rule(element = "geometry", color = c.surfaceContainerLow),
        rule(element = "labels.text.fill", color = c.onSurfaceVariant),
        rule(element = "labels.text.stroke", color = c.background),
        rule(element = "labels.icon", visibility = "off"),
        rule(feature = "administrative", element = "geometry.stroke", color = c.outline),
        rule(feature = "landscape.natural", element = "geometry", color = c.surfaceContainerLow),
        rule(feature = "poi", visibility = "off"),
        rule(feature = "poi.park", visibility = "on"),
        rule(feature = "poi.park", element = "geometry", color = c.primaryContainer.dim()),
        rule(feature = "poi.park", element = "labels", visibility = "off"),
        rule(feature = "road", element = "geometry", color = c.surfaceVariant),
        rule(feature = "road", element = "geometry.stroke", color = c.background),
        rule(feature = "road.highway", element = "geometry", color = c.outlineVariant),
        rule(feature = "road.arterial", element = "geometry", color = c.surfaceBright),
        rule(feature = "transit", visibility = "off"),
        rule(feature = "water", element = "geometry", color = c.tertiaryContainer.dim()),
        rule(feature = "water", element = "labels.text.fill", color = c.onSurfaceVariant),
    )
    return rules.joinToString(separator = ",", prefix = "[", postfix = "]")
}

private const val DIM = 0.6f

/** A token darkened toward black, for map areas that must stay behind the markers. */
private fun Color.dim(): Color = copy(red = red * DIM, green = green * DIM, blue = blue * DIM)

private fun rule(feature: String? = null, element: String? = null, color: Color? = null, visibility: String? = null): String {
    val selectors = listOfNotNull(
        feature?.let { "\"featureType\":\"$it\"" },
        element?.let { "\"elementType\":\"$it\"" },
    )
    val stylers = listOfNotNull(
        color?.let { "{\"color\":\"${it.hex()}\"}" },
        visibility?.let { "{\"visibility\":\"$it\"}" },
    )
    return (selectors + "\"stylers\":[${stylers.joinToString(",")}]").joinToString(",", "{", "}")
}

private const val RGB_MASK = 0xFFFFFF
private const val RGB_HEX_DIGITS = 6

private fun Color.hex(): String = "#" + (toArgb() and RGB_MASK).toString(radix = 16).padStart(RGB_HEX_DIGITS, '0')
