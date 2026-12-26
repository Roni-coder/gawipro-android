package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.ai.AiCurvedTextSpec
import com.example.ai.AiDocumentPlan
import com.example.ai.AiHeaderBanner
import com.example.ai.AiPathSegment
import com.example.ai.AiTableSpec
import com.example.ai.AiTextBlock
import com.example.ai.AiVectorAssetDesign
import com.example.ai.AiVectorShape
import com.example.ai.AiVectorStroke
import com.example.ai.AiVectorTextLabel
import com.example.ai.VectorAssetRenderer
import com.example.pdf.PdfEngine
import java.io.File
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertTrue("Expected non-blank app_name", appName.isNotBlank())
  }

  @OptIn(ExperimentalSerializationApi::class)
  @Test
  fun `decode lenient AiDocumentPlan with null headerBanner`() {
    val json = Json {
      ignoreUnknownKeys = true
      coerceInputValues = true
      explicitNulls = false
    }
    val raw = """
      {
        "shouldBuildPdf": true,
        "projectTitle": "PO Test",
        "headerBanner": null,
        "textBlocks": [
          {"text": "PT PELAYARAN NUSANTARA", "xNorm": 0.08, "yNorm": 0.08}
        ],
        "table": null,
        "visualAssets": []
      }
    """.trimIndent()
    val decoded = json.decodeFromString<AiDocumentPlan>(raw)
    assertEquals("PO Test", decoded.projectTitle)
    assertEquals(1, decoded.textBlocks.size)
  }

  @Test
  fun `createReconstructedTextPdf handles unicode punctuation without crashing`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val outFile = File(context.cacheDir, "test_reconstructed_unicode.pdf")
    if (outFile.exists()) outFile.delete()

    val plan = AiDocumentPlan(
      projectTitle = "PO Uji Unicode",
      headerBanner = AiHeaderBanner(
        enabled = true,
        titleText = "PT PELAYARAN — PURCHASE ORDER\t#001",
        subtitleText = "Kepada:\r\nPT Maju • Tbk…"
      ),
      textBlocks = listOf(
        AiTextBlock(
          text = "Catatan:\n• Harga sudah “termasuk” PPN — Rp 180.000.000,- 📄",
          xNorm = 0.07f,
          yNorm = 0.22f
        )
      ),
      table = AiTableSpec(
        headers = listOf("No", "Keterangan • Panjang Sekali Untuk Tes", "Total"),
        rows = listOf(listOf("1", "BBM HSD Solar Industri – 8.000 L", "Rp 180.000.000,-"))
      )
    )

    PdfEngine.createReconstructedTextPdf(context, outFile, plan)
    assertTrue("Expected output PDF to exist and be non-empty", outFile.exists() && outFile.length() > 0L)
  }

  @OptIn(ExperimentalSerializationApi::class)
  @Test
  fun `decode and render AI vector LOGO STAMP and SIGNATURE onto transparent bitmaps`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val json = Json {
      ignoreUnknownKeys = true
      coerceInputValues = true
      explicitNulls = false
    }

    val stampJson = """
      {
        "aspectRatio": 1.0,
        "primaryHex": "#1E3A8A",
        "accentHex": "#1E3A8A",
        "inkDistress": 0.12,
        "shapes": [
          {"kind": "RING", "cx": 0.5, "cy": 0.5, "rx": 0.44, "ry": 0.44, "strokeWidthNorm": 0.024, "filled": false, "colorHex": "#1E3A8A"},
          {"kind": "RING", "cx": 0.5, "cy": 0.5, "rx": 0.26, "ry": 0.26, "strokeWidthNorm": 0.012, "filled": false, "colorHex": "#1E3A8A"}
        ],
        "curvedTexts": [
          {"text": "PT. PELAYARAN NUSANTARA", "cx": 0.5, "cy": 0.5, "radiusNorm": 0.34, "isTopArc": true, "fontSizeNorm": 0.068, "colorHex": "#1E3A8A", "isBold": true},
          {"text": "★ INDONESIA ★", "cx": 0.5, "cy": 0.5, "radiusNorm": 0.34, "isTopArc": false, "fontSizeNorm": 0.058, "colorHex": "#1E3A8A", "isBold": true}
        ],
        "labels": [
          {"text": "PN", "xNorm": 0.5, "yNorm": 0.5, "fontSizeNorm": 0.14, "colorHex": "#1E3A8A", "fontStyle": "SANS", "isBold": true}
        ],
        "strokes": []
      }
    """.trimIndent()

    val stampDesign = json.decodeFromString<AiVectorAssetDesign>(stampJson)
    val stampBmp = VectorAssetRenderer.renderToBitmap(context, stampDesign, "STAMP")
    assertTrue("Stamp bitmap should have valid dimensions", stampBmp.width > 40 && stampBmp.height > 40)
    stampBmp.recycle()

    val signatureDesign = AiVectorAssetDesign(
      aspectRatio = 2.2f,
      primaryHex = "#0F172A",
      inkDistress = 0f,
      strokes = listOf(
        AiVectorStroke(
          colorHex = "#0F172A",
          strokeWidthNorm = 0.022f,
          taperEnds = true,
          segments = listOf(
            AiPathSegment("M", 0.12f, 0.72f),
            AiPathSegment("C", 0.28f, 0.36f, 0.15f, 0.14f, 0.34f, 0.18f),
            AiPathSegment("C", 0.62f, 0.52f, 0.38f, 0.68f, 0.52f, 0.34f),
            AiPathSegment("C", 0.88f, 0.68f, 0.70f, 0.72f, 0.82f, 0.56f)
          )
        )
      )
    )
    val sigBmp = VectorAssetRenderer.renderToBitmap(context, signatureDesign, "SIGNATURE")
    assertTrue("Signature bitmap should have valid wide proportions", sigBmp.width > sigBmp.height)
    sigBmp.recycle()

    val logoDesign = AiVectorAssetDesign(
      aspectRatio = 1.0f,
      primaryHex = "#0B1325",
      accentHex = "#2563EB",
      shapes = listOf(
        AiVectorShape(kind = "SHIELD", cx = 0.5f, cy = 0.5f, rx = 0.40f, ry = 0.42f, filled = true, colorHex = "#0B1325"),
        AiVectorShape(kind = "STAR", cx = 0.5f, cy = 0.28f, rx = 0.09f, ry = 0.09f, filled = true, colorHex = "#38BDF8")
      ),
      labels = listOf(
        AiVectorTextLabel(text = "PN", xNorm = 0.5f, yNorm = 0.58f, fontSizeNorm = 0.22f, colorHex = "#FFFFFF")
      ),
      curvedTexts = listOf(
        AiCurvedTextSpec(text = "MARITIM", cx = 0.5f, cy = 0.5f, radiusNorm = 0.44f, isTopArc = true, fontSizeNorm = 0.06f, colorHex = "#2563EB")
      )
    )
    val logoBmp = VectorAssetRenderer.renderToBitmap(context, logoDesign, "LOGO")
    assertTrue("Logo bitmap should have valid dimensions", logoBmp.width > 40 && logoBmp.height > 40)
    logoBmp.recycle()
  }
}
