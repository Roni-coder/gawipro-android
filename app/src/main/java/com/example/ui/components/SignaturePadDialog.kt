package com.example.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.Path as AndroidPath
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.NavyElevated
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

private data class StrokeSegment(
    val points: List<Offset>,
    val color: Color,
    val strokeWidthPx: Float
)

@Composable
fun SignaturePadDialog(
    showAddToPageOption: Boolean,
    onDismiss: () -> Unit,
    onSaveSignature: (bitmap: Bitmap, name: String, addToPage: Boolean) -> Unit
) {
    var sigName by remember { mutableStateOf("Tanda Tangan Saya") }
    var inkColor by remember { mutableStateOf(Color(0xFF0F172A)) }
    var addToPage by remember { mutableStateOf(showAddToPageOption) }
    val strokes = remember { mutableStateListOf<StrokeSegment>() }
    val currentPoints = remember { mutableStateListOf<Offset>() }
    var padSize by remember { mutableStateOf(IntSize(800, 360)) }
    val strokeThickness by remember { mutableFloatStateOf(7f) }

    val inkColors = listOf(
        Color(0xFF0F172A),
        Color(0xFF1E3A8A),
        Color(0xFF2563EB),
        Color(0xFFB91C1C)
    )

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = NavyElevated,
            shape = RoundedCornerShape(20.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
                .border(1.dp, BorderSubtle, RoundedCornerShape(20.dp))
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text(
                    text = "Studio Tanda Tangan",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary
                )
                Text(
                    text = "Gambar tanda tangan dengan jari atau stylus. Disimpan sebagai PNG transparan.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )

                Spacer(modifier = Modifier.height(14.dp))

                OutlinedTextField(
                    value = sigName,
                    onValueChange = { sigName = it },
                    label = { Text("Nama Tanda Tangan") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("signature_name_input")
                )

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Tinta:",
                        style = MaterialTheme.typography.labelLarge,
                        color = TextSecondary
                    )
                    inkColors.forEach { color ->
                        val selected = inkColor == color
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(color)
                                .border(
                                    width = if (selected) 2.5.dp else 1.dp,
                                    color = if (selected) ElectricCyan else Color.White.copy(alpha = 0.4f),
                                    shape = CircleShape
                                )
                                .clickable { inkColor = color }
                        )
                    }
                    Spacer(modifier = Modifier.weight(1f))
                    TextButton(
                        onClick = {
                            strokes.clear()
                            currentPoints.clear()
                        },
                        modifier = Modifier.testTag("signature_clear_button")
                    ) {
                        Text("Hapus", color = ElectricCyan)
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(210.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFFF8FAFC))
                        .border(1.5.dp, ElectricBlue.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                        .onSizeChanged { padSize = it }
                        .pointerInput(inkColor, strokeThickness) {
                            detectDragGestures(
                                onDragStart = { offset ->
                                    currentPoints.clear()
                                    currentPoints.add(offset)
                                },
                                onDrag = { change, _ ->
                                    change.consume()
                                    currentPoints.add(change.position)
                                },
                                onDragEnd = {
                                    if (currentPoints.isNotEmpty()) {
                                        strokes.add(
                                            StrokeSegment(
                                                points = currentPoints.toList(),
                                                color = inkColor,
                                                strokeWidthPx = strokeThickness
                                            )
                                        )
                                        currentPoints.clear()
                                    }
                                },
                                onDragCancel = {
                                    currentPoints.clear()
                                }
                            )
                        }
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val baseY = size.height * 0.74f
                        drawLine(
                            color = Color(0xFFCBD5E1),
                            start = Offset(24f, baseY),
                            end = Offset(size.width - 24f, baseY),
                            strokeWidth = 2f
                        )

                        val allSegments = if (currentPoints.isNotEmpty()) {
                            strokes + StrokeSegment(currentPoints.toList(), inkColor, strokeThickness)
                        } else {
                            strokes
                        }

                        allSegments.forEach { seg ->
                            if (seg.points.size == 1) {
                                drawCircle(
                                    color = seg.color,
                                    radius = seg.strokeWidthPx / 2f,
                                    center = seg.points.first()
                                )
                            } else if (seg.points.size > 1) {
                                val path = Path().apply {
                                    moveTo(seg.points.first().x, seg.points.first().y)
                                    for (i in 1 until seg.points.size) {
                                        lineTo(seg.points[i].x, seg.points[i].y)
                                    }
                                }
                                drawPath(
                                    path = path,
                                    color = seg.color,
                                    style = Stroke(
                                        width = seg.strokeWidthPx,
                                        cap = StrokeCap.Round,
                                        join = StrokeJoin.Round
                                    )
                                )
                            }
                        }
                    }

                    if (strokes.isEmpty() && currentPoints.isEmpty()) {
                        Text(
                            text = "Tanda tangan di atas garis ini",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFF94A3B8),
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 16.dp)
                        )
                    }
                }

                if (showAddToPageOption) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { addToPage = !addToPage }
                    ) {
                        Checkbox(
                            checked = addToPage,
                            onCheckedChange = { addToPage = it }
                        )
                        Text(
                            text = "Langsung tempel ke halaman PDF aktif",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextPrimary
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                Row(
                    horizontalArrangement = Arrangement.End,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedButton(onClick = onDismiss) {
                        Text("Batal", color = TextSecondary)
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Button(
                        enabled = strokes.isNotEmpty(),
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                        onClick = {
                            val bmp = renderTrimmedSignatureBitmap(
                                width = padSize.width.coerceAtLeast(400),
                                height = padSize.height.coerceAtLeast(200),
                                strokes = strokes.toList()
                            )
                            onSaveSignature(bmp, sigName.trim(), addToPage)
                        },
                        modifier = Modifier.testTag("signature_save_button")
                    ) {
                        Text("Simpan Tanda Tangan", color = Color.White)
                    }
                }
            }
        }
    }
}

private fun renderTrimmedSignatureBitmap(
    width: Int,
    height: Int,
    strokes: List<StrokeSegment>
): Bitmap {
    val raw = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = AndroidCanvas(raw)
    canvas.drawColor(AndroidColor.TRANSPARENT)

    var minX = width.toFloat()
    var minY = height.toFloat()
    var maxX = 0f
    var maxY = 0f

    strokes.forEach { seg ->
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = seg.color.toArgb()
            style = Paint.Style.STROKE
            strokeWidth = seg.strokeWidthPx * 1.4f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        val path = AndroidPath()
        seg.points.forEachIndexed { idx, pt ->
            minX = minOf(minX, pt.x)
            minY = minOf(minY, pt.y)
            maxX = maxOf(maxX, pt.x)
            maxY = maxOf(maxY, pt.y)
            if (idx == 0) path.moveTo(pt.x, pt.y) else path.lineTo(pt.x, pt.y)
        }
        if (seg.points.size == 1) {
            paint.style = Paint.Style.FILL
            canvas.drawCircle(seg.points.first().x, seg.points.first().y, seg.strokeWidthPx * 0.7f, paint)
        } else {
            canvas.drawPath(path, paint)
        }
    }

    val pad = 20
    val left = (minX.toInt() - pad).coerceIn(0, width - 1)
    val top = (minY.toInt() - pad).coerceIn(0, height - 1)
    val right = (maxX.toInt() + pad).coerceIn(left + 1, width)
    val bottom = (maxY.toInt() + pad).coerceIn(top + 1, height)

    val cropped = Bitmap.createBitmap(raw, left, top, (right - left).coerceAtLeast(1), (bottom - top).coerceAtLeast(1))
    if (cropped != raw) raw.recycle()
    return cropped
}
