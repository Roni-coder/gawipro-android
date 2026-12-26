package com.example.data.repository

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.net.Uri
import android.provider.OpenableColumns
import com.example.ai.AiDocumentPlan
import com.example.ai.ChatAttachmentPdf
import com.example.ai.ChatAttachmentPhoto
import com.example.data.local.AssetEntity
import com.example.data.local.ProjectEntity
import com.example.data.local.StudioDao
import com.example.model.AssetCategory
import com.example.model.ExportQuality
import com.example.model.ImageElement
import com.example.model.PageElement
import com.example.model.PdfPageSizeOption
import com.example.model.StarterTemplate
import com.example.pdf.PdfEngine
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class StudioRepository(
    private val context: Context,
    private val dao: StudioDao
) {
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val projectsDir = File(context.filesDir, "projects").apply { mkdirs() }
    private val thumbnailsDir = File(context.filesDir, "thumbnails").apply { mkdirs() }
    private val exportsDir = File(context.filesDir, "exports").apply { mkdirs() }
    private val assetsDir = File(context.filesDir, "assets").apply { mkdirs() }
    private val chatUploadsDir = File(context.filesDir, "chat_uploads").apply { mkdirs() }

    val projectsFlow: Flow<List<ProjectEntity>> = dao.observeProjects()
    val assetsFlow: Flow<List<AssetEntity>> = dao.observeAssets()

    suspend fun stageChatPdfAttachment(uri: Uri): ChatAttachmentPdf = withContext(Dispatchers.IO) {
        val displayName = resolveDisplayName(uri) ?: "Dokumen_${System.currentTimeMillis()}.pdf"
        val outFile = File(chatUploadsDir, "pdf_${UUID.randomUUID().toString().take(8)}.pdf")
        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(outFile).use { output -> input.copyTo(output) }
        } ?: error("Tidak dapat membaca file PDF yang dipilih.")
        inspectAndBuildAttachment(outFile, displayName, uri)
    }

    suspend fun stageBundledSimulationPdf(): ChatAttachmentPdf = withContext(Dispatchers.IO) {
        val outFile = File(chatUploadsDir, "simulasi_po_bintang_bahari.pdf")
        context.assets.open("simulasi_po_bintang_bahari.pdf").use { input ->
            FileOutputStream(outFile).use { output -> input.copyTo(output) }
        }
        inspectAndBuildAttachment(
            pdfFile = outFile,
            displayName = "PO_PT_Bintang_Bahari_Maritim_8KL.pdf",
            uri = Uri.fromFile(outFile)
        )
    }

    suspend fun importBundledSimulationProject(): ProjectEntity = withContext(Dispatchers.IO) {
        val idToken = UUID.randomUUID().toString().take(8)
        val destPdf = File(projectsDir, "${idToken}_simulasi_po.pdf")
        context.assets.open("simulasi_po_bintang_bahari.pdf").use { input ->
            FileOutputStream(destPdf).use { output -> input.copyTo(output) }
        }
        createProjectFromFile("Simulasi PO Bintang Bahari", destPdf)
    }

    private suspend fun inspectAndBuildAttachment(
        pdfFile: File,
        displayName: String,
        uri: Uri
    ): ChatAttachmentPdf {
        val meta = PdfEngine.inspectPdf(pdfFile)
        val dimLabel = "${meta.firstPageWidthPt.toInt()}×${meta.firstPageHeightPt.toInt()} pt"
        val thumbFile = File(chatUploadsDir, "${pdfFile.nameWithoutExtension}_thumb.png")
        val thumbOk = PdfEngine.generateThumbnail(pdfFile, thumbFile)
        return ChatAttachmentPdf(
            uri = uri,
            fileName = displayName,
            localFile = pdfFile,
            pageCount = meta.pageCount,
            dimensionsLabel = dimLabel,
            previewThumbPath = if (thumbOk) thumbFile.absolutePath else null
        )
    }

    suspend fun stageChatPhotoAttachment(uri: Uri): ChatAttachmentPhoto = withContext(Dispatchers.IO) {
        val displayName = resolveDisplayName(uri) ?: "Foto_${System.currentTimeMillis()}.jpg"
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: error("Tidak dapat membaca foto yang dipilih.")
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, boundsOpts)
        val srcW = boundsOpts.outWidth
        val srcH = boundsOpts.outHeight
        if (srcW <= 0 || srcH <= 0) {
            error("Format foto tidak didukung. Gunakan PNG, JPG, atau WEBP.")
        }
        var sampleSize = 1
        while (maxOf(srcW / sampleSize, srcH / sampleSize) > 1280 * 2) {
            sampleSize *= 2
        }
        val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
        val decoded = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
            ?: error("Format foto tidak didukung. Gunakan PNG, JPG, atau WEBP.")
        val longest = maxOf(decoded.width, decoded.height)
        val finalBmp = if (longest > 1280) {
            val scale = 1280f / longest.toFloat()
            val scaled = Bitmap.createScaledBitmap(
                decoded,
                (decoded.width * scale).toInt().coerceAtLeast(1),
                (decoded.height * scale).toInt().coerceAtLeast(1),
                true
            )
            if (scaled != decoded) decoded.recycle()
            scaled
        } else {
            decoded
        }
        val outFile = File(chatUploadsDir, "photo_${UUID.randomUUID().toString().take(8)}.jpg")
        FileOutputStream(outFile).use { fos ->
            finalBmp.compress(Bitmap.CompressFormat.JPEG, 88, fos)
        }
        finalBmp.recycle()
        ChatAttachmentPhoto(
            id = UUID.randomUUID().toString(),
            uri = uri,
            fileName = displayName,
            localFile = outFile
        )
    }

    suspend fun saveAiAssetBitmap(
        bitmap: Bitmap,
        name: String,
        category: AssetCategory
    ): AssetEntity = withContext(Dispatchers.IO) {
        val prefix = category.name.lowercase()
        val outFile = File(assetsDir, "${prefix}_${UUID.randomUUID().toString().take(8)}.png")
        FileOutputStream(outFile).use { fos ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, fos)
        }
        val entity = AssetEntity(
            name = name.ifBlank { category.displayName },
            category = category.name,
            filePath = outFile.absolutePath,
            widthPx = bitmap.width,
            heightPx = bitmap.height,
            isBuiltIn = false
        )
        val id = dao.insertAsset(entity)
        entity.copy(id = id)
    }

    suspend fun createAiTextBasePdf(plan: AiDocumentPlan): File = withContext(Dispatchers.IO) {
        val idToken = UUID.randomUUID().toString().take(8)
        val basePdf = File(projectsDir, "${idToken}_ai_text_base.pdf")
        PdfEngine.createReconstructedTextPdf(context, basePdf, plan)
        basePdf
    }

    suspend fun finalizeAiReconstructedProject(
        title: String,
        baseTextPdf: File,
        imageElements: List<ImageElement>,
        quality: ExportQuality
    ): Triple<ProjectEntity, File, File?> = withContext(Dispatchers.IO) {
        val safeTitle = title.ifBlank { "Dokumen GawiPro AI" }
        val safeName = safeTitle.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "GawiPro_AI" }
        val finalExportFile = File(exportsDir, "${safeName}_${System.currentTimeMillis()}.pdf")

        PdfEngine.exportPdf(
            context = context,
            sourceFile = baseTextPdf,
            destFile = finalExportFile,
            elements = imageElements,
            quality = quality
        )

        val thumbFile = File(thumbnailsDir, "${baseTextPdf.nameWithoutExtension}_final_thumb.png")
        val thumbOk = PdfEngine.generateThumbnail(finalExportFile, thumbFile)
        val metadata = PdfEngine.inspectPdf(finalExportFile)

        val entity = ProjectEntity(
            name = safeTitle,
            sourcePdfPath = baseTextPdf.absolutePath,
            thumbnailPath = if (thumbOk) thumbFile.absolutePath else null,
            pageCount = metadata.pageCount,
            fileSizeBytes = metadata.fileSizeBytes,
            elementCount = imageElements.size,
            elementsJson = json.encodeToString<List<PageElement>>(imageElements),
            lastExportPath = finalExportFile.absolutePath,
            lastExportedAt = System.currentTimeMillis()
        )
        val rowId = dao.insertProject(entity)
        val savedProject = entity.copy(id = rowId)
        Triple(savedProject, finalExportFile, if (thumbOk) thumbFile else null)
    }

    suspend fun ensureBuiltInAssets() = withContext(Dispatchers.IO) {
        if (dao.getAssetCount() > 0) return@withContext

        createStampAsset(
            fileName = "stamp_approved.png",
            displayName = "APPROVED Stamp",
            category = AssetCategory.STAMP,
            title = "APPROVED",
            subtitle = "VERIFIED · GAWIPRO",
            strokeColor = Color.rgb(16, 185, 129),
            fillAlpha = 28
        )
        createStampAsset(
            fileName = "stamp_confidential.png",
            displayName = "CONFIDENTIAL Stamp",
            category = AssetCategory.STAMP,
            title = "CONFIDENTIAL",
            subtitle = "AUTHORIZED ONLY",
            strokeColor = Color.rgb(239, 68, 68),
            fillAlpha = 26
        )
        createStampAsset(
            fileName = "stamp_verified.png",
            displayName = "VERIFIED Stamp",
            category = AssetCategory.STAMP,
            title = "VERIFIED",
            subtitle = "DIGITAL STUDIO",
            strokeColor = Color.rgb(37, 99, 235),
            fillAlpha = 28
        )
        createStampAsset(
            fileName = "stamp_paid.png",
            displayName = "PAID / LUNAS Stamp",
            category = AssetCategory.STAMP,
            title = "PAID · LUNAS",
            subtitle = "SETTLED IN FULL",
            strokeColor = Color.rgb(245, 158, 11),
            fillAlpha = 28
        )
        createLogoSealAsset()
    }

    private suspend fun createStampAsset(
        fileName: String,
        displayName: String,
        category: AssetCategory,
        title: String,
        subtitle: String,
        strokeColor: Int,
        fillAlpha: Int
    ) {
        val w = 640
        val h = 240
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.TRANSPARENT)

        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(fillAlpha, Color.red(strokeColor), Color.green(strokeColor), Color.blue(strokeColor))
            style = Paint.Style.FILL
        }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = strokeColor
            style = Paint.Style.STROKE
            strokeWidth = 10f
        }
        val innerBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = strokeColor
            style = Paint.Style.STROKE
            strokeWidth = 3f
        }

        val outerRect = RectF(16f, 16f, w - 16f, h - 16f)
        val innerRect = RectF(28f, 28f, w - 28f, h - 28f)
        canvas.drawRoundRect(outerRect, 24f, 24f, bgPaint)
        canvas.drawRoundRect(outerRect, 24f, 24f, borderPaint)
        canvas.drawRoundRect(innerRect, 16f, 16f, innerBorderPaint)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = strokeColor
            textAlign = Paint.Align.CENTER
            textSize = 62f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            letterSpacing = 0.08f
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = strokeColor
            textAlign = Paint.Align.CENTER
            textSize = 24f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            letterSpacing = 0.14f
        }

        canvas.drawText(title, w / 2f, 128f, titlePaint)
        canvas.drawText(subtitle, w / 2f, 176f, subPaint)

        val outFile = File(assetsDir, fileName)
        FileOutputStream(outFile).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bmp.recycle()

        dao.insertAsset(
            AssetEntity(
                name = displayName,
                category = category.name,
                filePath = outFile.absolutePath,
                widthPx = w,
                heightPx = h,
                isBuiltIn = true
            )
        )
    }

    private suspend fun createLogoSealAsset() {
        val size = 420
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val cx = size / 2f
        val cy = size / 2f

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(26, 37, 99, 235)
            style = Paint.Style.FILL
        }
        val outerRing = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(37, 99, 235)
            style = Paint.Style.STROKE
            strokeWidth = 10f
        }
        val innerRing = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(56, 189, 248)
            style = Paint.Style.STROKE
            strokeWidth = 4f
        }
        canvas.drawCircle(cx, cy, 186f, fillPaint)
        canvas.drawCircle(cx, cy, 186f, outerRing)
        canvas.drawCircle(cx, cy, 154f, innerRing)

        val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(15, 23, 42)
            textAlign = Paint.Align.CENTER
            textSize = 44f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val tagPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(37, 99, 235)
            textAlign = Paint.Align.CENTER
            textSize = 22f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            letterSpacing = 0.12f
        }
        canvas.drawText("GAWIPRO", cx, cy - 6f, brandPaint)
        canvas.drawText("CERTIFIED SEAL", cx, cy + 34f, tagPaint)

        val outFile = File(assetsDir, "logo_gawipro_seal.png")
        FileOutputStream(outFile).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bmp.recycle()

        dao.insertAsset(
            AssetEntity(
                name = "GawiPro Certified Seal",
                category = AssetCategory.LOGO.name,
                filePath = outFile.absolutePath,
                widthPx = size,
                heightPx = size,
                isBuiltIn = true
            )
        )
    }

    suspend fun importPdfFromUri(uri: Uri): ProjectEntity = withContext(Dispatchers.IO) {
        val displayName = resolveDisplayName(uri) ?: "Document_${System.currentTimeMillis()}.pdf"
        val cleanTitle = displayName.removeSuffix(".pdf").ifBlank { "Untitled Document" }
        val idToken = UUID.randomUUID().toString().take(8)
        val destPdf = File(projectsDir, "${idToken}_source.pdf")

        context.contentResolver.openInputStream(uri)?.use { input ->
            FileOutputStream(destPdf).use { output -> input.copyTo(output) }
        } ?: error("Unable to open selected PDF file.")

        createProjectFromFile(cleanTitle, destPdf)
    }

    suspend fun createBlankProject(
        title: String,
        pageSize: PdfPageSizeOption,
        pageCount: Int
    ): ProjectEntity = withContext(Dispatchers.IO) {
        val idToken = UUID.randomUUID().toString().take(8)
        val destPdf = File(projectsDir, "${idToken}_blank.pdf")
        PdfEngine.createBlankPdf(context, destPdf, pageSize, pageCount)
        createProjectFromFile(title.ifBlank { "Blank Studio PDF" }, destPdf)
    }

    suspend fun createTemplateProject(template: StarterTemplate): ProjectEntity = withContext(Dispatchers.IO) {
        val idToken = UUID.randomUUID().toString().take(8)
        val destPdf = File(projectsDir, "${idToken}_template.pdf")
        PdfEngine.createStarterTemplatePdf(context, destPdf, template)
        createProjectFromFile(template.title, destPdf)
    }

    private suspend fun createProjectFromFile(title: String, pdfFile: File): ProjectEntity {
        val metadata = PdfEngine.inspectPdf(pdfFile)
        val thumbFile = File(thumbnailsDir, "${pdfFile.nameWithoutExtension}_thumb.png")
        val thumbOk = PdfEngine.generateThumbnail(pdfFile, thumbFile)

        val entity = ProjectEntity(
            name = title,
            sourcePdfPath = pdfFile.absolutePath,
            thumbnailPath = if (thumbOk) thumbFile.absolutePath else null,
            pageCount = metadata.pageCount,
            fileSizeBytes = metadata.fileSizeBytes,
            elementCount = 0,
            elementsJson = "[]"
        )
        val rowId = dao.insertProject(entity)
        return entity.copy(id = rowId)
    }

    suspend fun getProject(projectId: Long): ProjectEntity? = withContext(Dispatchers.IO) {
        dao.getProjectById(projectId)
    }

    fun decodeElements(elementsJson: String): List<PageElement> {
        return runCatching {
            json.decodeFromString<List<PageElement>>(elementsJson)
        }.getOrDefault(emptyList())
    }

    suspend fun saveProjectElements(
        projectId: Long,
        elements: List<PageElement>,
        newName: String? = null
    ) = withContext(Dispatchers.IO) {
        val existing = dao.getProjectById(projectId) ?: return@withContext
        val encoded = json.encodeToString(elements)
        dao.updateProject(
            existing.copy(
                name = newName ?: existing.name,
                elementCount = elements.size,
                elementsJson = encoded,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun renameProject(projectId: Long, newName: String) = withContext(Dispatchers.IO) {
        val existing = dao.getProjectById(projectId) ?: return@withContext
        dao.updateProject(existing.copy(name = newName.trim().ifBlank { existing.name }, updatedAt = System.currentTimeMillis()))
    }

    suspend fun duplicateProject(projectId: Long): ProjectEntity? = withContext(Dispatchers.IO) {
        val existing = dao.getProjectById(projectId) ?: return@withContext null
        val src = File(existing.sourcePdfPath)
        if (!src.exists()) return@withContext null
        val copyFile = File(projectsDir, "${UUID.randomUUID().toString().take(8)}_copy.pdf")
        src.copyTo(copyFile, overwrite = true)

        val thumbCopy = File(thumbnailsDir, "${copyFile.nameWithoutExtension}_thumb.png")
        existing.thumbnailPath?.let { File(it) }?.takeIf { it.exists() }?.copyTo(thumbCopy, overwrite = true)

        val copyEntity = existing.copy(
            id = 0L,
            name = "${existing.name} (Copy)",
            sourcePdfPath = copyFile.absolutePath,
            thumbnailPath = if (thumbCopy.exists()) thumbCopy.absolutePath else null,
            lastExportPath = null,
            lastExportedAt = null,
            createdAt = System.currentTimeMillis(),
            updatedAt = System.currentTimeMillis()
        )
        val newId = dao.insertProject(copyEntity)
        copyEntity.copy(id = newId)
    }

    suspend fun deleteProject(project: ProjectEntity) = withContext(Dispatchers.IO) {
        dao.deleteProjectById(project.id)
        runCatching { File(project.sourcePdfPath).delete() }
        runCatching { project.thumbnailPath?.let { File(it).delete() } }
        runCatching { project.lastExportPath?.let { File(it).delete() } }
    }

    suspend fun importImageAssetFromUri(
        uri: Uri,
        category: AssetCategory = AssetCategory.IMAGE,
        customName: String? = null
    ): AssetEntity = withContext(Dispatchers.IO) {
        val rawName = customName ?: resolveDisplayName(uri) ?: "Image_${System.currentTimeMillis()}"
        val cleanName = rawName.substringBeforeLast('.').ifBlank { "Studio Image" }

        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: error("Could not read selected image.")
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, boundsOpts)
        val srcW = boundsOpts.outWidth
        val srcH = boundsOpts.outHeight
        if (srcW <= 0 || srcH <= 0) {
            error("Unsupported image format. Please use PNG, JPG, or WEBP.")
        }
        var sampleSize = 1
        while (maxOf(srcW / sampleSize, srcH / sampleSize) > 1600 * 2) {
            sampleSize *= 2
        }
        val decoded = BitmapFactory.decodeByteArray(
            bytes,
            0,
            bytes.size,
            BitmapFactory.Options().apply { inSampleSize = sampleSize }
        ) ?: error("Unsupported image format. Please use PNG, JPG, or WEBP.")

        val longest = maxOf(decoded.width, decoded.height)
        val bitmap = if (longest > 1600) {
            val scale = 1600f / longest.toFloat()
            val scaled = Bitmap.createScaledBitmap(
                decoded,
                (decoded.width * scale).toInt().coerceAtLeast(1),
                (decoded.height * scale).toInt().coerceAtLeast(1),
                true
            )
            if (scaled != decoded) decoded.recycle()
            scaled
        } else {
            decoded
        }

        val outFile = File(assetsDir, "asset_${UUID.randomUUID().toString().take(8)}.png")
        FileOutputStream(outFile).use { fos ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 95, fos)
        }
        val w = bitmap.width
        val h = bitmap.height
        bitmap.recycle()

        val entity = AssetEntity(
            name = cleanName,
            category = category.name,
            filePath = outFile.absolutePath,
            widthPx = w,
            heightPx = h,
            isBuiltIn = false
        )
        val id = dao.insertAsset(entity)
        entity.copy(id = id)
    }

    suspend fun saveSignatureBitmap(
        bitmap: Bitmap,
        name: String = "Signature"
    ): AssetEntity = withContext(Dispatchers.IO) {
        val outFile = File(assetsDir, "sig_${UUID.randomUUID().toString().take(8)}.png")
        FileOutputStream(outFile).use { fos ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, fos)
        }
        val entity = AssetEntity(
            name = name,
            category = AssetCategory.SIGNATURE.name,
            filePath = outFile.absolutePath,
            widthPx = bitmap.width,
            heightPx = bitmap.height,
            isBuiltIn = false
        )
        val id = dao.insertAsset(entity)
        entity.copy(id = id)
    }

    suspend fun deleteAsset(asset: AssetEntity) = withContext(Dispatchers.IO) {
        dao.deleteAssetById(asset.id)
        runCatching { File(asset.filePath).delete() }
    }

    suspend fun exportProjectToInternalFile(
        projectId: Long,
        elements: List<PageElement>,
        quality: ExportQuality
    ): File = withContext(Dispatchers.IO) {
        val project = dao.getProjectById(projectId) ?: error("Project not found")
        val sourceFile = File(project.sourcePdfPath)
        if (!sourceFile.exists()) error("Source PDF is missing")

        val safeFileName = project.name.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "GawiPro_Export" }
        val outFile = File(exportsDir, "${safeFileName}_${System.currentTimeMillis()}.pdf")

        PdfEngine.exportPdf(
            context = context,
            sourceFile = sourceFile,
            destFile = outFile,
            elements = elements,
            quality = quality
        )

        dao.updateProject(
            project.copy(
                elementCount = elements.size,
                elementsJson = json.encodeToString(elements),
                lastExportPath = outFile.absolutePath,
                lastExportedAt = System.currentTimeMillis(),
                updatedAt = System.currentTimeMillis()
            )
        )
        outFile
    }

    suspend fun copyExportToUri(sourceExportFile: File, destUri: Uri) = withContext(Dispatchers.IO) {
        context.contentResolver.openOutputStream(destUri)?.use { out ->
            sourceExportFile.inputStream().use { input ->
                input.copyTo(out)
            }
        } ?: error("Cannot write to destination file.")
    }

    fun getCacheSizeBytes(): Long {
        return calculateDirSize(context.cacheDir)
    }

    suspend fun clearCache(): Long = withContext(Dispatchers.IO) {
        context.cacheDir.listFiles()?.forEach { it.deleteRecursively() }
        calculateDirSize(context.cacheDir)
    }

    private fun calculateDirSize(dir: File?): Long {
        if (dir == null || !dir.exists()) return 0L
        var total = 0L
        dir.listFiles()?.forEach { f ->
            total += if (f.isDirectory) calculateDirSize(f) else f.length()
        }
        return total
    }

    private fun resolveDisplayName(uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else null
            }
        }.getOrNull()
    }
}
