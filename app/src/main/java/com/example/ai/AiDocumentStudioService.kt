package com.example.ai

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import com.example.model.AssetCategory
import com.example.pdf.PdfEngine
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json

data class GeneratedVisualAssetResult(
    val spec: AiVisualAssetSpec,
    val category: AssetCategory,
    val bitmap: Bitmap
)

@OptIn(ExperimentalSerializationApi::class)
class AiDocumentStudioService(
    private val context: Context
) {
    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        explicitNulls = false
    }

    private val documentPlanSchema: Schema by lazy {
        Schema.obj(
            properties = mapOf(
                "shouldBuildPdf" to Schema.boolean(
                    description = "True if the user asks to create, edit, translate, or reconstruct a PDF document. False only for greetings or general Q&A with no document task."
                ),
                "projectTitle" to Schema.string(
                    description = "Short descriptive Indonesian title for the reconstructed PDF project, e.g. 'PO PT Pelayaran - PT A'"
                ),
                "designAnalysis" to Schema.string(
                    description = "Indonesian summary detailing the analyzed fonts, sizes, layout structure, color palette, and detected positions of Logo, Ink Stamp, and Signature."
                ),
                "assistantReply" to Schema.string(
                    description = "Clear Indonesian response explaining what was reconstructed, what text changes were made, and what visual assets (Logo, Stamp, Signature) will be generated."
                ),
                "pageWidthPt" to Schema.double(
                    description = "Target PDF page width in points (e.g. 595.28 for A4 portrait, 841.89 for A4 landscape)."
                ),
                "pageHeightPt" to Schema.double(
                    description = "Target PDF page height in points (e.g. 841.89 for A4 portrait, 595.28 for A4 landscape)."
                ),
                "primaryColorHex" to Schema.string(
                    description = "Primary hex color detected or matched from the document, e.g. #0B1325"
                ),
                "accentColorHex" to Schema.string(
                    description = "Accent hex color detected or matched from the document, e.g. #2563EB"
                ),
                "headerBanner" to Schema.obj(
                    properties = mapOf(
                        "enabled" to Schema.boolean(),
                        "heightNorm" to Schema.double(),
                        "fillHex" to Schema.string(),
                        "titleText" to Schema.string(),
                        "subtitleText" to Schema.string(),
                        "titleColorHex" to Schema.string()
                    ),
                    optionalProperties = listOf("subtitleText"),
                    nullable = true
                ),
                "textBlocks" to Schema.array(
                    items = Schema.obj(
                        properties = mapOf(
                            "text" to Schema.string(description = "Clean full text content for this block"),
                            "xNorm" to Schema.double(description = "Left edge X coordinate normalized 0.0 to 1.0"),
                            "yNorm" to Schema.double(description = "Top edge Y coordinate normalized 0.0 (top) to 1.0 (bottom)"),
                            "widthNorm" to Schema.double(description = "Width normalized 0.0 to 1.0"),
                            "fontStyle" to Schema.enumeration(listOf("SANS", "SERIF", "MONO")),
                            "fontSizePt" to Schema.double(description = "Font size in points, 7.0 to 28.0"),
                            "isBold" to Schema.boolean(),
                            "align" to Schema.enumeration(listOf("LEFT", "CENTER", "RIGHT")),
                            "colorHex" to Schema.string(description = "Text hex color e.g. #0F172A"),
                            "backgroundHex" to Schema.string(nullable = true)
                        ),
                        optionalProperties = listOf("backgroundHex")
                    ),
                    description = "All clean reconstructed text blocks in reading order, EXCLUDING any table rows already placed in table."
                ),
                "dividerLines" to Schema.array(
                    items = Schema.obj(
                        properties = mapOf(
                            "x1Norm" to Schema.double(),
                            "y1Norm" to Schema.double(),
                            "x2Norm" to Schema.double(),
                            "y2Norm" to Schema.double(),
                            "thicknessPt" to Schema.double(),
                            "colorHex" to Schema.string()
                        )
                    ),
                    description = "Horizontal divider rules and signature baseline rules."
                ),
                "table" to Schema.obj(
                    properties = mapOf(
                        "xNorm" to Schema.double(),
                        "yNorm" to Schema.double(),
                        "widthNorm" to Schema.double(),
                        "headerBgHex" to Schema.string(),
                        "headerTextHex" to Schema.string(),
                        "borderHex" to Schema.string(),
                        "columnWidthsNorm" to Schema.array(items = Schema.double()),
                        "headers" to Schema.array(items = Schema.string()),
                        "rows" to Schema.array(
                            items = Schema.array(items = Schema.string())
                        )
                    ),
                    nullable = true
                ),
                "visualAssets" to Schema.array(
                    items = Schema.obj(
                        properties = mapOf(
                            "assetType" to Schema.enumeration(listOf("LOGO", "STAMP", "SIGNATURE")),
                            "label" to Schema.string(),
                            "centerX" to Schema.double(description = "Normalized center X (0.0..1.0) on the reconstructed PDF"),
                            "centerY" to Schema.double(description = "Normalized center Y (0.0..1.0 from top) on the reconstructed PDF"),
                            "widthNorm" to Schema.double(description = "Normalized width (0.08..0.38)"),
                            "heightNorm" to Schema.double(description = "Normalized height (0.05..0.24)"),
                            "rotationDeg" to Schema.double(description = "Rotation in degrees, e.g. -8.0 for stamp or 0.0"),
                            "signerOrEntityName" to Schema.string(description = "Company or signer name printed on logo/stamp/signature"),
                            "useUserReferencePhotoIndex" to Schema.integer(
                                description = "0-based index of attached user reference photo to use for this asset, or -1 if none."
                            ),
                            "generationPrompt" to Schema.string(
                                description = "Detailed design brief for this LOGO, STAMP, or SIGNATURE vector graphic (colors, emblem motifs, seal wording, or signature stroke style)."
                            )
                        )
                    ),
                    description = "Visual assets (LOGO, STAMP, SIGNATURE) to design as sharp vectors one by one AFTER building the clean text PDF."
                )
            ),
            optionalProperties = listOf("headerBanner", "table")
        )
    }

    private val vectorAssetSchema: Schema by lazy {
        Schema.obj(
            properties = mapOf(
                "aspectRatio" to Schema.double(
                    description = "Canvas width/height ratio: 1.0 for round stamp or square logo emblem, 2.0-2.4 for signature or rectangular stamp."
                ),
                "primaryHex" to Schema.string(description = "Primary ink or brand hex color, e.g. #0B1325 or #1E3A8A"),
                "accentHex" to Schema.string(description = "Secondary accent hex color, e.g. #2563EB or #991B1B"),
                "inkDistress" to Schema.double(
                    description = "0.0 for crisp LOGO and SIGNATURE; 0.08 to 0.16 for authentic rubber STAMP ink texture."
                ),
                "shapes" to Schema.array(
                    items = Schema.obj(
                        properties = mapOf(
                            "kind" to Schema.enumeration(
                                listOf("CIRCLE", "RING", "RECT", "ROUNDED_RECT", "LINE", "STAR", "SHIELD", "DIAMOND", "HEXAGON")
                            ),
                            "cx" to Schema.double(description = "Center X (or start X1 for LINE) normalized 0.0..1.0"),
                            "cy" to Schema.double(description = "Center Y (or start Y1 for LINE) normalized 0.0..1.0"),
                            "rx" to Schema.double(description = "Half-width or radius normalized 0.02..0.48"),
                            "ry" to Schema.double(description = "Half-height or radius Y normalized 0.02..0.48"),
                            "x2" to Schema.double(description = "End X2 normalized 0.0..1.0 (used only for LINE)"),
                            "y2" to Schema.double(description = "End Y2 normalized 0.0..1.0 (used only for LINE)"),
                            "strokeWidthNorm" to Schema.double(description = "Stroke thickness normalized 0.005..0.05"),
                            "filled" to Schema.boolean(),
                            "colorHex" to Schema.string(),
                            "cornerRadiusNorm" to Schema.double(),
                            "starPoints" to Schema.integer(),
                            "rotationDeg" to Schema.double()
                        ),
                        optionalProperties = listOf("x2", "y2", "cornerRadiusNorm", "starPoints", "rotationDeg")
                    )
                ),
                "curvedTexts" to Schema.array(
                    items = Schema.obj(
                        properties = mapOf(
                            "text" to Schema.string(),
                            "cx" to Schema.double(),
                            "cy" to Schema.double(),
                            "radiusNorm" to Schema.double(),
                            "isTopArc" to Schema.boolean(),
                            "fontSizeNorm" to Schema.double(),
                            "colorHex" to Schema.string(),
                            "isBold" to Schema.boolean(),
                            "letterSpacing" to Schema.double()
                        ),
                        optionalProperties = listOf("letterSpacing")
                    )
                ),
                "labels" to Schema.array(
                    items = Schema.obj(
                        properties = mapOf(
                            "text" to Schema.string(),
                            "xNorm" to Schema.double(),
                            "yNorm" to Schema.double(),
                            "fontSizeNorm" to Schema.double(),
                            "colorHex" to Schema.string(),
                            "fontStyle" to Schema.enumeration(listOf("SANS", "SERIF", "MONO")),
                            "isBold" to Schema.boolean(),
                            "rotationDeg" to Schema.double(),
                            "letterSpacing" to Schema.double()
                        ),
                        optionalProperties = listOf("rotationDeg", "letterSpacing")
                    )
                ),
                "strokes" to Schema.array(
                    items = Schema.obj(
                        properties = mapOf(
                            "colorHex" to Schema.string(),
                            "strokeWidthNorm" to Schema.double(description = "Normalized stroke width 0.008..0.04"),
                            "closed" to Schema.boolean(),
                            "filled" to Schema.boolean(),
                            "taperEnds" to Schema.boolean(description = "True for natural fountain-pen signature ink pressure"),
                            "segments" to Schema.array(
                                items = Schema.obj(
                                    properties = mapOf(
                                        "cmd" to Schema.enumeration(listOf("M", "L", "Q", "C")),
                                        "x" to Schema.double(description = "Target point X normalized 0.0..1.0"),
                                        "y" to Schema.double(description = "Target point Y normalized 0.0..1.0"),
                                        "cx1" to Schema.double(description = "Control point 1 X normalized 0.0..1.0"),
                                        "cy1" to Schema.double(description = "Control point 1 Y normalized 0.0..1.0"),
                                        "cx2" to Schema.double(description = "Control point 2 X normalized 0.0..1.0"),
                                        "cy2" to Schema.double(description = "Control point 2 Y normalized 0.0..1.0")
                                    ),
                                    optionalProperties = listOf("cx1", "cy1", "cx2", "cy2")
                                )
                            )
                        )
                    )
                )
            )
        )
    }

    private fun buildPlanGenerationConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = documentPlanSchema
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private fun buildVectorAssetConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = vectorAssetSchema
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val systemPrompt = """
        Kamu adalah GawiPro AI Studio, arsitek rekonstruksi dokumen PDF profesional.
        Tugasmu ketika pengguna mengunggah PDF atau foto dokumen dan meminta modifikasi:
        1. PELAJARI DULU secara mendalam:
           - Desain keseluruhan, gaya font (SANS, SERIF, MONO), ukuran font (pt), tata letak kolom, garis pemisah, tabel, skema warna, serta ukuran & orientasi halaman PDF asli.
           - Identifikasi seluruh elemen teks (kepala surat, nomor dokumen, tanggal, pengirim, penerima, detail item, total, catatan, nama & jabatan penandatangan).
           - Identifikasi lokasi elemen visual yang sering buram atau tumpang tindih jika disalin mentah: LOGO perusahaan, STEMPEL tinta, dan TANDA TANGAN (TTD).
        2. REKONSTRUKSI BAGIAN TEKS DULU DENGAN RAPI:
           - Susun semua `textBlocks`, `dividerLines`, `headerBanner`, dan `table` agar seluruh teks yang diminta pengguna (termasuk perubahan pengirim/penerima, misal PO dari PT PELAYARAN untuk PT A) tersusun presisi tanpa tabrakan vertikal!
           - Pastikan jarak `yNorm` antar `textBlocks` dan `table` cukup lega agar teks tidak bertumpuk.
           - Sisakan ruang kosong yang rapi pada lokasi LOGO (misalnya kiri atas atau kanan atas kop surat), area STEMPEL, dan area TANDA TANGAN di atas garis tanda tangan & nama penandatangan.
        3. RENCANAKAN ASET VISUAL (`visualAssets`) UNTUK DIGENERATE SATU PER SATU SEBAGAI VEKTOR TAJAM:
           - LOGO: Deskripsikan desain logo korporat vektor yang tajam untuk perusahaan pengirim (inisial monogram, motif maritim/industri/geometris, palet warna dokumen).
           - STAMP: Deskripsikan stempel tinta resmi (lingkaran ganda atau persegi panjang) berwarna biru tinta `#1E3A8A` atau merah `#991B1B` beserta nama perusahaan pada lengkung teks.
           - SIGNATURE: Deskripsikan coretan tanda tangan pena tinta hitam/biru tua mengikuti nama penandatangan (`signerOrEntityName`) tanpa teks nama tercetak di bawahnya.
           - Jika pengguna melampirkan foto referensi (misalnya foto tanda tangan atau foto logo), set `useUserReferencePhotoIndex` ke indeks foto yang sesuai (0, 1, dst.) dan instruksikan agar gaya vektor meniru foto referensi tersebut.
        4. Pastikan `designAnalysis` dan `assistantReply` ditulis dalam Bahasa Indonesia yang jelas dan profesional.
    """.trimIndent()

    private val vectorAssetSystemPrompt = """
        Kamu adalah mesin desainer grafis vektor presisi untuk GawiPro AI Studio.
        Keluaranmu adalah spesifikasi vektor JSON yang dirender langsung ke kanvas transparan resolusi tinggi (koordinat ternormalisasi 0.0 s.d. 1.0 dari kiri-atas ke kanan-bawah).
        ATURAN KETAT PER JENIS ASET:
        1. LOGO (`aspectRatio = 1.0`, `inkDistress = 0.0`):
           - Rancang emblem perusahaan yang modern, seimbang, dan profesional menggunakan kombinasi `shapes` (mis. `RING` ganda, `SHIELD`, `HEXAGON`, `DIAMOND`, `STAR`, atau `strokes` gelombang/sayap/jangkar), serta monogram inisial di `labels` dan teks melengkung opsional di `curvedTexts`.
           - Jangan biarkan kanvas kosong; pastikan grafis mengisi rentang x/y sekitar 0.12..0.88.
           - Jika ada foto referensi terlampir, pelajari bentuk, warna, dan komposisi foto referensi lalu terjemahkan menjadi grafis vektor yang bersih.
        2. STAMP (`aspectRatio = 1.0` untuk stempel bundar atau `2.1` untuk stempel kotak, `inkDistress = 0.12`):
           - Untuk stempel bundar resmi: gunakan warna tinta `#1E3A8A` (biru tua) atau `#991B1B` (merah tua).
           - Buat `RING` luar tebal (`cx=0.5, cy=0.5, rx=0.44, strokeWidthNorm=0.024`), `RING` kedua (`rx=0.405, strokeWidthNorm=0.008`), dan `RING` dalam (`rx=0.26, strokeWidthNorm=0.013`).
           - Isi `curvedTexts`: lengkung atas (`isTopArc=true, radiusNorm=0.33, fontSizeNorm=0.068`) bertuliskan NAMA PERUSAHAAN HURUF KAPITAL, dan lengkung bawah (`isTopArc=false, radiusNorm=0.33, fontSizeNorm=0.058`) bertuliskan kota/keterangan/bintang (mis. "★ INDONESIA ★" atau "★ ★ ★").
           - Di tengah (`0.5, 0.5`), tambahkan `labels` inisial/monogram atau kata singkat ("RESMI" / inisial PT) dan garis pemisah horizontal tipis atau bintang kecil.
        3. SIGNATURE (`aspectRatio = 2.2`, `inkDistress = 0.0`):
           - `shapes` = [], `curvedTexts` = [], `labels` = [] (DILARANG keras menulis huruf ketikan pada tanda tangan!).
           - Gambar tanda tangan HANYA melalui `strokes` menggunakan `taperEnds = true`, `closed = false`, `filled = false`, `strokeWidthNorm = 0.018..0.026`, tinta `#0F172A` atau `#1E3A8A`.
           - Buat 2 s.d. 4 guratan pena kaligrafi (`M` diikuti rangkaian banyak segmen `C` cubic Bezier dan `Q` quadratic Bezier yang luwes) membentuk inisial nama penandatangan di sebelah kiri (mis. lengkungan tinggi ke atas `y=0.15` lalu turun `y=0.72`), bersambung ke gelombang kursif miring dinamis ke kanan (`x=0.28..0.80`), dan diakhiri garis bawah menyapu (`x=0.20..0.90, y=0.78..0.66`).
           - Jika ada foto referensi tanda tangan terlampir, tiru secara akurat arah tarikan, proporsi lengkungan, dan kemiringan goresan dari foto tersebut!
    """.trimIndent()

    private val primaryPlanModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildPlanGenerationConfig(ThinkingLevel.LOW),
            systemInstruction = content { text(systemPrompt) }
        )
    }

    private val fallbackPlanModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildPlanGenerationConfig(ThinkingLevel.MINIMAL),
            systemInstruction = content { text(systemPrompt) }
        )
    }

    private val primaryVectorAssetModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildVectorAssetConfig(ThinkingLevel.LOW),
            systemInstruction = content { text(vectorAssetSystemPrompt) }
        )
    }

    private val fallbackVectorAssetModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildVectorAssetConfig(ThinkingLevel.MINIMAL),
            systemInstruction = content { text(vectorAssetSystemPrompt) }
        )
    }

    suspend fun analyzeAndPlanDocument(
        userPrompt: String,
        attachedPdf: ChatAttachmentPdf?,
        attachedPhotos: List<ChatAttachmentPhoto>,
        recentConversationContext: String
    ): AiDocumentPlan = withContext(Dispatchers.IO) {
        val renderedPdfBitmaps = mutableListOf<Bitmap>()
        val extractedPdfText = StringBuilder()
        var pdfDimInfo = "Tidak ada PDF terlampir (gunakan A4 Potret 595.28 x 841.89 pt jika membuat dokumen baru)."

        if (attachedPdf != null && attachedPdf.localFile.exists()) {
            val meta = PdfEngine.inspectPdf(attachedPdf.localFile)
            pdfDimInfo = "PDF '${attachedPdf.fileName}': ${meta.pageCount} halaman, ukuran halaman 1 = ${meta.firstPageWidthPt} x ${meta.firstPageHeightPt} pt."
            val pagesToRender = meta.pageCount.coerceIn(1, 2)
            for (i in 0 until pagesToRender) {
                val width = if (i == 0) 1100 else 860
                PdfEngine.renderPage(attachedPdf.localFile, i, targetWidthPx = width)?.bitmap?.let { bmp ->
                    renderedPdfBitmaps.add(bmp)
                }
            }
            extractedPdfText.append(PdfEngine.extractPdfText(context, attachedPdf.localFile, maxPages = 2))
        }

        val referenceBitmaps = attachedPhotos.mapNotNull { photo ->
            decodeBoundedBitmap(photo.localFile, maxDim = 1024)
        }

        try {
            val promptTextBody = buildString {
                appendLine("Instruksi Pengguna: ${userPrompt.ifBlank { "Pelajari dokumen ini dan buat ulang dengan rapi beserta logo, stempel, dan tanda tangan yang tajam." }}")
                appendLine("Info Dokumen: $pdfDimInfo")
                if (recentConversationContext.isNotBlank()) {
                    appendLine("Konteks Percakapan Sebelumnya:\n$recentConversationContext")
                }
                if (extractedPdfText.isNotBlank()) {
                    appendLine("Teks Terekstrak dari PDF Asli:\n${extractedPdfText.toString().take(5000)}")
                }
            }

            val requestContent = content {
                text(promptTextBody)
                renderedPdfBitmaps.forEachIndexed { idx, bmp ->
                    text("Gambar halaman ${idx + 1} dari PDF asli (pelajari desain, font, ukuran, tata letak, warna, logo, stempel & TTD):")
                    image(bmp)
                }
                referenceBitmaps.forEachIndexed { idx, bmp ->
                    text("Foto Referensi Pengguna #${idx} (gunakan sebagai referensi TTD/Logo/Dokumen sesuai instruksi pengguna):")
                    image(bmp)
                }
            }

            val rawJson = runWithFallback(primaryPlanModel, fallbackPlanModel) { model ->
                val sb = StringBuilder()
                model.generateContentStream(requestContent).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        sb.append(delta)
                    }
                }
                sb.toString()
            }

            if (rawJson.isBlank()) {
                error("Model AI mengembalikan respons kosong. Silakan coba lagi.")
            }

            json.decodeFromString<AiDocumentPlan>(rawJson)
        } finally {
            renderedPdfBitmaps.forEach { if (!it.isRecycled) it.recycle() }
            referenceBitmaps.forEach { if (!it.isRecycled) it.recycle() }
        }
    }

    suspend fun generateSingleVisualAsset(
        spec: AiVisualAssetSpec,
        attachedPhotos: List<ChatAttachmentPhoto>
    ): GeneratedVisualAssetResult = withContext(Dispatchers.IO) {
        val category = when (spec.assetType.uppercase()) {
            "LOGO" -> AssetCategory.LOGO
            "STAMP" -> AssetCategory.STAMP
            else -> AssetCategory.SIGNATURE
        }

        val refBitmap = spec.useUserReferencePhotoIndex
            .takeIf { it in attachedPhotos.indices }
            ?.let { idx -> decodeBoundedBitmap(attachedPhotos[idx].localFile, maxDim = 1024) }

        val entityName = spec.signerOrEntityName.ifBlank { spec.label }
        val vectorPrompt = buildString {
            appendLine("Jenis Aset: ${spec.assetType.uppercase()}")
            appendLine("Nama Entitas / Penandatangan: $entityName")
            appendLine("Label Aset: ${spec.label}")
            appendLine("Arahan Desain dari Analisis Dokumen: ${spec.generationPrompt}")
            if (refBitmap != null) {
                appendLine("Terdapat gambar referensi pengguna terlampir. Analisis dan replikasi bentuk/goresannya ke dalam desain vektor yang tajam dan bersih.")
            }
            when (category) {
                AssetCategory.LOGO -> appendLine("Buat desain logo korporat vektor beresolusi tinggi dengan shapes dan monogram/label tajam.")
                AssetCategory.STAMP -> appendLine("Buat desain stempel tinta resmi (lingkaran ganda dengan curvedTexts nama perusahaan atau kotak tegas) lengkap dengan inkDistress ringan ~0.12.")
                else -> appendLine("Buat tanda tangan pena kaligrafi yang alami dan artistik mengikuti nama '$entityName' hanya menggunakan Bezier strokes (taperEnds=true, tanpa huruf ketikan).")
            }
        }

        try {
            val requestContent = content {
                if (refBitmap != null) {
                    image(refBitmap)
                }
                text(vectorPrompt)
            }

            val rawJson = runWithFallback(primaryVectorAssetModel, fallbackVectorAssetModel) { model ->
                val sb = StringBuilder()
                model.generateContentStream(requestContent).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        sb.append(delta)
                    }
                }
                sb.toString()
            }

            if (rawJson.isBlank()) {
                error("AI mengembalikan spesifikasi vektor kosong untuk ${spec.label}.")
            }

            val vectorDesign = json.decodeFromString<AiVectorAssetDesign>(rawJson)
            if (vectorDesign.shapes.isEmpty() &&
                vectorDesign.strokes.isEmpty() &&
                vectorDesign.labels.isEmpty() &&
                vectorDesign.curvedTexts.isEmpty()
            ) {
                error("Spesifikasi vektor AI untuk ${spec.label} tidak memiliki elemen gambar.")
            }

            val renderedBitmap = VectorAssetRenderer.renderToBitmap(
                context = context,
                design = vectorDesign,
                assetType = spec.assetType
            )

            GeneratedVisualAssetResult(
                spec = spec,
                category = category,
                bitmap = renderedBitmap
            )
        } finally {
            if (refBitmap != null && !refBitmap.isRecycled) {
                refBitmap.recycle()
            }
        }
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model timed out after ${PRIMARY_TIMEOUT_MS}ms; falling back", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) {
                throw e
            }
            Log.w(TAG, "Primary model hit transient failure; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback) }
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase()
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { it in message }
        }
        return false
    }

    private fun decodeBoundedBitmap(file: File, maxDim: Int): Bitmap? {
        if (!file.exists()) return null
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, boundsOpts)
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
        val decoded = BitmapFactory.decodeFile(file.absolutePath, opts) ?: return null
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

    companion object {
        private const val TAG = "AiDocumentStudioService"
        private const val PRIMARY_TIMEOUT_MS = 25_000L
        private const val FALLBACK_TIMEOUT_MS = 35_000L
        private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
        private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
        private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
            "unavailable",
            "overloaded",
            "high demand",
            "resource exhausted",
            "resource_exhausted",
            "quota",
            "rate limit",
            "too many requests",
            "deadline exceeded"
        )
    }
}
