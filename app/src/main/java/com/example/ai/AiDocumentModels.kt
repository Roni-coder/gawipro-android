package com.example.ai

import android.net.Uri
import java.io.File
import kotlinx.serialization.Serializable

@Serializable
data class AiHeaderBanner(
    val enabled: Boolean = false,
    val heightNorm: Float = 0.12f,
    val fillHex: String = "#0B1325",
    val titleText: String = "",
    val subtitleText: String = "",
    val titleColorHex: String = "#FFFFFF"
)

@Serializable
data class AiTextBlock(
    val text: String = "",
    val xNorm: Float = 0.07f,
    val yNorm: Float = 0.1f,
    val widthNorm: Float = 0.45f,
    val fontStyle: String = "SANS",
    val fontSizePt: Float = 10f,
    val isBold: Boolean = false,
    val align: String = "LEFT",
    val colorHex: String = "#0F172A",
    val backgroundHex: String? = null
)

@Serializable
data class AiDividerLine(
    val x1Norm: Float = 0.06f,
    val y1Norm: Float = 0.15f,
    val x2Norm: Float = 0.94f,
    val y2Norm: Float = 0.15f,
    val thicknessPt: Float = 1f,
    val colorHex: String = "#CBD5E1"
)

@Serializable
data class AiTableSpec(
    val xNorm: Float = 0.07f,
    val yNorm: Float = 0.38f,
    val widthNorm: Float = 0.86f,
    val headerBgHex: String = "#0F172A",
    val headerTextHex: String = "#FFFFFF",
    val borderHex: String = "#CBD5E1",
    val columnWidthsNorm: List<Float> = emptyList(),
    val headers: List<String> = emptyList(),
    val rows: List<List<String>> = emptyList()
)

@Serializable
data class AiVisualAssetSpec(
    val assetType: String = "LOGO", // "LOGO", "STAMP", "SIGNATURE"
    val label: String = "Aset Dokumen",
    val centerX: Float = 0.5f,
    val centerY: Float = 0.5f,
    val widthNorm: Float = 0.18f,
    val heightNorm: Float = 0.10f,
    val rotationDeg: Float = 0f,
    val signerOrEntityName: String = "",
    val useUserReferencePhotoIndex: Int = -1,
    val generationPrompt: String = ""
)

@Serializable
data class AiDocumentPlan(
    val shouldBuildPdf: Boolean = true,
    val projectTitle: String = "Dokumen GawiPro AI",
    val designAnalysis: String = "",
    val assistantReply: String = "",
    val pageWidthPt: Float = 595.28f,
    val pageHeightPt: Float = 841.89f,
    val primaryColorHex: String = "#0B1325",
    val accentColorHex: String = "#2563EB",
    val headerBanner: AiHeaderBanner? = null,
    val textBlocks: List<AiTextBlock> = emptyList(),
    val dividerLines: List<AiDividerLine> = emptyList(),
    val table: AiTableSpec? = null,
    val visualAssets: List<AiVisualAssetSpec> = emptyList()
)

@Serializable
data class AiVectorShape(
    val kind: String = "CIRCLE", // CIRCLE, RING, RECT, ROUNDED_RECT, LINE, STAR, SHIELD, DIAMOND, HEXAGON
    val cx: Float = 0.5f,
    val cy: Float = 0.5f,
    val rx: Float = 0.35f,
    val ry: Float = 0.35f,
    val x2: Float = 0.8f,
    val y2: Float = 0.5f,
    val strokeWidthNorm: Float = 0.02f,
    val filled: Boolean = false,
    val colorHex: String = "#0B1325",
    val cornerRadiusNorm: Float = 0.06f,
    val starPoints: Int = 5,
    val rotationDeg: Float = 0f
)

@Serializable
data class AiCurvedTextSpec(
    val text: String = "",
    val cx: Float = 0.5f,
    val cy: Float = 0.5f,
    val radiusNorm: Float = 0.34f,
    val isTopArc: Boolean = true,
    val fontSizeNorm: Float = 0.068f,
    val colorHex: String = "#1E3A8A",
    val isBold: Boolean = true,
    val letterSpacing: Float = 0.12f
)

@Serializable
data class AiVectorTextLabel(
    val text: String = "",
    val xNorm: Float = 0.5f,
    val yNorm: Float = 0.5f,
    val fontSizeNorm: Float = 0.14f,
    val colorHex: String = "#0B1325",
    val fontStyle: String = "SANS", // SANS, SERIF, MONO
    val isBold: Boolean = true,
    val rotationDeg: Float = 0f,
    val letterSpacing: Float = 0.04f
)

@Serializable
data class AiPathSegment(
    val cmd: String = "L", // M (moveTo), L (lineTo), Q (quadTo), C (cubicTo)
    val x: Float = 0.5f,
    val y: Float = 0.5f,
    val cx1: Float = 0.5f,
    val cy1: Float = 0.5f,
    val cx2: Float = 0.5f,
    val cy2: Float = 0.5f
)

@Serializable
data class AiVectorStroke(
    val colorHex: String = "#0F172A",
    val strokeWidthNorm: Float = 0.018f,
    val closed: Boolean = false,
    val filled: Boolean = false,
    val taperEnds: Boolean = false,
    val segments: List<AiPathSegment> = emptyList()
)

@Serializable
data class AiVectorAssetDesign(
    val aspectRatio: Float = 1.0f,
    val primaryHex: String = "#0B1325",
    val accentHex: String = "#2563EB",
    val inkDistress: Float = 0.0f,
    val shapes: List<AiVectorShape> = emptyList(),
    val curvedTexts: List<AiCurvedTextSpec> = emptyList(),
    val labels: List<AiVectorTextLabel> = emptyList(),
    val strokes: List<AiVectorStroke> = emptyList()
)

enum class AiPipelineStage(val title: String, val defaultDetail: String) {
    ANALYZING_PDF(
        "Mempelajari Desain & Tata Letak",
        "Menganalisis font, ukuran, tata letak, teks, logo, stempel & tanda tangan..."
    ),
    BUILDING_CLEAN_TEXT_PDF(
        "Menyusun PDF Teks Bersih",
        "Mengerjakan ulang seluruh teks, tabel & garis vektor tanpa bagian buram..."
    ),
    GENERATING_ASSETS(
        "Merancang & Memasang Aset Vektor AI",
        "Menggambar Logo, Stempel tinta & Tanda Tangan presisi satu per satu..."
    ),
    FINALIZING_PDF(
        "Finalisasi Dokumen PDF",
        "Menggabungkan teks bersih dengan seluruh aset visual ke posisi presisi..."
    ),
    COMPLETED(
        "Dokumen Selesai",
        "PDF baru siap ditinjau, diedit, atau diunduh."
    )
}

data class GeneratedVisualAssetPreview(
    val assetType: String,
    val label: String,
    val imagePath: String
)

data class ChatAttachmentPdf(
    val uri: Uri,
    val fileName: String,
    val localFile: File,
    val pageCount: Int,
    val dimensionsLabel: String,
    val previewThumbPath: String? = null
)

data class ChatAttachmentPhoto(
    val id: String,
    val uri: Uri,
    val fileName: String,
    val localFile: File
)

data class AiChatMessage(
    val id: String,
    val isUser: Boolean,
    val text: String,
    val pdfName: String? = null,
    val pdfMeta: String? = null,
    val photoPaths: List<String> = emptyList(),
    val designAnalysis: String? = null,
    val resultProjectId: Long? = null,
    val resultPreviewPath: String? = null,
    val resultPdfFilePath: String? = null,
    val generatedAssets: List<GeneratedVisualAssetPreview> = emptyList(),
    val assetErrors: List<String> = emptyList(),
    val isError: Boolean = false
)

data class AiProcessingStatus(
    val isProcessing: Boolean = false,
    val currentStage: AiPipelineStage = AiPipelineStage.ANALYZING_PDF,
    val stageDetail: String = "",
    val completedAssetPreviews: List<GeneratedVisualAssetPreview> = emptyList()
)
