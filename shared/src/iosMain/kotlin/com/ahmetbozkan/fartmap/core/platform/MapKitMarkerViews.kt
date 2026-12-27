@file:OptIn(ExperimentalForeignApi::class)

package com.ahmetbozkan.fartmap.core.platform

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import com.ahmetbozkan.fartmap.core.design.FartMapColors
import com.ahmetbozkan.fartmap.core.design.NeonFlavorColors
import com.ahmetbozkan.fartmap.core.design.NeonSemanticColors
import com.ahmetbozkan.fartmap.core.design.components.DEFAULT_AVATAR_GLYPH
import com.ahmetbozkan.fartmap.core.design.components.MapMarkerGeometry
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.useContents
import platform.CoreGraphics.CGRectMake
import platform.CoreGraphics.CGSizeMake
import platform.MapKit.MKAnnotationProtocol
import platform.MapKit.MKAnnotationView
import platform.MapKit.MKFeatureDisplayPriorityRequired
import platform.QuartzCore.kCAFilterTrilinear
import platform.UIKit.NSTextAlignmentCenter
import platform.UIKit.UIColor
import platform.UIKit.UIFont
import platform.UIKit.UIFontWeightBold
import platform.UIKit.UIFontWeightHeavy
import platform.UIKit.UIImage
import platform.UIKit.UIImageView
import platform.UIKit.UILabel
import platform.UIKit.UIView
import platform.UIKit.UIViewContentMode
import platform.UIKit.accessibilityLabel
import platform.UIKit.isAccessibilityElement

/**
 * The design-system map markers (`core/design/components/MapMarkers.kt`) drawn in UIKit for MapKit: the same tokens
 * (`FartMapColors`, flavor and semantic colors) and the same geometry ([MapMarkerGeometry]), so both platforms show one
 * look. Glows are layer shadows. Every view is centred on its point (MapKit centres an annotation view's frame).
 */
internal object MapKitMarkerViews {
    private val colors = FartMapColors
    private const val GLOW_OPACITY = 0.85f
    private const val GLOW_RADIUS_SM = 5.0
    private const val GLOW_RADIUS_MD = 8.0
    private const val STAR_OVERHANG = 6.0
    private const val TAG_PADDING = 6.0

    // MKAnnotationViewZPriority values: the you-are-here dot over everything, official landmarks over farts and
    // bubbles (matches the Android host's zIndex). 500 is MapKit's default for an unselected view.
    private const val Z_ME = 1000f
    private const val Z_OFFICIAL = 750f
    private const val Z_DEFAULT = 500f

    /** [pictures] holds the images of the avatars on the map, loaded before their markers are added. */
    fun annotationView(
        annotation: MKAnnotationProtocol,
        marker: MapMarker,
        pictures: AvatarPictures,
    ): MKAnnotationView {
        val content = content(marker.style, pictures)
        val (width, height) = content.bounds.useContents { size.width to size.height }
        return MKAnnotationView(annotation = annotation, reuseIdentifier = null).apply {
            setFrame(CGRectMake(0.0, 0.0, width, height))
            addSubview(content)
            canShowCallout = false
            displayPriority = MKFeatureDisplayPriorityRequired
            zPriority = when (marker.style) {
                MarkerStyle.Me -> Z_ME
                is MarkerStyle.Official -> Z_OFFICIAL
                else -> Z_DEFAULT
            }
            isAccessibilityElement = true
            accessibilityLabel = marker.contentDescription
            alpha = if (marker.isPending) MapMarker.PENDING_ALPHA.toDouble() else 1.0
        }
    }

    private fun content(style: MarkerStyle, pictures: AvatarPictures): UIView = when (style) {
        is MarkerStyle.Fart -> fart(style, pictures[style.avatarId])
        is MarkerStyle.Official -> official(style)
        is MarkerStyle.Cluster -> bubble(
            size = MapMarkerGeometry.cluster.pt,
            fill = colors.primary.ui(MapMarkerGeometry.CLUSTER_FILL_ALPHA),
            ring = colors.primary.ui(),
            ringWidth = MapMarkerGeometry.clusterRing.pt,
            label = style.label,
            font = UIFont.monospacedDigitSystemFontOfSize(MapMarkerGeometry.CLUSTER_SP.toDouble(), UIFontWeightBold),
        )
        is MarkerStyle.Region -> bubble(
            size = MapMarkerGeometry.regionSize(style.size).pt,
            fill = colors.primary.ui(MapMarkerGeometry.REGION_FILL_ALPHA),
            ring = colors.primary.ui(MapMarkerGeometry.REGION_RING_ALPHA),
            ringWidth = MapMarkerGeometry.regionRing.pt,
            label = style.label,
            font = UIFont.monospacedDigitSystemFontOfSize(
                MapMarkerGeometry.regionLabelSp(style.size).toDouble(),
                UIFontWeightHeavy,
            ),
        ).also { it.glow(colors.primary, GLOW_RADIUS_SM) }
        MarkerStyle.Me -> me()
    }

    /** `FartMarker`: the avatar in a flavor ring (the neutral 💨 without a [picture]); the user's own glows. */
    private fun fart(style: MarkerStyle.Fart, picture: UIImage?): UIView {
        val size = MapMarkerGeometry.marker.pt
        val ring = NeonFlavorColors.forStep(style.flavorStep)
        return circle(size, colors.surfaceContainerHigh.ui(), ring.ui(), MapMarkerGeometry.markerRing.pt).apply {
            addSubview(
                if (picture != null) {
                    pictureView(picture, size)
                } else {
                    label(
                        DEFAULT_AVATAR_GLYPH,
                        UIFont.systemFontOfSize(MapMarkerGeometry.GLYPH_SP.toDouble()),
                        size,
                        size,
                    )
                },
            )
            if (style.mine) glow(colors.primary, GLOW_RADIUS_SM)
        }
    }

    /**
     * `OfficialMarker`: gold ring and glow, ⭐ badge, the OFFICIAL tag below, and an empty band as tall as the tag above,
     * so the ring sits at the view's centre.
     */
    private fun official(style: MarkerStyle.Official): UIView {
        val g = MapMarkerGeometry
        val gold = NeonSemanticColors.official
        val ringSize = g.marker.pt
        val band = g.officialTagHeight.pt + g.officialTagGap.pt
        val tag = label(
            text = style.tag,
            font = UIFont.monospacedDigitSystemFontOfSize(g.TAG_SP.toDouble(), UIFontWeightHeavy),
            width = 0.0,
            height = g.officialTagHeight.pt,
        ).apply {
            textColor = NeonSemanticColors.onOfficial.ui()
            backgroundColor = gold.ui()
            layer.cornerRadius = g.officialTagCorner.pt
            clipsToBounds = true
            sizeToFit()
        }
        val tagWidth = tag.bounds.useContents { size.width } + 2 * TAG_PADDING
        val width = maxOf(ringSize + 2 * STAR_OVERHANG, tagWidth)
        val height = ringSize + 2 * band
        val container = UIView(frame = CGRectMake(0.0, 0.0, width, height))
        val ringX = (width - ringSize) / 2
        val ring = circle(ringSize, colors.surfaceContainerHigh.ui(), gold.ui(), g.markerRing.pt).apply {
            setFrame(CGRectMake(ringX, band, ringSize, ringSize))
            addSubview(label(style.glyph, UIFont.systemFontOfSize(g.GLYPH_SP.toDouble()), ringSize, ringSize))
            glow(gold, GLOW_RADIUS_MD)
        }
        container.addSubview(ring)
        val star =
            label(
                "⭐",
                UIFont.systemFontOfSize(g.STAR_SP.toDouble()),
                g.star.pt + STAR_OVERHANG,
                g.star.pt + STAR_OVERHANG
            )
        star.setFrame(
            CGRectMake(
                ringX + ringSize - g.star.pt,
                band - STAR_OVERHANG,
                g.star.pt + STAR_OVERHANG,
                g.star.pt + STAR_OVERHANG
            ),
        )
        container.addSubview(star)
        tag.setFrame(
            CGRectMake((width - tagWidth) / 2, band + ringSize + g.officialTagGap.pt, tagWidth, g.officialTagHeight.pt)
        )
        container.addSubview(tag)
        return container
    }

    /** `YouAreHere` without its tag: a glowing dot ringed in the background color inside a soft halo. */
    private fun me(): UIView {
        val g = MapMarkerGeometry
        val halo = g.meHalo.pt
        val dot = g.meDot.pt
        val container = circle(halo, colors.primary.ui(MapMarkerGeometry.CLUSTER_FILL_ALPHA), null, 0.0)
        val inner = circle(dot, colors.primary.ui(), colors.background.ui(), g.meRing.pt).apply {
            setFrame(CGRectMake((halo - dot) / 2, (halo - dot) / 2, dot, dot))
            glow(colors.primary, GLOW_RADIUS_MD)
        }
        container.addSubview(inner)
        return container
    }

    @Suppress("LongParameterList") // one bubble look, two callers (cluster, region) that differ in every value
    private fun bubble(
        size: Double,
        fill: UIColor,
        ring: UIColor,
        ringWidth: Double,
        label: String,
        font: UIFont
    ): UIView =
        circle(size, fill, ring, ringWidth).apply {
            addSubview(label(label, font, size, size).apply { textColor = colors.primary.ui() })
        }

    private fun circle(size: Double, fill: UIColor, ring: UIColor?, ringWidth: Double): UIView =
        UIView(frame = CGRectMake(0.0, 0.0, size, size)).apply {
            backgroundColor = fill
            layer.cornerRadius = size / 2
            if (ring != null) {
                layer.borderColor = ring.CGColor
                layer.borderWidth = ringWidth
            }
        }

    /** [picture] in the middle of a marker of [markerSize]. Trilinear: it is drawn far below its own size. */
    private fun pictureView(picture: UIImage, markerSize: Double): UIImageView {
        val side = MapMarkerGeometry.picture.pt
        val inset = (markerSize - side) / 2
        return UIImageView(frame = CGRectMake(inset, inset, side, side)).apply {
            image = picture
            contentMode = UIViewContentMode.UIViewContentModeScaleAspectFit
            layer.minificationFilter = kCAFilterTrilinear
            isAccessibilityElement = false
        }
    }

    private fun label(text: String, font: UIFont, width: Double, height: Double): UILabel =
        UILabel(frame = CGRectMake(0.0, 0.0, width, height)).apply {
            this.text = text
            this.font = font
            textAlignment = NSTextAlignmentCenter
            isAccessibilityElement = false
        }

    private fun UIView.glow(color: Color, radius: Double) {
        layer.shadowColor = color.ui().CGColor
        layer.shadowOpacity = GLOW_OPACITY
        layer.shadowRadius = radius
        layer.shadowOffset = CGSizeMake(0.0, 0.0)
    }

    private val Dp.pt: Double get() = value.toDouble()

    private fun Color.ui(alphaOverride: Float = alpha): UIColor = UIColor.colorWithRed(
        red = red.toDouble(),
        green = green.toDouble(),
        blue = blue.toDouble(),
        alpha = alphaOverride.toDouble(),
    )
}
