package com.example.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class TextFontStyle {
    SANS,
    SERIF,
    MONO
}

@Serializable
sealed interface PageElement {
    val id: String
    val pageIndex: Int
    val centerX: Float
    val centerY: Float
    val widthNorm: Float
    val heightNorm: Float
    val rotationDeg: Float
    val opacity: Float
    val zIndex: Int

    fun withTransform(
        centerX: Float = this.centerX,
        centerY: Float = this.centerY,
        widthNorm: Float = this.widthNorm,
        heightNorm: Float = this.heightNorm,
        rotationDeg: Float = this.rotationDeg,
        opacity: Float = this.opacity,
        zIndex: Int = this.zIndex
    ): PageElement

    fun withIdAndPage(id: String, pageIndex: Int = this.pageIndex): PageElement
}

@Serializable
@SerialName("image")
data class ImageElement(
    override val id: String,
    override val pageIndex: Int,
    val assetPath: String,
    val label: String,
    val aspectRatio: Float,
    override val centerX: Float = 0.5f,
    override val centerY: Float = 0.5f,
    override val widthNorm: Float = 0.28f,
    override val heightNorm: Float = 0.16f,
    override val rotationDeg: Float = 0f,
    override val opacity: Float = 1f,
    override val zIndex: Int = 0
) : PageElement {
    override fun withTransform(
        centerX: Float,
        centerY: Float,
        widthNorm: Float,
        heightNorm: Float,
        rotationDeg: Float,
        opacity: Float,
        zIndex: Int
    ): PageElement = copy(
        centerX = centerX,
        centerY = centerY,
        widthNorm = widthNorm,
        heightNorm = heightNorm,
        rotationDeg = rotationDeg,
        opacity = opacity,
        zIndex = zIndex
    )

    override fun withIdAndPage(id: String, pageIndex: Int): PageElement =
        copy(id = id, pageIndex = pageIndex)
}

@Serializable
@SerialName("text")
data class TextElement(
    override val id: String,
    override val pageIndex: Int,
    val text: String,
    val fontStyle: TextFontStyle = TextFontStyle.SANS,
    val fontSizePt: Float = 18f,
    val colorArgb: Long = 0xFF0F172A,
    val isBold: Boolean = false,
    val backgroundArgb: Long? = null,
    override val centerX: Float = 0.5f,
    override val centerY: Float = 0.45f,
    override val widthNorm: Float = 0.42f,
    override val heightNorm: Float = 0.08f,
    override val rotationDeg: Float = 0f,
    override val opacity: Float = 1f,
    override val zIndex: Int = 0
) : PageElement {
    override fun withTransform(
        centerX: Float,
        centerY: Float,
        widthNorm: Float,
        heightNorm: Float,
        rotationDeg: Float,
        opacity: Float,
        zIndex: Int
    ): PageElement = copy(
        centerX = centerX,
        centerY = centerY,
        widthNorm = widthNorm,
        heightNorm = heightNorm,
        rotationDeg = rotationDeg,
        opacity = opacity,
        zIndex = zIndex
    )

    override fun withIdAndPage(id: String, pageIndex: Int): PageElement =
        copy(id = id, pageIndex = pageIndex)
}

enum class AssetCategory(val displayName: String) {
    SIGNATURE("Tanda Tangan"),
    STAMP("Stempel"),
    LOGO("Logo"),
    IMAGE("Gambar")
}

enum class PdfPageSizeOption(
    val label: String,
    val widthPt: Float,
    val heightPt: Float,
    val dimensionsLabel: String
) {
    A4_PORTRAIT("A4 Potret", 595.28f, 841.89f, "210 × 297 mm"),
    A4_LANDSCAPE("A4 Lanskap", 841.89f, 595.28f, "297 × 210 mm"),
    LETTER_PORTRAIT("Letter Potret", 612f, 792f, "8.5 × 11 in"),
    LETTER_LANDSCAPE("Letter Lanskap", 792f, 612f, "11 × 8.5 in")
}

enum class StarterTemplate(val title: String, val subtitle: String) {
    SERVICE_CONTRACT("Surat Perjanjian Kerja", "Kontrak bisnis 2 halaman siap tanda tangan & stempel"),
    OFFICIAL_INVOICE("Faktur Komersial", "Template invoice rapi lengkap dengan kotak stempel lunas"),
    CERTIFICATE("Sertifikat Penghargaan", "Desain sertifikat lanskap untuk segel & tanda tangan")
}

enum class ExportQuality(val label: String, val description: String, val maxImageDimPx: Int) {
    HIGH("Presisi Tinggi", "PNG lossless & resolusi penuh untuk aset tempelan", 2400),
    BALANCED("Ukuran Seimbang", "Resolusi gambar dioptimalkan agar lebih cepat dibagikan", 1400)
}

data class DocumentMetadata(
    val pageCount: Int,
    val firstPageWidthPt: Float,
    val firstPageHeightPt: Float,
    val fileSizeBytes: Long
)

data class PageRenderMetrics(
    val pageIndex: Int,
    val displayWidthPt: Float,
    val displayHeightPt: Float
)

data class StudioSettings(
    val showGridGuides: Boolean = true,
    val showCoordinateHud: Boolean = true,
    val defaultPageSize: PdfPageSizeOption = PdfPageSizeOption.A4_PORTRAIT,
    val exportQuality: ExportQuality = ExportQuality.HIGH,
    val autoSaveEdits: Boolean = true
)
