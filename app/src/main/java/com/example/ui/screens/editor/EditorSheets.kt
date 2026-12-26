package com.example.ui.screens.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Draw
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.VerticalAlignBottom
import androidx.compose.material.icons.outlined.VerticalAlignTop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.data.local.AssetEntity
import com.example.model.ImageElement
import com.example.model.PageElement
import com.example.model.TextElement
import com.example.model.TextFontStyle
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CoralDanger
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricContainer
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.NavyElevated
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.io.File
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TextComposerSheet(
    editingElement: TextElement?,
    onDismiss: () -> Unit,
    onConfirm: (
        text: String,
        fontStyle: TextFontStyle,
        fontSizePt: Float,
        colorArgb: Long,
        isBold: Boolean,
        backgroundArgb: Long?
    ) -> Unit
) {
    var text by remember(editingElement) { mutableStateOf(editingElement?.text ?: "") }
    var fontStyle by remember(editingElement) { mutableStateOf(editingElement?.fontStyle ?: TextFontStyle.SANS) }
    var fontSizePt by remember(editingElement) { mutableFloatStateOf(editingElement?.fontSizePt ?: 18f) }
    var colorArgb by remember(editingElement) { mutableStateOf(editingElement?.colorArgb ?: 0xFF0F172A) }
    var isBold by remember(editingElement) { mutableStateOf(editingElement?.isBold ?: false) }
    var backgroundArgb by remember(editingElement) { mutableStateOf(editingElement?.backgroundArgb) }

    val textColors = listOf(
        0xFF0F172A,
        0xFF000000,
        0xFF2563EB,
        0xFFDC2626,
        0xFF059669,
        0xFFFFFFFF
    )
    val bgOptions: List<Pair<String, Long?>> = listOf(
        "Transparan" to null,
        "Putih" to 0xFFFFFFFF,
        "Krem" to 0xFFFEF3C7,
        "Navy" to 0xFF0B1325
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = NavyElevated,
        contentColor = TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
        ) {
            Text(
                text = if (editingElement == null) "Tambah Teks Baru" else "Edit Teks",
                style = MaterialTheme.typography.titleLarge,
                color = TextPrimary
            )
            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text("Ketik teks...") },
                minLines = 2,
                maxLines = 4,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("text_composer_input")
            )

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Ukuran: ${fontSizePt.roundToInt()} pt",
                    style = MaterialTheme.typography.titleSmall,
                    color = TextPrimary
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Tebal", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Switch(checked = isBold, onCheckedChange = { isBold = it })
                }
            }

            Slider(
                value = fontSizePt,
                onValueChange = { fontSizePt = it },
                valueRange = 8f..56f,
                colors = SliderDefaults.colors(
                    thumbColor = ElectricCyan,
                    activeTrackColor = ElectricBlue
                )
            )

            Spacer(modifier = Modifier.height(8.dp))
            Text("Gaya Huruf", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
            Spacer(modifier = Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextFontStyle.entries.forEach { style ->
                    FilterChip(
                        selected = fontStyle == style,
                        onClick = { fontStyle = style },
                        label = { Text(style.name) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = ElectricContainer,
                            selectedLabelColor = ElectricCyan
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Text("Warna Teks", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
            Spacer(modifier = Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                textColors.forEach { argb ->
                    val selected = colorArgb == argb
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(Color(argb.toInt()))
                            .border(
                                width = if (selected) 2.5.dp else 1.dp,
                                color = if (selected) ElectricCyan else BorderSubtle,
                                shape = CircleShape
                            )
                            .clickable { colorArgb = argb }
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Text("Latar Kotak Teks", style = MaterialTheme.typography.labelLarge, color = TextSecondary)
            Spacer(modifier = Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                bgOptions.forEach { (label, argb) ->
                    FilterChip(
                        selected = backgroundArgb == argb,
                        onClick = { backgroundArgb = argb },
                        label = { Text(label) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = ElectricContainer,
                            selectedLabelColor = ElectricCyan
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            Row(
                horizontalArrangement = Arrangement.End,
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedButton(onClick = onDismiss) {
                    Text("Batal", color = TextSecondary)
                }
                Spacer(modifier = Modifier.width(10.dp))
                Button(
                    enabled = text.isNotBlank(),
                    colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                    onClick = {
                        onConfirm(text.trim(), fontStyle, fontSizePt, colorArgb, isBold, backgroundArgb)
                    },
                    modifier = Modifier.testTag("text_composer_confirm")
                ) {
                    Text(if (editingElement == null) "Tambah Teks" else "Simpan Teks")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AssetPickerSheet(
    assets: List<AssetEntity>,
    onDismiss: () -> Unit,
    onSelectAsset: (AssetEntity) -> Unit,
    onOpenSignaturePad: () -> Unit,
    onPickImageFromDevice: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = NavyElevated,
        contentColor = TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Tempel Stempel, Logo, atau TTD",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Outlined.Close, contentDescription = "Tutup", tint = TextSecondary)
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onOpenSignaturePad()
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Outlined.Draw, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Buat TTD", color = TextPrimary)
                }
                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onPickImageFromDevice()
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Outlined.Image, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Pilih Gambar", color = TextPrimary)
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 136.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(340.dp)
            ) {
                items(assets, key = { it.id }) { asset ->
                    Surface(
                        color = NavyPrimary,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .border(1.dp, BorderSubtle, RoundedCornerShape(14.dp))
                            .clickable { onSelectAsset(asset) }
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .aspectRatio(1.4f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(Color(0xFFF1F5F9))
                                    .padding(8.dp)
                            ) {
                                AsyncImage(
                                    model = File(asset.filePath),
                                    contentDescription = asset.name,
                                    contentScale = ContentScale.Fit,
                                    modifier = Modifier.fillMaxSize()
                                )
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = asset.name,
                                style = MaterialTheme.typography.labelLarge,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = asset.category,
                                style = MaterialTheme.typography.labelSmall,
                                color = TextMuted
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LayersSheet(
    pageIndex: Int,
    pageElements: List<PageElement>,
    selectedElementId: String?,
    onDismiss: () -> Unit,
    onSelectElement: (String) -> Unit,
    onBringForward: (String) -> Unit,
    onSendBackward: (String) -> Unit,
    onBringToFront: (String) -> Unit,
    onSendToBack: (String) -> Unit,
    onDuplicate: (String) -> Unit,
    onDelete: (String) -> Unit
) {
    val ordered = remember(pageElements) { pageElements.sortedByDescending { it.zIndex } }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = NavyElevated,
        contentColor = TextPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 24.dp)
        ) {
            Text(
                text = "Layer Halaman ${pageIndex + 1} (${ordered.size})",
                style = MaterialTheme.typography.titleLarge,
                color = TextPrimary
            )
            Text(
                text = "Layer teratas tampil di depan layer di bawahnya saat diekspor ke PDF.",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
            Spacer(modifier = Modifier.height(12.dp))

            if (ordered.isEmpty()) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp)
                ) {
                    Text(
                        text = "Belum ada objek tempelan pada halaman ini.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(320.dp)
                ) {
                    items(ordered, key = { it.id }) { el ->
                        val isSelected = el.id == selectedElementId
                        val title = when (el) {
                            is ImageElement -> el.label
                            is TextElement -> el.text.replace("\n", " ")
                        }
                        Surface(
                            color = if (isSelected) ElectricContainer else NavyPrimary,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(
                                    1.dp,
                                    if (isSelected) ElectricCyan else BorderSubtle,
                                    RoundedCornerShape(14.dp)
                                )
                                .clickable { onSelectElement(el.id) }
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            ) {
                                Icon(
                                    imageVector = if (el is ImageElement) Icons.Outlined.Image else Icons.Outlined.TextFields,
                                    contentDescription = null,
                                    tint = ElectricCyan,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = title,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = TextPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "Layer #${el.zIndex + 1} · ${el.rotationDeg.roundToInt()}°",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextMuted
                                    )
                                }

                                IconButton(onClick = { onBringToFront(el.id) }) {
                                    Icon(Icons.Outlined.VerticalAlignTop, contentDescription = "Paling depan", tint = TextSecondary, modifier = Modifier.size(18.dp))
                                }
                                IconButton(onClick = { onBringForward(el.id) }) {
                                    Icon(Icons.Outlined.ArrowUpward, contentDescription = "Majukan", tint = TextSecondary, modifier = Modifier.size(18.dp))
                                }
                                IconButton(onClick = { onSendBackward(el.id) }) {
                                    Icon(Icons.Outlined.ArrowDownward, contentDescription = "Mundurkan", tint = TextSecondary, modifier = Modifier.size(18.dp))
                                }
                                IconButton(onClick = { onSendToBack(el.id) }) {
                                    Icon(Icons.Outlined.VerticalAlignBottom, contentDescription = "Paling belakang", tint = TextSecondary, modifier = Modifier.size(18.dp))
                                }
                                IconButton(onClick = { onDuplicate(el.id) }) {
                                    Icon(Icons.Outlined.ContentCopy, contentDescription = "Duplikat", tint = ElectricCyan, modifier = Modifier.size(18.dp))
                                }
                                IconButton(onClick = { onDelete(el.id) }) {
                                    Icon(Icons.Outlined.Delete, contentDescription = "Hapus", tint = CoralDanger, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
