package com.example.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import com.example.R
import com.example.ai.AiDocumentPlan
import com.example.ai.AiTableSpec
import com.example.ai.AiTextBlock
import com.example.model.DocumentMetadata
import com.example.model.ExportQuality
import com.example.model.ImageElement
import com.example.model.PageElement
import com.example.model.PageRenderMetrics
import com.example.model.PdfPageSizeOption
import com.example.model.StarterTemplate
import com.example.model.TextElement
import com.example.model.TextFontStyle
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.common.PDRectangle
import com.tom_roush.pdfbox.pdmodel.font.PDFont
import com.tom_roush.pdfbox.pdmodel.font.PDType0Font
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import com.tom_roush.pdfbox.pdmodel.graphics.image.LosslessFactory
import com.tom_roush.pdfbox.pdmodel.graphics.state.PDExtendedGraphicsState
import com.tom_roush.pdfbox.text.PDFTextStripper
import com.tom_roush.pdfbox.util.Matrix
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

data class RenderedPage(
    val bitmap: Bitmap,
    val metrics: PageRenderMetrics
)

object PdfEngine {
    private val renderMutex = Mutex()
    @Volatile
    private var initialized = false

    fun ensureInitialized(context: Context) {
        if (!initialized) {
            synchronized(this) {
                if (!initialized) {
                    PDFBoxResourceLoader.init(context.applicationContext)
                    initialized = true
                }
            }
        }
    }

    suspend fun inspectPdf(file: File): DocumentMetadata = withContext(Dispatchers.IO) {
        renderMutex.withLock {
            ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    val count = renderer.pageCount
                    var w = 595.28f
                    var h = 841.89f
                    if (count > 0) {
                        renderer.openPage(0).use { page ->
                            w = page.width.toFloat()
                            h = page.height.toFloat()
                        }
                    }
                    DocumentMetadata(
                        pageCount = count,
                        firstPageWidthPt = w,
                        firstPageHeightPt = h,
                        fileSizeBytes = file.length()
                    )
                }
            }
        }
    }

    suspend fun renderPage(
        file: File,
        pageIndex: Int,
        targetWidthPx: Int = 1400
    ): RenderedPage? = withContext(Dispatchers.IO) {
        if (!file.exists()) return@withContext null
        renderMutex.withLock {
            runCatching {
                ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                    PdfRenderer(pfd).use { renderer ->
                        if (pageIndex < 0 || pageIndex >= renderer.pageCount) return@withLock null
                        renderer.openPage(pageIndex).use { page ->
                            val ptW = page.width.toFloat().coerceAtLeast(1f)
                            val ptH = page.height.toFloat().coerceAtLeast(1f)
                            val safeWidth = targetWidthPx.coerceIn(240, 2400)
                            val safeHeight = ((safeWidth / ptW) * ptH).roundToInt().coerceIn(240, 3400)
                            val bitmap = Bitmap.createBitmap(safeWidth, safeHeight, Bitmap.Config.ARGB_8888)
                            Canvas(bitmap).drawColor(Color.WHITE)
                            page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            RenderedPage(
                                bitmap = bitmap,
                                metrics = PageRenderMetrics(
                                    pageIndex = pageIndex,
                                    displayWidthPt = ptW,
                                    displayHeightPt = ptH
                                )
                            )
                        }
                    }
                }
            }.getOrNull()
        }
    }

    suspend fun generateThumbnail(file: File, outFile: File): Boolean = withContext(Dispatchers.IO) {
        val rendered = renderPage(file, pageIndex = 0, targetWidthPx = 480) ?: return@withContext false
        return@withContext try {
            outFile.parentFile?.mkdirs()
            FileOutputStream(outFile).use { fos ->
                rendered.bitmap.compress(Bitmap.CompressFormat.PNG, 92, fos)
            }
            rendered.bitmap.recycle()
            true
        } catch (_: Exception) {
            false
        }
    }

    suspend fun createBlankPdf(
        context: Context,
        outFile: File,
        pageSize: PdfPageSizeOption,
        pageCount: Int
    ) = withContext(Dispatchers.IO) {
        ensureInitialized(context)
        outFile.parentFile?.mkdirs()
        PDDocument().use { document ->
            val rect = PDRectangle(pageSize.widthPt, pageSize.heightPt)
            repeat(pageCount.coerceIn(1, 20)) {
                document.addPage(PDPage(rect))
            }
            document.save(outFile)
        }
    }

    suspend fun createStarterTemplatePdf(
        context: Context,
        outFile: File,
        template: StarterTemplate
    ) = withContext(Dispatchers.IO) {
        ensureInitialized(context)
        outFile.parentFile?.mkdirs()
        PDDocument().use { doc ->
            val sansFont = loadFontSafe(context, doc, TextFontStyle.SANS)
            val monoFont = loadFontSafe(context, doc, TextFontStyle.MONO)

            when (template) {
                StarterTemplate.SERVICE_CONTRACT -> {
                    val rect = PDRectangle.A4
                    val w = rect.width
                    val h = rect.height
                    // Page 1
                    val p1 = PDPage(rect)
                    doc.addPage(p1)
                    PDPageContentStream(doc, p1).use { cs ->
                        cs.setNonStrokingColor(11, 19, 37)
                        cs.addRect(0f, h - 108f, w, 108f)
                        cs.fill()
                        cs.setNonStrokingColor(37, 99, 235)
                        cs.addRect(0f, h - 112f, w, 4f)
                        cs.fill()

                        drawSimpleText(cs, sansFont, 20f, 48f, h - 54f, "MASTER SERVICE AGREEMENT", 255, 255, 255)
                        drawSimpleText(cs, monoFont, 10f, 48f, h - 78f, "REF: GAWIPRO-MSA-2026-001  |  CONFIDENTIAL", 148, 163, 184)

                        drawSimpleText(cs, sansFont, 12f, 48f, h - 156f, "1. PARTIES & PURPOSE", 15, 23, 42)
                        drawSimpleText(cs, sansFont, 10.5f, 48f, h - 178f, "This Master Service Agreement is entered into between Client and Service Provider for", 51, 65, 85)
                        drawSimpleText(cs, sansFont, 10.5f, 48f, h - 194f, "the delivery of digital engineering, design systems, and software consulting services.", 51, 65, 85)

                        drawSimpleText(cs, sansFont, 12f, 48f, h - 242f, "2. SCOPE OF DELIVERABLES", 15, 23, 42)
                        drawSimpleText(cs, sansFont, 10.5f, 48f, h - 264f, "All milestones, acceptance criteria, and intellectual property assignments shall follow", 51, 65, 85)
                        drawSimpleText(cs, sansFont, 10.5f, 48f, h - 280f, "the approved Statement of Work attached in Appendix A of this document.", 51, 65, 85)

                        drawSimpleText(cs, sansFont, 12f, 48f, h - 328f, "3. COMPENSATION & PAYMENT TERMS", 15, 23, 42)
                        drawSimpleText(cs, sansFont, 10.5f, 48f, h - 350f, "Invoices are payable within fourteen (14) calendar days of milestone verification.", 51, 65, 85)

                        // Signature boxes on page 1 bottom
                        cs.setStrokingColor(203, 213, 225)
                        cs.setLineWidth(1f)
                        cs.addRect(48f, 110f, 220f, 96f)
                        cs.addRect(326f, 110f, 220f, 96f)
                        cs.stroke()
                        drawSimpleText(cs, monoFont, 9f, 58f, 188f, "AUTHORIZED CLIENT SIGNATURE", 100, 116, 139)
                        drawSimpleText(cs, monoFont, 9f, 336f, 188f, "PROVIDER APPROVAL / STAMP", 100, 116, 139)
                    }
                    // Page 2
                    val p2 = PDPage(rect)
                    doc.addPage(p2)
                    PDPageContentStream(doc, p2).use { cs ->
                        drawSimpleText(cs, sansFont, 14f, 48f, h - 64f, "APPENDIX A — SCHEDULE & COMPLIANCE", 15, 23, 42)
                        cs.setStrokingColor(37, 99, 235)
                        cs.setLineWidth(1.5f)
                        cs.moveTo(48f, h - 76f)
                        cs.lineTo(w - 48f, h - 76f)
                        cs.stroke()
                        drawSimpleText(cs, sansFont, 10.5f, 48f, h - 110f, "Use GawiPro Editor to place signatures, official stamps, or custom notes directly", 51, 65, 85)
                        drawSimpleText(cs, sansFont, 10.5f, 48f, h - 126f, "onto this page without altering the original vector layout.", 51, 65, 85)
                    }
                }

                StarterTemplate.OFFICIAL_INVOICE -> {
                    val rect = PDRectangle.A4
                    val w = rect.width
                    val h = rect.height
                    val p1 = PDPage(rect)
                    doc.addPage(p1)
                    PDPageContentStream(doc, p1).use { cs ->
                        cs.setNonStrokingColor(11, 19, 37)
                        cs.addRect(0f, h - 96f, w, 96f)
                        cs.fill()
                        drawSimpleText(cs, sansFont, 22f, 48f, h - 52f, "COMMERCIAL INVOICE", 255, 255, 255)
                        drawSimpleText(cs, monoFont, 10f, 48f, h - 74f, "INV-2026-0842  |  DUE: NET 14 DAYS", 56, 189, 248)

                        // Table Header
                        cs.setNonStrokingColor(241, 245, 249)
                        cs.addRect(48f, h - 220f, w - 96f, 28f)
                        cs.fill()
                        drawSimpleText(cs, sansFont, 10f, 58f, h - 209f, "DESCRIPTION", 30, 41, 59)
                        drawSimpleText(cs, sansFont, 10f, 430f, h - 209f, "AMOUNT", 30, 41, 59)

                        drawSimpleText(cs, sansFont, 10.5f, 58f, h - 252f, "Intelligent PDF Studio Enterprise License", 51, 65, 85)
                        drawSimpleText(cs, monoFont, 10.5f, 430f, h - 252f, "$1,250.00", 15, 23, 42)
                        drawSimpleText(cs, sansFont, 10.5f, 58f, h - 280f, "Custom Workflow Integration & Training", 51, 65, 85)
                        drawSimpleText(cs, monoFont, 10.5f, 430f, h - 280f, "$650.00", 15, 23, 42)

                        cs.setStrokingColor(203, 213, 225)
                        cs.addRect(330f, 120f, 216f, 110f)
                        cs.stroke()
                        drawSimpleText(cs, monoFont, 9f, 342f, 212f, "FINANCE STAMP / PAID SEAL", 100, 116, 139)
                    }
                }

                StarterTemplate.CERTIFICATE -> {
                    val rect = PDRectangle(PDRectangle.A4.height, PDRectangle.A4.width)
                    val w = rect.width
                    val h = rect.height
                    val p1 = PDPage(rect)
                    doc.addPage(p1)
                    PDPageContentStream(doc, p1).use { cs ->
                        cs.setStrokingColor(11, 19, 37)
                        cs.setLineWidth(6f)
                        cs.addRect(28f, 28f, w - 56f, h - 56f)
                        cs.stroke()
                        cs.setStrokingColor(37, 99, 235)
                        cs.setLineWidth(1.5f)
                        cs.addRect(40f, 40f, w - 80f, h - 80f)
                        cs.stroke()

                        drawSimpleText(cs, monoFont, 11f, 310f, h - 110f, "OFFICIAL RECOGNITION", 37, 99, 235)
                        drawSimpleText(cs, sansFont, 28f, 210f, h - 160f, "CERTIFICATE OF ACHIEVEMENT", 11, 19, 37)
                        drawSimpleText(cs, sansFont, 12f, 260f, h - 230f, "Awarded for outstanding excellence in digital innovation.", 71, 85, 105)

                        cs.setStrokingColor(148, 163, 184)
                        cs.setLineWidth(1f)
                        cs.moveTo(120f, 120f)
                        cs.lineTo(310f, 120f)
                        cs.moveTo(w - 310f, 120f)
                        cs.lineTo(w - 120f, 120f)
                        cs.stroke()
                        drawSimpleText(cs, monoFont, 9f, 165f, 102f, "DIRECTOR SIGNATURE", 100, 116, 139)
                        drawSimpleText(cs, monoFont, 9f, w - 265f, 102f, "OFFICIAL SEAL", 100, 116, 139)
                    }
                }
            }
            doc.save(outFile)
        }
    }

    suspend fun exportPdf(
        context: Context,
        sourceFile: File,
        destFile: File,
        elements: List<PageElement>,
        quality: ExportQuality
    ) = withContext(Dispatchers.IO) {
        ensureInitialized(context)
        destFile.parentFile?.mkdirs()

        PDDocument.load(sourceFile).use { document ->
            val fontCache = mutableMapOf<TextFontStyle, PDFont>()
            val elementsByPage = elements.groupBy { it.pageIndex }

            for ((pageIndex, pageElements) in elementsByPage) {
                if (pageIndex < 0 || pageIndex >= document.numberOfPages) continue
                val page = document.getPage(pageIndex)
                val cropBox = page.cropBox ?: page.mediaBox
                val boxX = cropBox.lowerLeftX
                val boxY = cropBox.lowerLeftY
                val boxW = cropBox.width
                val boxH = cropBox.height
                val rotation = ((page.rotation % 360) + 360) % 360

                val dispW = if (rotation == 90 || rotation == 270) boxH else boxW
                val dispH = if (rotation == 90 || rotation == 270) boxW else boxH

                val displayToPdfMatrix = when (rotation) {
                    90 -> Matrix(0f, 1f, -1f, 0f, boxX + boxW, boxY)
                    180 -> Matrix(-1f, 0f, 0f, -1f, boxX + boxW, boxY + boxH)
                    270 -> Matrix(0f, -1f, 1f, 0f, boxX, boxY + boxH)
                    else -> Matrix(1f, 0f, 0f, 1f, boxX, boxY)
                }

                PDPageContentStream(
                    document,
                    page,
                    PDPageContentStream.AppendMode.APPEND,
                    true,
                    true
                ).use { cs ->
                    cs.saveGraphicsState()
                    cs.transform(displayToPdfMatrix)

                    val sorted = pageElements.sortedBy { it.zIndex }
                    for (element in sorted) {
                        val cx = element.centerX * dispW
                        val cy = (1f - element.centerY) * dispH
                        val elW = (element.widthNorm * dispW).coerceAtLeast(4f)
                        val elH = if (element is ImageElement && element.aspectRatio > 0f) {
                            (elW / element.aspectRatio).coerceAtLeast(4f)
                        } else {
                            (element.heightNorm * dispH).coerceAtLeast(4f)
                        }
                        val thetaRad = -Math.toRadians(element.rotationDeg.toDouble())

                        cs.saveGraphicsState()
                        if (element.opacity < 0.995f) {
                            val gs = PDExtendedGraphicsState().apply {
                                nonStrokingAlphaConstant = element.opacity.coerceIn(0.05f, 1f)
                                strokingAlphaConstant = element.opacity.coerceIn(0.05f, 1f)
                            }
                            cs.setGraphicsStateParameters(gs)
                        }

                        cs.transform(Matrix.getTranslateInstance(cx, cy))
                        if (abs(element.rotationDeg) > 0.01f) {
                            cs.transform(Matrix.getRotateInstance(thetaRad, 0f, 0f))
                        }

                        when (element) {
                            is ImageElement -> {
                                val bmp = decodeScaledBitmap(element.assetPath, quality.maxImageDimPx)
                                if (bmp != null) {
                                    val pdImage = LosslessFactory.createFromImage(document, bmp)
                                    cs.drawImage(pdImage, -elW / 2f, -elH / 2f, elW, elH)
                                    bmp.recycle()
                                }
                            }

                            is TextElement -> {
                                drawTextElement(context, document, cs, element, elW, elH, fontCache)
                            }
                        }

                        cs.restoreGraphicsState()
                    }

                    cs.restoreGraphicsState()
                }
            }

            document.save(destFile)
        }
    }

    private fun drawTextElement(
        context: Context,
        document: PDDocument,
        cs: PDPageContentStream,
        element: TextElement,
        boxW: Float,
        boxH: Float,
        fontCache: MutableMap<TextFontStyle, PDFont>
    ) {
        element.backgroundArgb?.let { bg ->
            val r = ((bg shr 16) and 0xFF).toInt()
            val g = ((bg shr 8) and 0xFF).toInt()
            val b = (bg and 0xFF).toInt()
            cs.setNonStrokingColor(r, g, b)
            cs.addRect(-boxW / 2f, -boxH / 2f, boxW, boxH)
            cs.fill()
        }

        val font = fontCache.getOrPut(element.fontStyle) {
            loadFontSafe(context, document, element.fontStyle)
        }
        val fontSize = element.fontSizePt.coerceIn(6f, 160f)
        val lineHeight = fontSize * 1.25f
        val maxTextWidth = (boxW - 8f).coerceAtLeast(16f)
        val lines = wrapTextLines(element.text, font, fontSize, maxTextWidth)
        if (lines.isEmpty()) return

        val argb = element.colorArgb
        val r = ((argb shr 16) and 0xFF).toInt()
        val g = ((argb shr 8) and 0xFF).toInt()
        val b = (argb and 0xFF).toInt()
        cs.setNonStrokingColor(r, g, b)

        val totalTextHeight = lines.size * lineHeight
        val startY = (totalTextHeight / 2f) - fontSize * 0.85f

        lines.forEachIndexed { idx, line ->
            val safeLine = sanitizeForFont(line, font)
            val lineWidth = runCatching { font.getStringWidth(safeLine) / 1000f * fontSize }.getOrDefault(0f)
            val x = -lineWidth / 2f
            val y = startY - idx * lineHeight

            cs.beginText()
            cs.setFont(font, fontSize)
            cs.setTextMatrix(Matrix.getTranslateInstance(x, y))
            cs.showText(safeLine)
            cs.endText()

            if (element.isBold) {
                // Subtle faux-bold offset when font family is single-weight TTF
                cs.beginText()
                cs.setFont(font, fontSize)
                cs.setTextMatrix(Matrix.getTranslateInstance(x + fontSize * 0.025f, y))
                cs.showText(safeLine)
                cs.endText()
            }
        }
    }

    private fun wrapTextLines(
        rawText: String,
        font: PDFont,
        fontSize: Float,
        maxWidth: Float
    ): List<String> {
        val result = mutableListOf<String>()
        val paragraphs = rawText.split("\n")
        for (paragraph in paragraphs) {
            if (paragraph.isBlank()) {
                result.add("")
                continue
            }
            val words = paragraph.split(" ")
            var currentLine = StringBuilder()
            for (word in words) {
                val candidate = if (currentLine.isEmpty()) word else "$currentLine $word"
                val w = runCatching {
                    font.getStringWidth(sanitizeForFont(candidate, font)) / 1000f * fontSize
                }.getOrDefault(candidate.length * fontSize * 0.5f)
                if (w <= maxWidth || currentLine.isEmpty()) {
                    currentLine = StringBuilder(candidate)
                } else {
                    result.add(currentLine.toString())
                    currentLine = StringBuilder(word)
                }
            }
            if (currentLine.isNotEmpty()) {
                result.add(currentLine.toString())
            }
        }
        return result
    }

    private fun sanitizeForFont(text: String, font: PDFont): String {
        val normalized = text
            .replace("\r\n", " ")
            .replace('\r', ' ')
            .replace('\n', ' ')
            .replace('\t', ' ')
            .replace('\u00A0', ' ')
            .replace('\u200B', ' ')
            .replace('–', '-')
            .replace('—', '-')
            .replace('•', '-')
            .replace('·', '-')
            .replace('‘', '\'')
            .replace('’', '\'')
            .replace('“', '"')
            .replace('”', '"')
            .replace("…", "...")

        if (font !is PDType0Font) {
            return normalized.map { ch -> if (ch.code in 32..255) ch else '?' }.joinToString("")
        }

        val sb = StringBuilder(normalized.length)
        var i = 0
        while (i < normalized.length) {
            val cp = normalized.codePointAt(i)
            val charCount = Character.charCount(cp)
            if (cp >= 32) {
                val glyphStr = String(Character.toChars(cp))
                val canEncode = runCatching { font.encode(glyphStr) }.isSuccess
                if (canEncode) {
                    sb.append(glyphStr)
                } else {
                    sb.append('?')
                }
            }
            i += charCount
        }
        return sb.toString()
    }

    private fun loadFontSafe(context: Context, doc: PDDocument, style: TextFontStyle): PDFont {
        val resId = when (style) {
            TextFontStyle.SANS -> R.font.plus_jakarta_sans
            TextFontStyle.MONO -> R.font.jetbrains_mono
            TextFontStyle.SERIF -> R.font.space_grotesk
        }
        return runCatching {
            context.resources.openRawResource(resId).use { stream ->
                PDType0Font.load(doc, stream)
            }
        }.getOrElse {
            when (style) {
                TextFontStyle.SANS -> PDType1Font.HELVETICA
                TextFontStyle.MONO -> PDType1Font.COURIER
                TextFontStyle.SERIF -> PDType1Font.TIMES_ROMAN
            }
        }
    }

    private fun drawSimpleText(
        cs: PDPageContentStream,
        font: PDFont,
        size: Float,
        x: Float,
        y: Float,
        text: String,
        r: Int,
        g: Int,
        b: Int
    ) {
        cs.setNonStrokingColor(r, g, b)
        cs.beginText()
        cs.setFont(font, size)
        cs.setTextMatrix(Matrix.getTranslateInstance(x, y))
        cs.showText(sanitizeForFont(text, font))
        cs.endText()
    }

    private fun decodeScaledBitmap(path: String, maxDim: Int): Bitmap? {
        val file = File(path)
        if (!file.exists()) return null
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, boundsOpts)
        val srcW = boundsOpts.outWidth
        val srcH = boundsOpts.outHeight
        if (srcW <= 0 || srcH <= 0) return null

        var sampleSize = 1
        while (max(srcW / sampleSize, srcH / sampleSize) > maxDim * 2) {
            sampleSize *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded = BitmapFactory.decodeFile(path, opts) ?: return null
        val longest = max(decoded.width, decoded.height)
        if (longest <= maxDim) return decoded
        val scale = maxDim.toFloat() / longest.toFloat()
        val scaled = Bitmap.createScaledBitmap(
            decoded,
            (decoded.width * scale).roundToInt().coerceAtLeast(1),
            (decoded.height * scale).roundToInt().coerceAtLeast(1),
            true
        )
        if (scaled != decoded) decoded.recycle()
        return scaled
    }

    suspend fun extractPdfText(
        context: Context,
        file: File,
        maxPages: Int = 3
    ): String = withContext(Dispatchers.IO) {
        ensureInitialized(context)
        if (!file.exists()) return@withContext ""
        runCatching {
            PDDocument.load(file).use { doc ->
                val stripper = PDFTextStripper().apply {
                    startPage = 1
                    endPage = doc.numberOfPages.coerceAtMost(maxPages).coerceAtLeast(1)
                    sortByPosition = true
                }
                stripper.getText(doc).trim()
            }
        }.getOrDefault("")
    }

    suspend fun createReconstructedTextPdf(
        context: Context,
        outFile: File,
        plan: AiDocumentPlan
    ) = withContext(Dispatchers.IO) {
        ensureInitialized(context)
        outFile.parentFile?.mkdirs()
        val pageW = plan.pageWidthPt.coerceIn(320f, 1600f)
        val pageH = plan.pageHeightPt.coerceIn(320f, 1600f)

        PDDocument().use { doc ->
            val page = PDPage(PDRectangle(pageW, pageH))
            doc.addPage(page)

            val fontCache = mutableMapOf<TextFontStyle, PDFont>()
            fun getFont(styleName: String): PDFont {
                val style = when (styleName.uppercase()) {
                    "SERIF" -> TextFontStyle.SERIF
                    "MONO" -> TextFontStyle.MONO
                    else -> TextFontStyle.SANS
                }
                return fontCache.getOrPut(style) { loadFontSafe(context, doc, style) }
            }

            PDPageContentStream(doc, page).use { cs ->
                // Crisp solid white page base
                cs.setNonStrokingColor(255, 255, 255)
                cs.addRect(0f, 0f, pageW, pageH)
                cs.fill()

                // Optional top header banner
                plan.headerBanner?.takeIf { it.enabled }?.let { banner ->
                    val bannerH = (banner.heightNorm.coerceIn(0.05f, 0.30f)) * pageH
                    val (br, bg, bb) = parseHexRgb(banner.fillHex, Triple(11, 19, 37))
                    cs.setNonStrokingColor(br, bg, bb)
                    cs.addRect(0f, pageH - bannerH, pageW, bannerH)
                    cs.fill()

                    val (ar, ag, ab) = parseHexRgb(plan.accentColorHex, Triple(37, 99, 235))
                    cs.setNonStrokingColor(ar, ag, ab)
                    cs.addRect(0f, pageH - bannerH - 3f, pageW, 3f)
                    cs.fill()

                    val (tr, tg, tb) = parseHexRgb(banner.titleColorHex, Triple(255, 255, 255))
                    val titleFont = getFont("SANS")
                    if (banner.titleText.isNotBlank()) {
                        drawSimpleText(
                            cs = cs,
                            font = titleFont,
                            size = 18f,
                            x = pageW * 0.06f,
                            y = pageH - bannerH * 0.44f,
                            text = banner.titleText,
                            r = tr,
                            g = tg,
                            b = tb
                        )
                    }
                    if (banner.subtitleText.isNotBlank()) {
                        drawSimpleText(
                            cs = cs,
                            font = getFont("MONO"),
                            size = 9.5f,
                            x = pageW * 0.06f,
                            y = pageH - bannerH * 0.72f,
                            text = banner.subtitleText,
                            r = tr,
                            g = tg,
                            b = tb
                        )
                    }
                }

                // Vector divider & signature baseline rules
                for (line in plan.dividerLines) {
                    val x1 = line.x1Norm.coerceIn(0f, 1f) * pageW
                    val y1 = (1f - line.y1Norm.coerceIn(0f, 1f)) * pageH
                    val x2 = line.x2Norm.coerceIn(0f, 1f) * pageW
                    val y2 = (1f - line.y2Norm.coerceIn(0f, 1f)) * pageH
                    val (lr, lg, lb) = parseHexRgb(line.colorHex, Triple(203, 213, 225))
                    cs.setStrokingColor(lr, lg, lb)
                    cs.setLineWidth(line.thicknessPt.coerceIn(0.4f, 6f))
                    cs.moveTo(x1, y1)
                    cs.lineTo(x2, y2)
                    cs.stroke()
                }

                // Structured vector table (e.g. Purchase Order / Invoice items)
                plan.table?.takeIf { it.headers.isNotEmpty() }?.let { table ->
                    drawStructuredTable(
                        cs = cs,
                        table = table,
                        pageW = pageW,
                        pageH = pageH,
                        sansFont = getFont("SANS"),
                        monoFont = getFont("MONO")
                    )
                }

                // All crisp vector text blocks
                for (block in plan.textBlocks) {
                    drawAiTextBlock(
                        cs = cs,
                        block = block,
                        pageW = pageW,
                        pageH = pageH,
                        font = getFont(block.fontStyle)
                    )
                }
            }

            doc.save(outFile)
        }
    }

    private fun drawStructuredTable(
        cs: PDPageContentStream,
        table: AiTableSpec,
        pageW: Float,
        pageH: Float,
        sansFont: PDFont,
        monoFont: PDFont
    ) {
        val colCount = table.headers.size.coerceAtLeast(1)
        val tableX = table.xNorm.coerceIn(0.03f, 0.4f) * pageW
        val tableTopY = (1f - table.yNorm.coerceIn(0.08f, 0.85f)) * pageH
        val tableW = table.widthNorm.coerceIn(0.4f, 0.94f) * pageW

        val rawWidths = if (table.columnWidthsNorm.size == colCount) {
            table.columnWidthsNorm.map { it.coerceAtLeast(0.05f) }
        } else {
            List(colCount) { 1f / colCount.toFloat() }
        }
        val widthSum = rawWidths.sum().coerceAtLeast(0.01f)
        val colWidthsPt = rawWidths.map { (it / widthSum) * tableW }

        val (hBgR, hBgG, hBgB) = parseHexRgb(table.headerBgHex, Triple(15, 23, 42))
        val (hTxR, hTxG, hTxB) = parseHexRgb(table.headerTextHex, Triple(255, 255, 255))
        val (bdR, bdG, bdB) = parseHexRgb(table.borderHex, Triple(203, 213, 225))

        val headerFontSize = 9f
        val cellFontSize = 9f
        val rowPadY = 6f
        val cellPadX = 6f
        val headerH = 24f

        // Header fill
        cs.setNonStrokingColor(hBgR, hBgG, hBgB)
        cs.addRect(tableX, tableTopY - headerH, tableW, headerH)
        cs.fill()

        var cursorX = tableX
        table.headers.forEachIndexed { idx, headerText ->
            val cw = colWidthsPt[idx]
            val clipped = fitSingleLine(headerText, sansFont, headerFontSize, (cw - cellPadX * 2).coerceAtLeast(12f))
            drawSimpleText(
                cs = cs,
                font = sansFont,
                size = headerFontSize,
                x = cursorX + cellPadX,
                y = tableTopY - headerH + 8f,
                text = clipped,
                r = hTxR,
                g = hTxG,
                b = hTxB
            )
            cursorX += cw
        }

        var currentTopY = tableTopY - headerH
        val rowHeights = mutableListOf<Float>()

        table.rows.forEachIndexed { rowIdx, row ->
            val wrappedCols = (0 until colCount).map { colIdx ->
                val raw = row.getOrNull(colIdx).orEmpty()
                val cw = colWidthsPt[colIdx]
                val f = if (looksNumericCell(raw)) monoFont else sansFont
                wrapTextLines(raw, f, cellFontSize, (cw - cellPadX * 2).coerceAtLeast(16f))
            }
            val maxLines = wrappedCols.maxOfOrNull { it.size }?.coerceAtLeast(1) ?: 1
            val lineH = cellFontSize * 1.32f
            val rowH = max(22f, maxLines * lineH + rowPadY * 2)
            if (currentTopY - rowH < 36f) return@forEachIndexed
            rowHeights.add(rowH)

            // Alternating subtle row tint
            if (rowIdx % 2 == 1) {
                cs.setNonStrokingColor(248, 250, 252)
                cs.addRect(tableX, currentTopY - rowH, tableW, rowH)
                cs.fill()
            }

            var cellX = tableX
            for (colIdx in 0 until colCount) {
                val cw = colWidthsPt[colIdx]
                val lines = wrappedCols[colIdx]
                val raw = row.getOrNull(colIdx).orEmpty()
                val isNumeric = looksNumericCell(raw)
                val fontToUse = if (isNumeric) monoFont else sansFont

                lines.forEachIndexed { lineIdx, line ->
                    val safeLine = sanitizeForFont(line, fontToUse)
                    val lineW = runCatching {
                        fontToUse.getStringWidth(safeLine) / 1000f * cellFontSize
                    }.getOrDefault(0f)
                    val textX = if (isNumeric && colIdx > 0) {
                        (cellX + cw - cellPadX - lineW).coerceAtLeast(cellX + cellPadX)
                    } else {
                        cellX + cellPadX
                    }
                    val textY = currentTopY - rowPadY - cellFontSize * 0.88f - lineIdx * lineH
                    drawSimpleText(
                        cs = cs,
                        font = fontToUse,
                        size = cellFontSize,
                        x = textX,
                        y = textY,
                        text = safeLine,
                        r = 30,
                        g = 41,
                        b = 59
                    )
                }
                cellX += cw
            }

            // Row bottom border
            cs.setStrokingColor(bdR, bdG, bdB)
            cs.setLineWidth(0.75f)
            cs.moveTo(tableX, currentTopY - rowH)
            cs.lineTo(tableX + tableW, currentTopY - rowH)
            cs.stroke()

            currentTopY -= rowH
        }

        // Outer border & column lines
        val totalTableH = headerH + rowHeights.sum()
        cs.setStrokingColor(bdR, bdG, bdB)
        cs.setLineWidth(0.85f)
        cs.addRect(tableX, tableTopY - totalTableH, tableW, totalTableH)
        cs.stroke()

        var divX = tableX
        for (idx in 0 until colCount - 1) {
            divX += colWidthsPt[idx]
            cs.moveTo(divX, tableTopY)
            cs.lineTo(divX, tableTopY - totalTableH)
            cs.stroke()
        }
    }

    private fun drawAiTextBlock(
        cs: PDPageContentStream,
        block: AiTextBlock,
        pageW: Float,
        pageH: Float,
        font: PDFont
    ) {
        if (block.text.isBlank()) return
        val fontSize = block.fontSizePt.coerceIn(6.5f, 36f)
        val lineH = fontSize * 1.32f
        val blockX = block.xNorm.coerceIn(0.02f, 0.94f) * pageW
        val blockW = (block.widthNorm.coerceIn(0.10f, 0.94f) * pageW)
            .coerceAtMost(pageW - blockX - 12f)
            .coerceAtLeast(36f)
        val startTopY = (1f - block.yNorm.coerceIn(0.01f, 0.97f)) * pageH

        val lines = wrapTextLines(block.text, font, fontSize, blockW)
        if (lines.isEmpty()) return

        block.backgroundHex?.takeIf { it.isNotBlank() }?.let { bgHex ->
            val (bgr, bgg, bgb) = parseHexRgb(bgHex, Triple(241, 245, 249))
            val boxH = lines.size * lineH + 8f
            cs.setNonStrokingColor(bgr, bgg, bgb)
            cs.addRect(blockX - 4f, startTopY - boxH + 4f, blockW + 8f, boxH)
            cs.fill()
        }

        val (tr, tg, tb) = parseHexRgb(block.colorHex, Triple(15, 23, 42))
        cs.setNonStrokingColor(tr, tg, tb)

        val alignUpper = block.align.uppercase()
        lines.forEachIndexed { idx, line ->
            val y = startTopY - fontSize * 0.88f - idx * lineH
            if (y < 14f) return@forEachIndexed
            val safeLine = sanitizeForFont(line, font)
            val lineW = runCatching { font.getStringWidth(safeLine) / 1000f * fontSize }.getOrDefault(0f)
            val x = when (alignUpper) {
                "CENTER" -> blockX + ((blockW - lineW) / 2f).coerceAtLeast(0f)
                "RIGHT" -> blockX + (blockW - lineW).coerceAtLeast(0f)
                else -> blockX
            }

            cs.beginText()
            cs.setFont(font, fontSize)
            cs.setTextMatrix(Matrix.getTranslateInstance(x, y))
            cs.showText(safeLine)
            cs.endText()

            if (block.isBold) {
                cs.beginText()
                cs.setFont(font, fontSize)
                cs.setTextMatrix(Matrix.getTranslateInstance(x + fontSize * 0.025f, y))
                cs.showText(safeLine)
                cs.endText()
            }
        }
    }

    private fun fitSingleLine(text: String, font: PDFont, size: Float, maxW: Float): String {
        val safe = sanitizeForFont(text, font)
        val w = runCatching { font.getStringWidth(safe) / 1000f * size }.getOrDefault(0f)
        if (w <= maxW || safe.length <= 3) return safe
        var end = safe.length
        while (end > 3) {
            val candidate = safe.substring(0, end) + "..."
            val cw = runCatching { font.getStringWidth(candidate) / 1000f * size }.getOrDefault(0f)
            if (cw <= maxW) return candidate
            end--
        }
        return safe.take(3)
    }

    private fun looksNumericCell(text: String): Boolean {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return false
        return trimmed.startsWith("Rp", ignoreCase = true) ||
            trimmed.startsWith("$") ||
            trimmed.all { it.isDigit() || it in setOf('.', ',', '-', '%', ' ') }
    }

    private fun parseHexRgb(hex: String?, fallback: Triple<Int, Int, Int>): Triple<Int, Int, Int> {
        if (hex.isNullOrBlank()) return fallback
        return runCatching {
            val clean = hex.trim().removePrefix("#")
            val parsed = Color.parseColor("#$clean")
            Triple(Color.red(parsed), Color.green(parsed), Color.blue(parsed))
        }.getOrDefault(fallback)
    }

    fun cleanGeneratedAssetBitmap(source: Bitmap, assetType: String): Bitmap {
        val softSource = if (source.config != Bitmap.Config.ARGB_8888) {
            source.copy(Bitmap.Config.ARGB_8888, false) ?: source
        } else {
            source
        }
        val w = softSource.width
        val h = softSource.height
        val pixels = IntArray(w * h)
        softSource.getPixels(pixels, 0, w, 0, 0, w, h)
        if (softSource != source && !softSource.isRecycled) {
            softSource.recycle()
        }

        val upperType = assetType.uppercase()
        if (upperType == "LOGO") {
            // Flood-fill near-white canvas from all 4 borders so inner white logo details stay intact
            val visited = BooleanArray(w * h)
            val queue = IntArray(w * h)
            var head = 0
            var tail = 0

            fun isOuterWhite(px: Int): Boolean {
                val a = (px ushr 24) and 0xFF
                if (a < 32) return true
                val r = (px ushr 16) and 0xFF
                val g = (px ushr 8) and 0xFF
                val b = px and 0xFF
                val maxC = max(r, max(g, b))
                val minC = min(r, min(g, b))
                return minC >= 224 && (maxC - minC) <= 24
            }

            fun enqueueIfWhite(x: Int, y: Int) {
                val idx = y * w + x
                if (!visited[idx] && isOuterWhite(pixels[idx])) {
                    visited[idx] = true
                    queue[tail++] = idx
                }
            }

            for (x in 0 until w) {
                enqueueIfWhite(x, 0)
                enqueueIfWhite(x, h - 1)
            }
            for (y in 0 until h) {
                enqueueIfWhite(0, y)
                enqueueIfWhite(w - 1, y)
            }

            while (head < tail) {
                val idx = queue[head++]
                pixels[idx] = 0x00000000
                val x = idx % w
                val y = idx / w
                if (x > 0) enqueueIfWhite(x - 1, y)
                if (x + 1 < w) enqueueIfWhite(x + 1, y)
                if (y > 0) enqueueIfWhite(x, y - 1)
                if (y + 1 < h) enqueueIfWhite(x, y + 1)
            }
        } else {
            // SIGNATURE and STAMP: extract crisp colored/black ink from white paper background
            for (i in pixels.indices) {
                val px = pixels[i]
                val a = (px ushr 24) and 0xFF
                if (a < 16) {
                    pixels[i] = 0x00000000
                    continue
                }
                val r = (px ushr 16) and 0xFF
                val g = (px ushr 8) and 0xFF
                val b = px and 0xFF
                val maxC = max(r, max(g, b))
                val minC = min(r, min(g, b))
                val luma = 0.299f * r + 0.587f * g + 0.114f * b
                val chroma = maxC - minC

                if (luma >= 232f && chroma <= 24) {
                    pixels[i] = 0x00000000
                } else if (luma >= 188f && chroma <= 30) {
                    val t = ((232f - luma) / 44f).coerceIn(0f, 1f)
                    val newA = (t * 255f).roundToInt().coerceIn(0, 255)
                    pixels[i] = Color.argb(newA, r, g, b)
                }
            }
        }

        // Compute tight bounding box of non-transparent pixels
        var minX = w
        var minY = h
        var maxX = -1
        var maxY = -1
        for (y in 0 until h) {
            val rowOffset = y * w
            for (x in 0 until w) {
                val alpha = (pixels[rowOffset + x] ushr 24) and 0xFF
                if (alpha > 12) {
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }

        val cleanedFull = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        cleanedFull.setPixels(pixels, 0, w, 0, 0, w, h)

        if (maxX <= minX || maxY <= minY) {
            return cleanedFull
        }

        val pad = 8
        val cropX = (minX - pad).coerceAtLeast(0)
        val cropY = (minY - pad).coerceAtLeast(0)
        val cropW = (maxX - minX + 1 + pad * 2).coerceAtMost(w - cropX)
        val cropH = (maxY - minY + 1 + pad * 2).coerceAtMost(h - cropY)
        val cropped = Bitmap.createBitmap(cleanedFull, cropX, cropY, cropW, cropH)
        if (cropped != cleanedFull) cleanedFull.recycle()
        return cropped
    }
}
