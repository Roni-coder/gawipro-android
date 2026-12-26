package com.example.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PathMeasure
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.graphics.Typeface
import androidx.core.content.res.ResourcesCompat
import com.example.R
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

object VectorAssetRenderer {

    fun renderToBitmap(
        context: Context,
        design: AiVectorAssetDesign,
        assetType: String
    ): Bitmap {
        val upperType = assetType.uppercase()
        val aspect = design.aspectRatio.coerceIn(0.6f, 3.2f)
        val baseDim = 760f
        val canvasW: Int
        val canvasH: Int
        if (aspect >= 1f) {
            canvasW = (baseDim * min(aspect, 2.5f)).roundToInt().coerceIn(520, 1280)
            canvasH = (canvasW / aspect).roundToInt().coerceIn(360, 960)
        } else {
            canvasH = baseDim.roundToInt()
            canvasW = (canvasH * aspect).roundToInt().coerceIn(420, 960)
        }

        val bitmap = Bitmap.createBitmap(canvasW, canvasH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.drawColor(Color.TRANSPARENT)

        val minDim = min(canvasW, canvasH).toFloat()
        val sansTypeface = loadTypefaceSafe(context, R.font.plus_jakarta_sans, Typeface.SANS_SERIF)
        val serifTypeface = loadTypefaceSafe(context, R.font.space_grotesk, Typeface.SERIF)
        val monoTypeface = loadTypefaceSafe(context, R.font.jetbrains_mono, Typeface.MONOSPACE)

        // 1. Render geometric primitives (rings, shields, stars, lines, boxes)
        for (shape in design.shapes) {
            drawShape(canvas, shape, canvasW.toFloat(), canvasH.toFloat(), minDim)
        }

        // 2. Render Bezier vector strokes (custom emblems, waves, calligraphic signatures)
        for (stroke in design.strokes) {
            drawStroke(canvas, stroke, canvasW.toFloat(), canvasH.toFloat(), minDim)
        }

        // 3. Render curved circular stamp / emblem typography
        for (curved in design.curvedTexts) {
            drawCurvedText(canvas, curved, canvasW.toFloat(), canvasH.toFloat(), minDim, sansTypeface)
        }

        // 4. Render crisp straight / rotated text labels (monograms, company badges, dates)
        for (label in design.labels) {
            val tf = when (label.fontStyle.uppercase()) {
                "SERIF" -> serifTypeface
                "MONO" -> monoTypeface
                else -> sansTypeface
            }
            drawTextLabel(canvas, label, canvasW.toFloat(), canvasH.toFloat(), minDim, tf)
        }

        // 5. Optional subtle rubber-stamp ink texture when rendering STAMP
        val distress = design.inkDistress.coerceIn(0f, 0.35f)
        if (upperType == "STAMP" && distress > 0.01f) {
            applySubtleInkGrain(bitmap, distress, seed = design.hashCode())
        }

        return cropTransparentMargin(bitmap, paddingPx = 14)
    }

    private fun drawShape(
        canvas: Canvas,
        shape: AiVectorShape,
        w: Float,
        h: Float,
        minDim: Float
    ) {
        val color = parseColorSafe(shape.colorHex, Color.parseColor("#0B1325"))
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            style = if (shape.filled) Paint.Style.FILL else Paint.Style.STROKE
            strokeWidth = (shape.strokeWidthNorm.coerceIn(0.004f, 0.08f) * minDim)
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }

        val cx = shape.cx.coerceIn(0.02f, 0.98f) * w
        val cy = shape.cy.coerceIn(0.02f, 0.98f) * h
        val kind = shape.kind.uppercase()

        canvas.save()
        if (shape.rotationDeg != 0f && kind != "LINE") {
            canvas.rotate(shape.rotationDeg, cx, cy)
        }

        when (kind) {
            "LINE" -> {
                paint.style = Paint.Style.STROKE
                val x1 = shape.cx.coerceIn(0f, 1f) * w
                val y1 = shape.cy.coerceIn(0f, 1f) * h
                val x2 = shape.x2.coerceIn(0f, 1f) * w
                val y2 = shape.y2.coerceIn(0f, 1f) * h
                canvas.drawLine(x1, y1, x2, y2, paint)
            }

            "RING", "CIRCLE" -> {
                if (kind == "RING") paint.style = Paint.Style.STROKE
                val r = (shape.rx.coerceIn(0.02f, 0.48f) * minDim)
                val ry = (shape.ry.coerceIn(0.02f, 0.48f) * minDim)
                if (kotlin.math.abs(r - ry) < 2f) {
                    canvas.drawCircle(cx, cy, r, paint)
                } else {
                    canvas.drawOval(RectF(cx - r, cy - ry, cx + r, cy + ry), paint)
                }
            }

            "RECT", "ROUNDED_RECT" -> {
                val halfW = shape.rx.coerceIn(0.02f, 0.48f) * w
                val halfH = shape.ry.coerceIn(0.02f, 0.48f) * h
                val rect = RectF(cx - halfW, cy - halfH, cx + halfW, cy + halfH)
                val cr = if (kind == "ROUNDED_RECT") shape.cornerRadiusNorm.coerceIn(0f, 0.25f) * minDim else 0f
                canvas.drawRoundRect(rect, cr, cr, paint)
            }

            "STAR" -> {
                val points = shape.starPoints.coerceIn(4, 12)
                val outerR = shape.rx.coerceIn(0.02f, 0.48f) * minDim
                val innerR = outerR * 0.42f
                val path = buildStarPath(cx, cy, outerR, innerR, points)
                canvas.drawPath(path, paint)
            }

            "DIAMOND" -> {
                val halfW = shape.rx.coerceIn(0.02f, 0.48f) * w
                val halfH = shape.ry.coerceIn(0.02f, 0.48f) * h
                val path = Path().apply {
                    moveTo(cx, cy - halfH)
                    lineTo(cx + halfW, cy)
                    lineTo(cx, cy + halfH)
                    lineTo(cx - halfW, cy)
                    close()
                }
                canvas.drawPath(path, paint)
            }

            "HEXAGON" -> {
                val r = shape.rx.coerceIn(0.02f, 0.48f) * minDim
                val path = buildPolygonPath(cx, cy, r, 6)
                canvas.drawPath(path, paint)
            }

            "SHIELD" -> {
                val halfW = shape.rx.coerceIn(0.04f, 0.46f) * w
                val halfH = shape.ry.coerceIn(0.04f, 0.46f) * h
                val path = Path().apply {
                    moveTo(cx - halfW, cy - halfH * 0.85f)
                    quadTo(cx, cy - halfH, cx + halfW, cy - halfH * 0.85f)
                    lineTo(cx + halfW * 0.94f, cy + halfH * 0.15f)
                    cubicTo(
                        cx + halfW * 0.86f, cy + halfH * 0.65f,
                        cx + halfW * 0.35f, cy + halfH * 0.90f,
                        cx, cy + halfH
                    )
                    cubicTo(
                        cx - halfW * 0.35f, cy + halfH * 0.90f,
                        cx - halfW * 0.86f, cy + halfH * 0.65f,
                        cx - halfW * 0.94f, cy + halfH * 0.15f
                    )
                    close()
                }
                canvas.drawPath(path, paint)
            }

            else -> {
                val r = shape.rx.coerceIn(0.02f, 0.48f) * minDim
                canvas.drawCircle(cx, cy, r, paint)
            }
        }
        canvas.restore()
    }

    private fun drawStroke(
        canvas: Canvas,
        stroke: AiVectorStroke,
        w: Float,
        h: Float,
        minDim: Float
    ) {
        if (stroke.segments.isEmpty()) return
        val path = Path()
        var started = false

        for (seg in stroke.segments) {
            val sx = seg.x.coerceIn(0.01f, 0.99f) * w
            val sy = seg.y.coerceIn(0.01f, 0.99f) * h
            when (seg.cmd.uppercase()) {
                "M" -> {
                    path.moveTo(sx, sy)
                    started = true
                }
                "L" -> {
                    if (!started) {
                        path.moveTo(sx, sy)
                        started = true
                    } else {
                        path.lineTo(sx, sy)
                    }
                }
                "Q" -> {
                    if (!started) {
                        path.moveTo(sx, sy)
                        started = true
                    } else {
                        path.quadTo(
                            seg.cx1.coerceIn(0f, 1f) * w,
                            seg.cy1.coerceIn(0f, 1f) * h,
                            sx,
                            sy
                        )
                    }
                }
                "C" -> {
                    if (!started) {
                        path.moveTo(sx, sy)
                        started = true
                    } else {
                        path.cubicTo(
                            seg.cx1.coerceIn(0f, 1f) * w,
                            seg.cy1.coerceIn(0f, 1f) * h,
                            seg.cx2.coerceIn(0f, 1f) * w,
                            seg.cy2.coerceIn(0f, 1f) * h,
                            sx,
                            sy
                        )
                    }
                }
            }
        }
        if (stroke.closed) path.close()

        val color = parseColorSafe(stroke.colorHex, Color.parseColor("#0F172A"))
        val baseWidth = stroke.strokeWidthNorm.coerceIn(0.004f, 0.08f) * minDim

        if (stroke.filled) {
            val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = color
                style = Paint.Style.FILL
            }
            canvas.drawPath(path, fillPaint)
            return
        }

        if (stroke.taperEnds) {
            drawTaperedPenPath(canvas, path, color, baseWidth)
        } else {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = color
                style = Paint.Style.STROKE
                strokeWidth = baseWidth
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
            }
            canvas.drawPath(path, paint)
        }
    }

    private fun drawTaperedPenPath(
        canvas: Canvas,
        path: Path,
        color: Int,
        baseWidth: Float
    ) {
        val pm = PathMeasure(path, false)
        val totalLen = pm.length
        if (totalLen <= 4f) {
            val fallbackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = color
                style = Paint.Style.STROKE
                strokeWidth = baseWidth
                strokeCap = Paint.Cap.ROUND
            }
            canvas.drawPath(path, fallbackPaint)
            return
        }

        val steps = max(28, (totalLen / 3f).roundToInt()).coerceAtMost(240)
        val pos = FloatArray(2)
        val prev = FloatArray(2)
        pm.getPosTan(0f, prev, null)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }

        for (i in 1..steps) {
            val t = i.toFloat() / steps.toFloat()
            pm.getPosTan(t * totalLen, pos, null)
            // Natural fountain-pen pressure curve: softer start/end, fuller mid-stroke
            val pressure = (0.48f + 0.65f * sin(t * PI).toFloat()).coerceIn(0.38f, 1.15f)
            paint.strokeWidth = max(1.4f, baseWidth * pressure)
            canvas.drawLine(prev[0], prev[1], pos[0], pos[1], paint)
            prev[0] = pos[0]
            prev[1] = pos[1]
        }
    }

    private fun drawCurvedText(
        canvas: Canvas,
        spec: AiCurvedTextSpec,
        w: Float,
        h: Float,
        minDim: Float,
        typeface: Typeface
    ) {
        val cleanText = spec.text.trim()
        if (cleanText.isEmpty()) return

        val cx = spec.cx.coerceIn(0.1f, 0.9f) * w
        val cy = spec.cy.coerceIn(0.1f, 0.9f) * h
        val r = spec.radiusNorm.coerceIn(0.12f, 0.46f) * minDim
        val textSizePx = (spec.fontSizeNorm.coerceIn(0.03f, 0.16f) * minDim)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = parseColorSafe(spec.colorHex, Color.parseColor("#1E3A8A"))
            textSize = textSizePx
            this.typeface = if (spec.isBold) Typeface.create(typeface, Typeface.BOLD) else typeface
            textAlign = Paint.Align.CENTER
            letterSpacing = spec.letterSpacing.coerceIn(0f, 0.4f)
        }

        val oval = RectF(cx - r, cy - r, cx + r, cy + r)
        val arcPath = Path()
        if (spec.isTopArc) {
            // Clockwise along top semicircle from left (180) through top (270) to right (360)
            arcPath.addArc(oval, 185f, 170f)
        } else {
            // Counter-clockwise along bottom semicircle so text reads upright left-to-right
            arcPath.addArc(oval, 175f, -170f)
        }

        val vOffset = if (spec.isTopArc) textSizePx * 0.34f else -textSizePx * 0.25f
        canvas.drawTextOnPath(cleanText, arcPath, 0f, vOffset, paint)
    }

    private fun drawTextLabel(
        canvas: Canvas,
        label: AiVectorTextLabel,
        w: Float,
        h: Float,
        minDim: Float,
        typeface: Typeface
    ) {
        val txt = label.text.trim()
        if (txt.isEmpty()) return

        val x = label.xNorm.coerceIn(0.04f, 0.96f) * w
        val y = label.yNorm.coerceIn(0.04f, 0.96f) * h
        val sizePx = (label.fontSizeNorm.coerceIn(0.03f, 0.42f) * minDim)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = parseColorSafe(label.colorHex, Color.parseColor("#0B1325"))
            textSize = sizePx
            this.typeface = if (label.isBold) Typeface.create(typeface, Typeface.BOLD) else typeface
            textAlign = Paint.Align.CENTER
            letterSpacing = label.letterSpacing.coerceIn(0f, 0.45f)
        }

        val fm = paint.fontMetrics
        val baselineOffset = -(fm.ascent + fm.descent) / 2f

        canvas.save()
        if (label.rotationDeg != 0f) {
            canvas.rotate(label.rotationDeg, x, y)
        }
        canvas.drawText(txt, x, y + baselineOffset, paint)
        canvas.restore()
    }

    private fun applySubtleInkGrain(bitmap: Bitmap, distress: Float, seed: Int) {
        val w = bitmap.width
        val h = bitmap.height
        val eraseCanvas = Canvas(bitmap)
        val erasePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT)
            color = Color.argb((distress * 210f).roundToInt().coerceIn(20, 120), 0, 0, 0)
        }
        val rng = Random(seed)
        val speckCount = (distress * 380f).roundToInt().coerceIn(30, 180)
        for (i in 0 until speckCount) {
            val sx = rng.nextFloat() * w
            val sy = rng.nextFloat() * h
            val sr = 0.8f + rng.nextFloat() * 2.2f
            eraseCanvas.drawCircle(sx, sy, sr, erasePaint)
        }
    }

    private fun buildStarPath(cx: Float, cy: Float, outerR: Float, innerR: Float, points: Int): Path {
        val path = Path()
        val angleStep = PI / points
        for (i in 0 until points * 2) {
            val r = if (i % 2 == 0) outerR else innerR
            val angle = -PI / 2.0 + i * angleStep
            val px = cx + (r * cos(angle)).toFloat()
            val py = cy + (r * sin(angle)).toFloat()
            if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
        }
        path.close()
        return path
    }

    private fun buildPolygonPath(cx: Float, cy: Float, radius: Float, sides: Int): Path {
        val path = Path()
        val step = (2.0 * PI) / sides
        for (i in 0 until sides) {
            val angle = -PI / 2.0 + i * step
            val px = cx + (radius * cos(angle)).toFloat()
            val py = cy + (radius * sin(angle)).toFloat()
            if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
        }
        path.close()
        return path
    }

    private fun cropTransparentMargin(source: Bitmap, paddingPx: Int): Bitmap {
        val w = source.width
        val h = source.height
        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)

        var minX = w
        var minY = h
        var maxX = -1
        var maxY = -1

        for (y in 0 until h) {
            val row = y * w
            for (x in 0 until w) {
                val alpha = (pixels[row + x] ushr 24) and 0xFF
                if (alpha > 8) {
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }

        if (maxX <= minX || maxY <= minY) return source

        val cropX = (minX - paddingPx).coerceAtLeast(0)
        val cropY = (minY - paddingPx).coerceAtLeast(0)
        val cropW = (maxX - minX + 1 + paddingPx * 2).coerceAtMost(w - cropX)
        val cropH = (maxY - minY + 1 + paddingPx * 2).coerceAtMost(h - cropY)
        val cropped = Bitmap.createBitmap(source, cropX, cropY, cropW, cropH)
        if (cropped != source && !source.isRecycled) {
            source.recycle()
        }
        return cropped
    }

    private fun loadTypefaceSafe(context: Context, fontRes: Int, fallback: Typeface): Typeface {
        return runCatching { ResourcesCompat.getFont(context, fontRes) }.getOrNull() ?: fallback
    }

    private fun parseColorSafe(hex: String?, fallback: Int): Int {
        if (hex.isNullOrBlank()) return fallback
        return runCatching {
            val clean = hex.trim().removePrefix("#")
            Color.parseColor("#$clean")
        }.getOrDefault(fallback)
    }
}
