package app.xrtm8.athar.export

import android.content.Context
import android.graphics.Paint
import android.os.Build
import app.xrtm8.athar.model.LayerBlendMode
import app.xrtm8.athar.model.TextAlignOption
import app.xrtm8.athar.model.TextLayer
import app.xrtm8.athar.model.TextSpanStyle
import app.xrtm8.athar.typography.AtharFontManager
import app.xrtm8.athar.typography.AtharTextLayout
import app.xrtm8.athar.typography.RichTextSpanMapper
import java.util.Locale
import kotlin.math.abs

/**
 * SVG helper functions for filter defs (drop shadow + outer glow), CSS blend modes,
 * frosted/solid glass backdrops, and multi-span styled `<tspan>` serialization.
 */
internal object AtharSvgHelpers {

    fun fmt(v: Float): String = String.format(Locale.US, "%.2f", v)

    fun colorToHex(colorLong: Long): String {
        val r = ((colorLong ushr 16) and 0xFF).toString(16).padStart(2, '0')
        val g = ((colorLong ushr 8) and 0xFF).toString(16).padStart(2, '0')
        val b = (colorLong and 0xFF).toString(16).padStart(2, '0')
        return "#$r$g$b"
    }

    fun escapeXml(text: String): String =
        text.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;")

    fun toCssBlendMode(mode: LayerBlendMode): String? = when (mode) {
        LayerBlendMode.NORMAL -> null
        LayerBlendMode.MULTIPLY -> "multiply"
        LayerBlendMode.SCREEN -> "screen"
        LayerBlendMode.OVERLAY -> "overlay"
        LayerBlendMode.LIGHTEN -> "lighten"
        LayerBlendMode.DARKEN -> "darken"
    }

    fun appendLayerFilterDef(
        sb: StringBuilder,
        safeId: String,
        layer: TextLayer,
        density: Float
    ) {
        val hasShadow = layer.shadowRadius > 0f
        val hasGlow = layer.outerGlowRadius > 0f
        if (!hasShadow && !hasGlow) return

        val shadowColor = colorToHex(layer.shadowColorLong)
        val shadowAlpha = ((layer.shadowColorLong ushr 24) and 0xFF) / 255f
        if (hasShadow && !hasGlow) {
            sb.appendLine("""    <filter id="shadow_$safeId" x="-100%" y="-100%" width="300%" height="300%">""")
            sb.appendLine("""      <feDropShadow dx="${layer.shadowDx * density}" dy="${layer.shadowDy * density}" stdDeviation="${(layer.shadowRadius * density) / 2f}" flood-color="$shadowColor" flood-opacity="$shadowAlpha" />""")
            sb.appendLine("""    </filter>""")
            return
        }

        val glowColor = colorToHex(layer.outerGlowColorLong)
        val rawGlowAlpha = ((layer.outerGlowColorLong ushr 24) and 0xFF) / 255f
        val glowAlpha = if (rawGlowAlpha <= 0f) 0.85f else rawGlowAlpha
        val glowStd = ((layer.outerGlowRadius * density) / 2f).coerceAtLeast(0.5f)

        sb.appendLine("""    <filter id="shadow_$safeId" x="-100%" y="-100%" width="300%" height="300%">""")
        sb.appendLine("""      <feGaussianBlur in="SourceAlpha" stdDeviation="${fmt(glowStd)}" result="glowBlur" />""")
        sb.appendLine("""      <feFlood flood-color="$glowColor" flood-opacity="${fmt(glowAlpha)}" result="glowFlood" />""")
        sb.appendLine("""      <feComposite in="glowFlood" in2="glowBlur" operator="in" result="glowOut" />""")
        if (hasShadow) {
            val shadowStd = ((layer.shadowRadius * density) / 2f).coerceAtLeast(0.5f)
            sb.appendLine("""      <feGaussianBlur in="SourceAlpha" stdDeviation="${fmt(shadowStd)}" result="shadowBlur" />""")
            sb.appendLine("""      <feOffset in="shadowBlur" dx="${fmt(layer.shadowDx * density)}" dy="${fmt(layer.shadowDy * density)}" result="shadowOffset" />""")
            sb.appendLine("""      <feFlood flood-color="$shadowColor" flood-opacity="${fmt(shadowAlpha)}" result="shadowFlood" />""")
            sb.appendLine("""      <feComposite in="shadowFlood" in2="shadowOffset" operator="in" result="shadowOut" />""")
            sb.appendLine("""      <feMerge><feMergeNode in="glowOut" /><feMergeNode in="shadowOut" /><feMergeNode in="SourceGraphic" /></feMerge>""")
        } else {
            sb.appendLine("""      <feMerge><feMergeNode in="glowOut" /><feMergeNode in="SourceGraphic" /></feMerge>""")
        }
        sb.appendLine("""    </filter>""")
    }

    fun appendGlassBackdropSvg(
        sb: StringBuilder,
        context: Context?,
        layer: TextLayer,
        textToRender: String,
        canvasWidth: Float,
        fontSize: Float,
        effectiveWeight: Int,
        density: Float,
        fontFeatures: String?
    ) {
        val pad = layer.glassBackdropPadding * density
        val padV = (layer.glassBackdropPaddingV ?: layer.glassBackdropPadding) * density

        val (halfBlockW, startY, totalHeight) = if (context != null) {
            val hasRich = layer.textSpans.any { it.hasAnyStyle } && !(layer.isCurved && kotlin.math.abs(layer.curveAngle) >= 1f)
            val layout = if (hasRich) {
                val effectiveLayer = if (layer.displayText.isNotEmpty()) layer else layer.copy(displayText = textToRender)
                app.xrtm8.athar.typography.AtharRichTextEngine.computeRichLayoutResult(context, effectiveLayer, canvasWidth, fontFeatures)
            } else {
                val tf = AtharFontManager.getTypeface(context, layer.selectedFont, layer.customFontPath, effectiveWeight)
                val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    typeface = tf
                    textSize = fontSize
                    letterSpacing = layer.letterSpacing
                    isFakeBoldText = layer.isBold && !AtharFontManager.hasRealWeight(context, layer.selectedFont, effectiveWeight, layer.customFontPath)
                    textSkewX = if (layer.isItalic) -0.25f else 0f
                    fontFeatureSettings = fontFeatures
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && layer.wordSpacing != 0f) {
                        wordSpacing = (layer.wordSpacing / 380f) * canvasWidth
                    }
                }
                AtharTextLayout.computeLayout(
                    text = textToRender,
                    paint = paint,
                    lineSpacingMultiplier = layer.lineSpacingMultiplier,
                    textAlign = layer.textAlign,
                    maxWidth = canvasWidth * layer.boxWidthRatio.coerceIn(0.2f, 1.0f)
                )
            }
            if (layout.maxLineWidth <= 0f) return
            Triple(layout.halfBlockW, layout.startY, layout.totalHeight)
        } else {
            val lines = textToRender.split("\n")
            val maxChars = lines.maxOfOrNull { it.length } ?: 0
            if (maxChars == 0) return
            val lineH = fontSize * layer.lineSpacingMultiplier
            val totalH = lines.size * lineH
            Triple((maxChars * fontSize * 0.52f) / 2f, -(totalH / 2f) + (fontSize * 0.35f), totalH)
        }

        val bLeft = -halfBlockW - pad
        val bRight = halfBlockW + pad
        val bTop = startY - fontSize * 0.75f - padV
        val bBottom = startY + totalHeight + fontSize * 0.25f + padV
        val rectW = (bRight - bLeft).coerceAtLeast(1f)
        val rectH = (bBottom - bTop).coerceAtLeast(1f)
        val isSolid = layer.glassBackdropIsSolid
        val cornerR = if (isSolid) {
            (layer.glassBackdropCornerRadius * density).coerceAtLeast(0f)
        } else {
            (layer.glassBackdropCornerRadius * density).coerceAtLeast(4f)
        }
        val fillAlpha = if (layer.glassBackdropOpacity <= 0.01f) 0f else layer.glassBackdropOpacity.coerceIn(
            0f,
            if (isSolid) 1.0f else 0.98f
        )
        val fillHex = colorToHex(layer.glassBackdropColorLong)
        val strokeAttr = if (layer.glassBackdropBorderWidth > 0.05f && layer.glassBackdropBorderOpacity > 0.01f) {
            val rawBorder = layer.glassBackdropBorderColorLong
            val rawAlpha = (rawBorder ushr 24) and 0xFF
            val effAlpha = ((rawAlpha / 255f) * layer.glassBackdropBorderOpacity.coerceIn(0f, 1f)).coerceIn(0f, 1f)
            val strokeW = layer.glassBackdropBorderWidth.coerceIn(0f, 8f) * density
            """ stroke="${colorToHex(rawBorder)}" stroke-width="${fmt(strokeW)}" stroke-opacity="${fmt(effAlpha)}""""
        } else ""

        sb.appendLine("""    <rect data-role="glass-backdrop" x="${fmt(bLeft)}" y="${fmt(bTop)}" width="${fmt(rectW)}" height="${fmt(rectH)}" rx="${fmt(cornerR)}" ry="${fmt(cornerR)}" fill="$fillHex" fill-opacity="${fmt(fillAlpha)}"$strokeAttr />""")
    }

    fun appendRichTspanLines(
        sb: StringBuilder,
        layer: TextLayer,
        textToRender: String,
        wrappedLines: List<String>,
        lineHeight: Float,
        xPos: Float = 0f
    ) {
        val mappedSpans = RichTextSpanMapper.mapRawSpansToDisplaySpans(
            rawText = layer.rawText.ifEmpty { textToRender },
            displayText = textToRender,
            rawSpans = layer.textSpans
        )
        val fontSize = layer.fontSize * (1080f / 380f)
        val multiLine = wrappedLines.size > 1
        var cursor = 0

        wrappedLines.forEachIndexed { lineIdx, line ->
            val foundAt = if (line.isEmpty()) cursor else textToRender.indexOf(line, cursor)
            val lineStart = if (foundAt >= 0) foundAt else cursor
            val lineEnd = (lineStart + line.length).coerceAtMost(textToRender.length)
            val dy = if (lineIdx == 0) 0f else lineHeight

            val lineSpans = mappedSpans.filter { it.start < lineEnd && it.end > lineStart }
            if (lineSpans.isEmpty()) {
                val posAttrs = if (multiLine) """ x="$xPos" dy="$dy"""" else ""
                sb.appendLine("""      <tspan$posAttrs>${escapeXml(line)}</tspan>""")
            } else {
                val breaks = sortedSetOf(lineStart, lineEnd)
                lineSpans.forEach { sp ->
                    breaks.add(sp.start.coerceIn(lineStart, lineEnd))
                    breaks.add(sp.end.coerceIn(lineStart, lineEnd))
                }
                val pts = breaks.toList()
                var isFirstInLine = true
                for (i in 0 until pts.size - 1) {
                    val segStart = pts[i]
                    val segEnd = pts[i + 1]
                    if (segEnd <= segStart) continue
                    val posAttrs = if (multiLine && isFirstInLine) """ x="$xPos" dy="$dy"""" else ""
                    isFirstInLine = false
                    val mergedAttrs = buildMergedSpanAttrs(lineSpans, segStart, segEnd, fontSize, layer.isHollowText)
                    val segText = textToRender.substring(segStart, segEnd)
                    sb.appendLine("""      <tspan$posAttrs$mergedAttrs>${escapeXml(segText)}</tspan>""")
                }
            }
            cursor = if (line.isEmpty() && lineEnd < textToRender.length && textToRender[lineEnd] == '\n') {
                lineEnd + 1
            } else {
                lineEnd.coerceAtMost(textToRender.length)
            }
        }
    }

    private fun buildMergedSpanAttrs(
        spans: List<TextSpanStyle>,
        segStart: Int,
        segEnd: Int,
        baseFontSize: Float,
        isHollowText: Boolean = false
    ): String {
        val active = spans.filter { it.start <= segStart && it.end >= segEnd }
        if (active.isEmpty()) return ""

        var fontFamilyCss: String? = null
        var weight: Int? = null
        var italic: Boolean? = null
        var scale = 1f
        var baselineShift = 0f
        var colorLong: Long? = null

        for (sp in active) {
            sp.customFontName?.trim()?.ifEmpty { null }?.let { fontFamilyCss = it }
                ?: sp.fontFamily?.let { fontFamilyCss = it.cssFamilyName }
            when {
                sp.fontWeight != null -> weight = sp.fontWeight
                sp.isBold == true -> weight = 700
                sp.isBold == false -> weight = 400
            }
            sp.isItalic?.let { italic = it }
            if (abs(sp.scaleMultiplier - 1f) > 0.01f) scale = sp.scaleMultiplier
            if (abs(sp.baselineShift) > 0.01f) baselineShift = sp.baselineShift
            sp.textColorLong?.let { colorLong = it }
        }

        return buildString {
            colorLong?.let {
                val cAlpha = ((it ushr 24) and 0xFF) / 255f
                if (isHollowText) {
                    append(""" stroke="${colorToHex(it)}"""")
                    if (cAlpha < 0.999f) append(""" stroke-opacity="${fmt(cAlpha)}"""")
                } else {
                    append(""" fill="${colorToHex(it)}"""")
                    if (cAlpha < 0.999f) append(""" fill-opacity="${fmt(cAlpha)}"""")
                }
            }
            fontFamilyCss?.let { append(""" font-family="${escapeXml(it)}, sans-serif"""") }
            weight?.let { append(""" font-weight="$it"""") }
            italic?.let { append(""" font-style="${if (it) "italic" else "normal"}"""") }
            if (abs(scale - 1f) > 0.01f) append(""" font-size="${fmt(baseFontSize * scale)}"""")
            if (abs(baselineShift) > 0.01f) append(""" baseline-shift="${fmt(baselineShift * baseFontSize)}"""")
        }
    }
}
