package com.example.ui.screens.editor

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.model.ImageElement
import com.example.model.PageElement
import com.example.model.TextElement
import com.example.model.TextFontStyle
import com.example.pdf.RenderedPage
import com.example.ui.components.GawiProBanjarLoadingContent
import com.example.ui.theme.BodyFontFamily
import com.example.ui.theme.DisplayFontFamily
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.MonoFontFamily
import com.example.ui.theme.NavyAbyss
import com.example.ui.theme.NavyElevated
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

private enum class CornerHandle {
    TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT
}

@Composable
fun InteractivePdfCanvas(
    renderedPage: RenderedPage?,
    isRenderingPage: Boolean,
    zoomScale: Float,
    elementsOnPage: List<PageElement>,
    selectedElementId: String?,
    showGridGuides: Boolean,
    onZoomChange: (Float) -> Unit,
    onSelectElement: (String?) -> Unit,
    onBeginTransformGesture: () -> Unit,
    onUpdateTransformLive: (
        id: String,
        centerX: Float?,
        centerY: Float?,
        widthNorm: Float?,
        heightNorm: Float?,
        rotationDeg: Float?
    ) -> Unit,
    onCommitTransformGesture: () -> Unit,
    onEditTextElement: (TextElement) -> Unit,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    var panOffset by remember(renderedPage?.metrics?.pageIndex) { mutableStateOf(Offset.Zero) }
    val latestZoom by rememberUpdatedState(zoomScale)

    // Reset pan smoothly when zoomed back to fit
    LaunchedEffect(zoomScale) {
        if (zoomScale <= 1.01f) {
            panOffset = Offset.Zero
        }
    }

    BoxWithConstraints(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()
            .background(NavyAbyss)
    ) {
        val vpWidthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val vpHeightPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)
        val marginPx = with(density) { 24.dp.toPx() }

        if (renderedPage == null || isRenderingPage) {
            ColumnLoader()
        } else {
            val ptW = renderedPage.metrics.displayWidthPt.coerceAtLeast(1f)
            val ptH = renderedPage.metrics.displayHeightPt.coerceAtLeast(1f)
            val pageAspect = ptW / ptH

            val availW = (vpWidthPx - marginPx).coerceAtLeast(100f)
            val availH = (vpHeightPx - marginPx).coerceAtLeast(100f)

            val basePageW: Float
            val basePageH: Float
            if (availW / availH > pageAspect) {
                basePageH = availH
                basePageW = basePageH * pageAspect
            } else {
                basePageW = availW
                basePageH = basePageW / pageAspect
            }

            val basePageWDp = with(density) { basePageW.toDp() }
            val basePageHDp = with(density) { basePageH.toDp() }
            val invZoom = (1f / zoomScale.coerceAtLeast(1f)).coerceIn(0.32f, 1f)

            // Gesture surface sits at full viewport so user can pinch/pan/tap anywhere cleanly
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(renderedPage.metrics.pageIndex) {
                        detectTapGestures(
                            onTap = { onSelectElement(null) },
                            onDoubleTap = { tapOffset ->
                                if (latestZoom > 1.25f) {
                                    panOffset = Offset.Zero
                                    onZoomChange(1f)
                                } else {
                                    val targetZoom = 2.0f
                                    val dx = (vpWidthPx / 2f - tapOffset.x) * 0.65f
                                    val dy = (vpHeightPx / 2f - tapOffset.y) * 0.65f
                                    panOffset = clampPan(
                                        Offset(dx, dy),
                                        targetZoom,
                                        basePageW,
                                        basePageH,
                                        vpWidthPx,
                                        vpHeightPx
                                    )
                                    onZoomChange(targetZoom)
                                }
                            }
                        )
                    }
                    .pointerInput(renderedPage.metrics.pageIndex, basePageW, basePageH) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            if (abs(zoom - 1f) > 0.004f || latestZoom > 1.02f) {
                                val nextZoom = (latestZoom * zoom).coerceIn(0.5f, 4.0f)
                                onZoomChange(nextZoom)
                                panOffset = if (nextZoom > 1.02f) {
                                    clampPan(
                                        panOffset + pan,
                                        nextZoom,
                                        basePageW,
                                        basePageH,
                                        vpWidthPx,
                                        vpHeightPx
                                    )
                                } else {
                                    Offset.Zero
                                }
                            }
                        }
                    }
            ) {
                // Keep page box strictly at unscaled basePageW x basePageH so viewport constraints
                // never clamp/stretch X & Y differently during zoom; scale via GPU graphicsLayer!
                Box(
                    modifier = Modifier
                        .size(width = basePageWDp, height = basePageHDp)
                        .graphicsLayer {
                            translationX = panOffset.x
                            translationY = panOffset.y
                            scaleX = zoomScale
                            scaleY = zoomScale
                            transformOrigin = TransformOrigin.Center
                        }
                        .background(Color.White)
                        .border(1.dp * invZoom, ElectricBlue.copy(alpha = 0.42f))
                        .testTag("pdf_page_canvas")
                ) {
                    // Rendered Original PDF Page
                    Image(
                        bitmap = renderedPage.bitmap.asImageBitmap(),
                        contentDescription = "PDF Page ${renderedPage.metrics.pageIndex + 1}",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize()
                    )

                    // Subtle Canva-style alignment crosshairs & margin guide when an element is selected
                    if (showGridGuides && selectedElementId != null) {
                        val guideStroke = 1.4f * invZoom
                        val dash = remember(invZoom) {
                            PathEffect.dashPathEffect(floatArrayOf(8f * invZoom, 8f * invZoom))
                        }
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            drawLine(
                                color = ElectricCyan.copy(alpha = 0.42f),
                                start = Offset(size.width / 2f, 0f),
                                end = Offset(size.width / 2f, size.height),
                                strokeWidth = guideStroke,
                                pathEffect = dash
                            )
                            drawLine(
                                color = ElectricCyan.copy(alpha = 0.42f),
                                start = Offset(0f, size.height / 2f),
                                end = Offset(size.width, size.height / 2f),
                                strokeWidth = guideStroke,
                                pathEffect = dash
                            )
                            val marginX = size.width * 0.06f
                            val marginY = size.height * 0.05f
                            drawRect(
                                color = ElectricBlue.copy(alpha = 0.22f),
                                topLeft = Offset(marginX, marginY),
                                size = Size(size.width - marginX * 2f, size.height - marginY * 2f),
                                style = Stroke(width = guideStroke, pathEffect = dash)
                            )
                        }
                    }

                    // Render Overlay Layers sorted by zIndex in unscaled PDF page coordinates
                    val sortedElements = remember(elementsOnPage) { elementsOnPage.sortedBy { it.zIndex } }
                    sortedElements.forEach { element ->
                        CanvasElementLayer(
                            element = element,
                            isSelected = element.id == selectedElementId,
                            pageWidthPx = basePageW,
                            pageHeightPx = basePageH,
                            pageWidthPt = ptW,
                            invZoom = invZoom,
                            snapToCenter = showGridGuides,
                            onSelect = { onSelectElement(element.id) },
                            onDoubleTapText = {
                                if (element is TextElement) onEditTextElement(element)
                            },
                            onBeginGesture = onBeginTransformGesture,
                            onUpdateTransform = onUpdateTransformLive,
                            onCommitGesture = onCommitTransformGesture
                        )
                    }
                }
            }
        }
    }
}

private fun clampPan(
    raw: Offset,
    zoom: Float,
    baseW: Float,
    baseH: Float,
    vpW: Float,
    vpH: Float
): Offset {
    if (zoom <= 1.01f) return Offset.Zero
    val maxX = ((baseW * zoom - vpW * 0.30f) / 2f).coerceAtLeast(0f)
    val maxY = ((baseH * zoom - vpH * 0.30f) / 2f).coerceAtLeast(0f)
    return Offset(
        x = raw.x.coerceIn(-maxX, maxX),
        y = raw.y.coerceIn(-maxY, maxY)
    )
}

@Composable
private fun ColumnLoader() {
    Surface(
        color = NavyElevated,
        shape = RoundedCornerShape(22.dp),
        modifier = Modifier
            .padding(24.dp)
            .border(1.dp, ElectricBlue.copy(alpha = 0.45f), RoundedCornerShape(22.dp))
    ) {
        GawiProBanjarLoadingContent(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
        )
    }
}

@Composable
private fun CanvasElementLayer(
    element: PageElement,
    isSelected: Boolean,
    pageWidthPx: Float,
    pageHeightPx: Float,
    pageWidthPt: Float,
    invZoom: Float,
    snapToCenter: Boolean,
    onSelect: () -> Unit,
    onDoubleTapText: () -> Unit,
    onBeginGesture: () -> Unit,
    onUpdateTransform: (
        id: String,
        centerX: Float?,
        centerY: Float?,
        widthNorm: Float?,
        heightNorm: Float?,
        rotationDeg: Float?
    ) -> Unit,
    onCommitGesture: () -> Unit
) {
    val density = LocalDensity.current
    val elW = (element.widthNorm * pageWidthPx).coerceAtLeast(18f)
    // Strictly lock ImageElement height to its true aspect ratio so stamps, logos & signatures never stretch!
    val elH = if (element is ImageElement && element.aspectRatio > 0f) {
        (elW / element.aspectRatio).coerceAtLeast(10f)
    } else {
        (element.heightNorm * pageHeightPx).coerceAtLeast(18f)
    }
    val cx = element.centerX * pageWidthPx
    val cy = element.centerY * pageHeightPx

    val latestElement by rememberUpdatedState(element)
    val latestPageW by rememberUpdatedState(pageWidthPx)
    val latestPageH by rememberUpdatedState(pageHeightPx)

    val boxWDp = with(density) { elW.toDp() }
    val boxHDp = with(density) { elH.toDp() }

    // Extra padding for corner handles & top rotation knob (inversely scaled with zoom for Canva crispness)
    val handlePadPx = with(density) { (30.dp * invZoom).toPx() }
    val rotStemPx = with(density) { (32.dp * invZoom).toPx() }
    val wrapperW = elW + handlePadPx * 2f
    val wrapperH = elH + handlePadPx * 2f + rotStemPx

    val wrapperWDp = with(density) { wrapperW.toDp() }
    val wrapperHDp = with(density) { wrapperH.toDp() }

    val wrapperTopLeftX = cx - elW / 2f - handlePadPx
    val wrapperTopLeftY = cy - elH / 2f - handlePadPx - rotStemPx
    val pivotFracY = (handlePadPx + rotStemPx + elH / 2f) / wrapperH

    Box(
        modifier = Modifier
            .offset { IntOffset(wrapperTopLeftX.roundToInt(), wrapperTopLeftY.roundToInt()) }
            .size(width = wrapperWDp, height = wrapperHDp)
            .graphicsLayer {
                rotationZ = element.rotationDeg
                transformOrigin = TransformOrigin(0.5f, pivotFracY)
            }
    ) {
        // Element Content + Drag Body
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .offset { IntOffset(handlePadPx.roundToInt(), (handlePadPx + rotStemPx).roundToInt()) }
                .size(width = boxWDp, height = boxHDp)
                .alpha(element.opacity)
                .then(
                    if (isSelected) {
                        Modifier.border((1.6.dp * invZoom), ElectricCyan, RoundedCornerShape(3.dp * invZoom))
                    } else {
                        Modifier
                    }
                )
                .pointerInput(element.id) {
                    detectTapGestures(
                        onTap = { onSelect() },
                        onDoubleTap = {
                            onSelect()
                            onDoubleTapText()
                        }
                    )
                }
                .pointerInput(element.id) {
                    detectDragGestures(
                        onDragStart = {
                            onSelect()
                            onBeginGesture()
                        },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            val el = latestElement
                            val rad = Math.toRadians(el.rotationDeg.toDouble())
                            val cosA = cos(rad).toFloat()
                            val sinA = sin(rad).toFloat()
                            val pageDx = dragAmount.x * cosA - dragAmount.y * sinA
                            val pageDy = dragAmount.x * sinA + dragAmount.y * cosA

                            var nextX = (el.centerX + pageDx / latestPageW).coerceIn(0.02f, 0.98f)
                            var nextY = (el.centerY + pageDy / latestPageH).coerceIn(0.02f, 0.98f)
                            if (snapToCenter) {
                                if (abs(nextX - 0.5f) < 0.012f) nextX = 0.5f
                                if (abs(nextY - 0.5f) < 0.012f) nextY = 0.5f
                            }
                            onUpdateTransform(el.id, nextX, nextY, null, null, null)
                        },
                        onDragEnd = { onCommitGesture() },
                        onDragCancel = { onCommitGesture() }
                    )
                }
                .testTag("canvas_element_${element.id}")
        ) {
            when (element) {
                is ImageElement -> {
                    val bmp = remember(element.assetPath) {
                        decodeOverlayBitmap(element.assetPath)
                    }
                    if (bmp != null) {
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = element.label,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }

                is TextElement -> {
                    val fontSizePx = element.fontSizePt * (pageWidthPx / pageWidthPt)
                    val fontSizeSp = with(density) { fontSizePx.toSp() }
                    val bgColor = element.backgroundArgb?.let { Color(it.toInt()) } ?: Color.Transparent
                    val fontFamily = when (element.fontStyle) {
                        TextFontStyle.SANS -> BodyFontFamily
                        TextFontStyle.MONO -> MonoFontFamily
                        TextFontStyle.SERIF -> DisplayFontFamily
                    }
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxSize()
                            .background(bgColor, RoundedCornerShape(3.dp))
                            .padding(horizontal = 4.dp * invZoom, vertical = 2.dp * invZoom)
                    ) {
                        Text(
                            text = element.text,
                            color = Color(element.colorArgb.toInt()),
                            style = TextStyle(
                                fontFamily = fontFamily,
                                fontWeight = if (element.isBold) FontWeight.Bold else FontWeight.Normal,
                                fontSize = fontSizeSp,
                                lineHeight = (fontSizeSp.value * 1.25f).sp,
                                textAlign = TextAlign.Center
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }

        // Selection Handles (4 Corners + Top Rotation Knob) scaled inversely so UI stays razor sharp
        if (isSelected) {
            val stemX = handlePadPx + elW / 2f
            val stemTopY = handlePadPx
            val stemBottomY = handlePadPx + rotStemPx
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawLine(
                    color = ElectricCyan,
                    start = Offset(stemX, stemTopY + 6f * invZoom),
                    end = Offset(stemX, stemBottomY),
                    strokeWidth = 2.4f * invZoom
                )
            }

            // Rotation Handle (maintains ~48dp on physical screen regardless of zoom)
            val rotTouchDp = (48.dp * invZoom).coerceAtLeast(14.dp)
            val rotTouchSizePx = with(density) { rotTouchDp.toPx() }
            val rotKnobOffsetX = (handlePadPx + elW / 2f - rotTouchSizePx / 2f).roundToInt()
            val rotKnobOffsetY = (handlePadPx - rotTouchSizePx / 2f).roundToInt()
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .offset { IntOffset(rotKnobOffsetX, rotKnobOffsetY) }
                    .size(rotTouchDp)
                    .pointerInput(element.id) {
                        var initialRotDeg = 0f
                        detectDragGestures(
                            onDragStart = {
                                onBeginGesture()
                                initialRotDeg = latestElement.rotationDeg
                            },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                val el = latestElement
                                val radius = (el.heightNorm * latestPageH / 2f + rotStemPx).coerceAtLeast(48f)
                                val deltaDeg = (dragAmount.x / radius) * (180f / PI.toFloat())
                                initialRotDeg = ((initialRotDeg + deltaDeg) % 360f + 360f) % 360f
                                val snapped = listOf(0f, 90f, 180f, 270f, 360f).firstOrNull {
                                    abs(initialRotDeg - it) < 2.5f
                                }?.let { if (it == 360f) 0f else it } ?: initialRotDeg
                                onUpdateTransform(el.id, null, null, null, null, snapped)
                            },
                            onDragEnd = { onCommitGesture() },
                            onDragCancel = { onCommitGesture() }
                        )
                    }
                    .testTag("rotate_handle_${element.id}")
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size((24.dp * invZoom).coerceAtLeast(9.dp))
                        .clip(CircleShape)
                        .background(ElectricBlue)
                        .border((2.dp * invZoom).coerceAtLeast(0.8.dp), Color.White, CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Putar elemen",
                        tint = Color.White,
                        modifier = Modifier.size((13.dp * invZoom).coerceAtLeast(5.dp))
                    )
                }
            }

            // 4 Corner Resize Handles
            val corners = listOf(
                CornerHandle.TOP_LEFT to Offset(handlePadPx, handlePadPx + rotStemPx),
                CornerHandle.TOP_RIGHT to Offset(handlePadPx + elW, handlePadPx + rotStemPx),
                CornerHandle.BOTTOM_LEFT to Offset(handlePadPx, handlePadPx + rotStemPx + elH),
                CornerHandle.BOTTOM_RIGHT to Offset(handlePadPx + elW, handlePadPx + rotStemPx + elH)
            )
            val handleTouchDp = (46.dp * invZoom).coerceAtLeast(13.dp)
            val handleTouchPx = with(density) { handleTouchDp.toPx() }

            corners.forEach { (corner, pos) ->
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                (pos.x - handleTouchPx / 2f).roundToInt(),
                                (pos.y - handleTouchPx / 2f).roundToInt()
                            )
                        }
                        .size(handleTouchDp)
                        .pointerInput(element.id, corner) {
                            detectDragGestures(
                                onDragStart = { onBeginGesture() },
                                onDrag = { change, dragAmount ->
                                    change.consume()
                                    val el = latestElement
                                    val signX = if (corner == CornerHandle.TOP_RIGHT || corner == CornerHandle.BOTTOM_RIGHT) 1f else -1f
                                    val signY = if (corner == CornerHandle.BOTTOM_LEFT || corner == CornerHandle.BOTTOM_RIGHT) 1f else -1f

                                    val dW = (dragAmount.x * signX * 2f) / latestPageW
                                    val dH = (dragAmount.y * signY * 2f) / latestPageH

                                    when (el) {
                                        is ImageElement -> {
                                            val pageAspect = latestPageW / latestPageH
                                            val safeAspect = el.aspectRatio.coerceAtLeast(0.1f)
                                            // Blend horizontal and vertical corner drag seamlessly while preserving strict aspect ratio
                                            val diagDeltaW = (dW + (dH * safeAspect) / pageAspect) * 0.5f
                                            val maxWByHeight = (1.10f * safeAspect) / pageAspect
                                            val minWByHeight = (0.025f * safeAspect) / pageAspect
                                            val minW = max(0.04f, minWByHeight)
                                            val maxW = minOf(1.15f, maxWByHeight).coerceAtLeast(minW)
                                            val nextW = (el.widthNorm + diagDeltaW).coerceIn(minW, maxW)
                                            val nextH = (nextW * pageAspect) / safeAspect
                                            onUpdateTransform(el.id, null, null, nextW, nextH, null)
                                        }

                                        is TextElement -> {
                                            val nextW = (el.widthNorm + dW).coerceIn(0.10f, 1.15f)
                                            val nextH = (el.heightNorm + dH).coerceIn(0.04f, 0.85f)
                                            onUpdateTransform(el.id, null, null, nextW, nextH, null)
                                        }
                                    }
                                },
                                onDragEnd = { onCommitGesture() },
                                onDragCancel = { onCommitGesture() }
                            )
                        }
                        .testTag("resize_${corner.name.lowercase()}_${element.id}")
                ) {
                    Box(
                        modifier = Modifier
                            .size((13.dp * invZoom).coerceAtLeast(5.dp))
                            .clip(CircleShape)
                            .background(Color.White)
                            .border((2.2.dp * invZoom).coerceAtLeast(0.8.dp), ElectricBlue, CircleShape)
                    )
                }
            }
        }
    }
}

private fun decodeOverlayBitmap(path: String, maxDim: Int = 512): Bitmap? {
    val file = File(path)
    if (!file.exists()) return null
    val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, boundsOpts)
    val srcW = boundsOpts.outWidth
    val srcH = boundsOpts.outHeight
    if (srcW <= 0 || srcH <= 0) return null

    var sampleSize = 1
    while (maxOf(srcW / sampleSize, srcH / sampleSize) > maxDim * 2) {
        sampleSize *= 2
    }
    val opts = BitmapFactory.Options().apply {
        inSampleSize = sampleSize
        inPreferredConfig = Bitmap.Config.ARGB_8888
    }
    return BitmapFactory.decodeFile(path, opts)
}
