package com.example.ui.screens.editor

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.AutoAwesomeMosaic
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Draw
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.FlipToBack
import androidx.compose.material.icons.outlined.FlipToFront
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.Opacity
import androidx.compose.material.icons.outlined.RotateRight
import androidx.compose.material.icons.outlined.Save
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material.icons.outlined.ZoomIn
import androidx.compose.material.icons.outlined.ZoomOut
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.local.AssetEntity
import com.example.model.StudioSettings
import com.example.model.TextElement
import com.example.model.TextFontStyle
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CoralDanger
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricContainer
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.NavyAbyss
import com.example.ui.theme.NavyElevated
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.NavySurfaceHigh
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.EditorUiState
import kotlin.math.roundToInt

@Composable
fun EditorScreen(
    state: EditorUiState,
    assets: List<AssetEntity>,
    settings: StudioSettings,
    showSidebarMenuButton: Boolean,
    onMenuOrBackClick: () -> Unit,
    onUploadPdfClick: () -> Unit,
    onPickImageClick: () -> Unit,
    onOpenSignaturePad: () -> Unit,
    onInsertAsset: (AssetEntity) -> Unit,
    onAddText: (String, TextFontStyle, Float, Long, Boolean, Long?) -> Unit,
    onUpdateText: (String, String, TextFontStyle, Float, Long, Boolean, Long?) -> Unit,
    onGoToPage: (Int) -> Unit,
    onLoadThumbnails: () -> Unit,
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
    onResetZoom: () -> Unit,
    onSetZoom: (Float) -> Unit,
    onSelectElement: (String?) -> Unit,
    onBeginTransformGesture: () -> Unit,
    onUpdateTransformLive: (String, Float?, Float?, Float?, Float?, Float?) -> Unit,
    onCommitTransformGesture: () -> Unit,
    onCycleOpacity: (String) -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onDuplicateElement: (String) -> Unit,
    onDeleteElement: (String) -> Unit,
    onBringForward: (String) -> Unit,
    onSendBackward: (String) -> Unit,
    onBringToFront: (String) -> Unit,
    onSendToBack: (String) -> Unit,
    onSaveNow: () -> Unit,
    onExportPdf: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showTextSheet by remember { mutableStateOf(false) }
    var editingTextElement by remember { mutableStateOf<TextElement?>(null) }
    var showAssetSheet by remember { mutableStateOf(false) }
    var showLayersSheet by remember { mutableStateOf(false) }
    var showPageStrip by remember { mutableStateOf(false) }

    val pageElements = remember(state.elements, state.currentPageIndex) {
        state.elements.filter { it.pageIndex == state.currentPageIndex }
    }
    val selectedElement = remember(pageElements, state.selectedElementId) {
        pageElements.find { it.id == state.selectedElementId }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(NavyAbyss)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .background(NavyPrimary)
                .statusBarsPadding()
                .padding(horizontal = 8.dp, vertical = 6.dp)
        ) {
            IconButton(
                onClick = onMenuOrBackClick,
                modifier = Modifier.testTag("editor_nav_button")
            ) {
                Icon(
                    imageVector = if (showSidebarMenuButton) Icons.Outlined.Menu else Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Kembali atau Menu",
                    tint = TextPrimary
                )
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = state.project?.name ?: "Editor PDF GawiPro",
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (state.project != null) {
                    Text(
                        text = "Hal ${state.currentPageIndex + 1} / ${state.pageCount} · ${(state.zoomScale * 100).roundToInt()}%",
                        style = MaterialTheme.typography.labelSmall,
                        color = ElectricCyan
                    )
                }
            }

            IconButton(
                onClick = onUndo,
                enabled = state.canUndo,
                modifier = Modifier.testTag("editor_undo_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Undo,
                    contentDescription = "Urungkan (Undo)",
                    tint = if (state.canUndo) TextPrimary else TextMuted
                )
            }

            IconButton(
                onClick = onRedo,
                enabled = state.canRedo,
                modifier = Modifier.testTag("editor_redo_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Redo,
                    contentDescription = "Ulangi (Redo)",
                    tint = if (state.canRedo) TextPrimary else TextMuted
                )
            }

            if (state.project != null) {
                IconButton(
                    onClick = onSaveNow,
                    modifier = Modifier.testTag("editor_save_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Save,
                        contentDescription = "Simpan Proyek",
                        tint = TextSecondary
                    )
                }

                Spacer(modifier = Modifier.width(4.dp))

                Button(
                    onClick = onExportPdf,
                    enabled = !state.isExporting,
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.testTag("editor_export_button")
                ) {
                    if (state.isExporting) {
                        CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.FileDownload,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(5.dp))
                        Text("Ekspor", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }

        HorizontalDivider(color = BorderSubtle)

        if (state.project == null) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(24.dp)
            ) {
                Surface(
                    color = NavyElevated,
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier
                        .border(1.dp, BorderSubtle, RoundedCornerShape(20.dp))
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(28.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.UploadFile,
                            contentDescription = null,
                            tint = ElectricCyan,
                            modifier = Modifier.size(44.dp)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = "Belum Ada Dokumen PDF Aktif",
                            style = MaterialTheme.typography.titleLarge,
                            color = TextPrimary
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Unggah PDF dari perangkat atau buka proyek dari Dashboard untuk mulai mengedit.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                        Spacer(modifier = Modifier.height(18.dp))
                        Button(
                            onClick = onUploadPdfClick,
                            colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("editor_empty_upload_button")
                        ) {
                            Text("Unggah PDF")
                        }
                    }
                }
            }
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                InteractivePdfCanvas(
                    renderedPage = state.renderedPage,
                    isRenderingPage = state.isRenderingPage,
                    zoomScale = state.zoomScale,
                    elementsOnPage = pageElements,
                    selectedElementId = state.selectedElementId,
                    showGridGuides = settings.showGridGuides,
                    onZoomChange = onSetZoom,
                    onSelectElement = onSelectElement,
                    onBeginTransformGesture = onBeginTransformGesture,
                    onUpdateTransformLive = { id, cx, cy, w, h, rot ->
                        onUpdateTransformLive(id, cx, cy, w, h, rot)
                    },
                    onCommitTransformGesture = onCommitTransformGesture,
                    onEditTextElement = { textEl ->
                        editingTextElement = textEl
                        showTextSheet = true
                    }
                )

                if (settings.showCoordinateHud && selectedElement != null) {
                    Surface(
                        color = NavyPrimary.copy(alpha = 0.9f),
                        shape = RoundedCornerShape(99.dp),
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 10.dp)
                            .border(1.dp, BorderSubtle, RoundedCornerShape(99.dp))
                    ) {
                        Text(
                            text = "X:${(selectedElement.centerX * 100).roundToInt()}%  " +
                                "Y:${(selectedElement.centerY * 100).roundToInt()}%  " +
                                "L:${(selectedElement.widthNorm * 100).roundToInt()}%  " +
                                "${selectedElement.rotationDeg.roundToInt()}°",
                            style = MaterialTheme.typography.labelMedium,
                            color = ElectricCyan,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Surface(
                        color = NavyPrimary.copy(alpha = 0.94f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.border(1.dp, BorderSubtle, RoundedCornerShape(14.dp))
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { onGoToPage(state.currentPageIndex - 1) },
                                enabled = state.currentPageIndex > 0,
                                modifier = Modifier.testTag("editor_prev_page")
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                                    contentDescription = "Halaman sebelumnya",
                                    tint = if (state.currentPageIndex > 0) TextPrimary else TextMuted
                                )
                            }
                            Text(
                                text = "${state.currentPageIndex + 1} / ${state.pageCount}",
                                style = MaterialTheme.typography.labelMedium,
                                color = TextPrimary,
                                modifier = Modifier
                                    .clickable {
                                        val next = !showPageStrip
                                        showPageStrip = next
                                        if (next) onLoadThumbnails()
                                    }
                                    .padding(horizontal = 6.dp, vertical = 10.dp)
                                    .testTag("editor_page_indicator")
                            )
                            IconButton(
                                onClick = { onGoToPage(state.currentPageIndex + 1) },
                                enabled = state.currentPageIndex < state.pageCount - 1,
                                modifier = Modifier.testTag("editor_next_page")
                            ) {
                                Icon(
                                    Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                    contentDescription = "Halaman berikutnya",
                                    tint = if (state.currentPageIndex < state.pageCount - 1) TextPrimary else TextMuted
                                )
                            }
                        }
                    }

                    Surface(
                        color = NavyPrimary.copy(alpha = 0.94f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.border(1.dp, BorderSubtle, RoundedCornerShape(14.dp))
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = onZoomOut,
                                modifier = Modifier.testTag("editor_zoom_out")
                            ) {
                                Icon(Icons.Outlined.ZoomOut, contentDescription = "Perkecil", tint = TextPrimary)
                            }
                            Text(
                                text = "${(state.zoomScale * 100).roundToInt()}%",
                                style = MaterialTheme.typography.labelMedium,
                                color = ElectricCyan,
                                modifier = Modifier
                                    .clickable(onClick = onResetZoom)
                                    .padding(horizontal = 6.dp, vertical = 10.dp)
                                    .testTag("editor_zoom_reset")
                            )
                            IconButton(
                                onClick = onZoomIn,
                                modifier = Modifier.testTag("editor_zoom_in")
                            ) {
                                Icon(Icons.Outlined.ZoomIn, contentDescription = "Perbesar", tint = TextPrimary)
                            }
                        }
                    }
                }
            }

            AnimatedVisibility(visible = showPageStrip && state.pageCount > 1) {
                PageThumbnailStrip(
                    pageCount = state.pageCount,
                    currentPageIndex = state.currentPageIndex,
                    thumbnails = state.pageThumbnails,
                    onSelectPage = { idx ->
                        onGoToPage(idx)
                        showPageStrip = false
                    }
                )
            }

            AnimatedVisibility(visible = selectedElement != null) {
                selectedElement?.let { sel ->
                    Surface(
                        color = NavyElevated,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, ElectricBlue.copy(alpha = 0.45f))
                    ) {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (sel is TextElement) {
                                item {
                                    EditorChipAction(
                                        icon = Icons.Outlined.Edit,
                                        label = "Ubah",
                                        onClick = {
                                            editingTextElement = sel
                                            showTextSheet = true
                                        },
                                        testTag = "selected_edit_text"
                                    )
                                }
                            }
                            item {
                                EditorChipAction(
                                    icon = Icons.Outlined.RotateRight,
                                    label = "Putar +15°",
                                    onClick = {
                                        onBeginTransformGesture()
                                        onUpdateTransformLive(sel.id, null, null, null, null, sel.rotationDeg + 15f)
                                        onCommitTransformGesture()
                                    },
                                    testTag = "selected_rotate_15"
                                )
                            }
                            item {
                                EditorChipAction(
                                    icon = Icons.Outlined.Opacity,
                                    label = "Transparansi ${(sel.opacity * 100).roundToInt()}%",
                                    onClick = { onCycleOpacity(sel.id) },
                                    testTag = "selected_opacity"
                                )
                            }
                            item {
                                EditorChipAction(
                                    icon = Icons.Outlined.ContentCopy,
                                    label = "Duplikat",
                                    onClick = { onDuplicateElement(sel.id) },
                                    testTag = "selected_duplicate"
                                )
                            }
                            item {
                                EditorChipAction(
                                    icon = Icons.Outlined.FlipToFront,
                                    label = "Depan",
                                    onClick = { onBringToFront(sel.id) },
                                    testTag = "selected_front"
                                )
                            }
                            item {
                                EditorChipAction(
                                    icon = Icons.Outlined.FlipToBack,
                                    label = "Belakang",
                                    onClick = { onSendToBack(sel.id) },
                                    testTag = "selected_back"
                                )
                            }
                            item {
                                EditorChipAction(
                                    icon = Icons.Outlined.Delete,
                                    label = "Hapus",
                                    tint = CoralDanger,
                                    onClick = { onDeleteElement(sel.id) },
                                    testTag = "selected_delete"
                                )
                            }
                        }
                    }
                }
            }

            Surface(
                color = NavyPrimary,
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, BorderSubtle)
                    .navigationBarsPadding()
            ) {
                Row(
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp, horizontal = 6.dp)
                ) {
                    StudioToolButton(
                        icon = Icons.Outlined.AddPhotoAlternate,
                        label = "Gambar",
                        onClick = onPickImageClick,
                        testTag = "tool_add_image"
                    )
                    StudioToolButton(
                        icon = Icons.Outlined.Draw,
                        label = "TTD",
                        onClick = onOpenSignaturePad,
                        testTag = "tool_add_signature"
                    )
                    StudioToolButton(
                        icon = Icons.Outlined.AutoAwesomeMosaic,
                        label = "Stempel",
                        onClick = { showAssetSheet = true },
                        testTag = "tool_open_assets"
                    )
                    StudioToolButton(
                        icon = Icons.Outlined.TextFields,
                        label = "Teks",
                        onClick = {
                            editingTextElement = null
                            showTextSheet = true
                        },
                        testTag = "tool_add_text"
                    )
                    StudioToolButton(
                        icon = Icons.Outlined.Layers,
                        label = "Layer (${pageElements.size})",
                        onClick = { showLayersSheet = true },
                        testTag = "tool_open_layers"
                    )
                }
            }
        }
    }

    if (showTextSheet) {
        TextComposerSheet(
            editingElement = editingTextElement,
            onDismiss = {
                showTextSheet = false
                editingTextElement = null
            },
            onConfirm = { text, fontStyle, fontSizePt, colorArgb, isBold, bgArgb ->
                val target = editingTextElement
                if (target == null) {
                    onAddText(text, fontStyle, fontSizePt, colorArgb, isBold, bgArgb)
                } else {
                    onUpdateText(target.id, text, fontStyle, fontSizePt, colorArgb, isBold, bgArgb)
                }
                showTextSheet = false
                editingTextElement = null
            }
        )
    }

    if (showAssetSheet) {
        AssetPickerSheet(
            assets = assets,
            onDismiss = { showAssetSheet = false },
            onSelectAsset = { asset ->
                onInsertAsset(asset)
                showAssetSheet = false
            },
            onOpenSignaturePad = onOpenSignaturePad,
            onPickImageFromDevice = onPickImageClick
        )
    }

    if (showLayersSheet) {
        LayersSheet(
            pageIndex = state.currentPageIndex,
            pageElements = pageElements,
            selectedElementId = state.selectedElementId,
            onDismiss = { showLayersSheet = false },
            onSelectElement = { id ->
                onSelectElement(id)
                showLayersSheet = false
            },
            onBringForward = onBringForward,
            onSendBackward = onSendBackward,
            onBringToFront = onBringToFront,
            onSendToBack = onSendToBack,
            onDuplicate = onDuplicateElement,
            onDelete = onDeleteElement
        )
    }
}

@Composable
private fun PageThumbnailStrip(
    pageCount: Int,
    currentPageIndex: Int,
    thumbnails: Map<Int, Bitmap>,
    onSelectPage: (Int) -> Unit
) {
    Surface(
        color = NavyPrimary,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, BorderSubtle)
    ) {
        LazyRow(
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items((0 until pageCount).toList()) { idx ->
                val isCurrent = idx == currentPageIndex
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (isCurrent) ElectricContainer else NavySurfaceHigh)
                        .border(
                            width = if (isCurrent) 1.5.dp else 1.dp,
                            color = if (isCurrent) ElectricCyan else BorderSubtle,
                            shape = RoundedCornerShape(10.dp)
                        )
                        .clickable { onSelectPage(idx) }
                        .padding(6.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .width(48.dp)
                            .aspectRatio(0.75f)
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color.White)
                    ) {
                        val bmp = thumbnails[idx]
                        if (bmp != null) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "Halaman ${idx + 1}",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Text(
                                text = "${idx + 1}",
                                style = MaterialTheme.typography.labelMedium,
                                color = NavyAbyss
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "H${idx + 1}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isCurrent) ElectricCyan else TextSecondary
                    )
                }
            }
        }
    }
}

@Composable
private fun StudioToolButton(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    testTag: String
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = ElectricCyan,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.height(3.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = TextPrimary,
            maxLines = 1
        )
    }
}

@Composable
private fun EditorChipAction(
    icon: ImageVector,
    label: String,
    tint: Color = TextPrimary,
    onClick: () -> Unit,
    testTag: String
) {
    Surface(
        color = NavySurfaceHigh,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = tint,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = tint
            )
        }
    }
}
