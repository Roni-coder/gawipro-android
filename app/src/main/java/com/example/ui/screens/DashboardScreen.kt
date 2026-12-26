package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.outlined.AddPhotoAlternate
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.EditNote
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.SaveAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.ai.AiChatMessage
import com.example.ai.AiPipelineStage
import com.example.ai.AiProcessingStatus
import com.example.ai.ChatAttachmentPdf
import com.example.ai.ChatAttachmentPhoto
import com.example.ai.GeneratedVisualAssetPreview
import com.example.ui.components.GawiProAnimatedLogo
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.CoralDanger
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricContainer
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldAccent
import com.example.ui.theme.NavyAbyss
import com.example.ui.theme.NavyElevated
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.NavySurfaceHigh
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.io.File
import kotlinx.coroutines.delay

private val chatBanjarWaitMessages = listOf(
    "Tunggui lah setumat...",
    "Bawa beroko dlu dokumen lagi di polah...",
    "Sabar lah, AI lagi mampelajari desain PDF pian...",
    "Teks bersihnya lagi disusunakan dlu...",
    "Logo, stempel & TTD lagi dipolahakan satu-satu..."
)

@Composable
fun DashboardScreen(
    messages: List<AiChatMessage>,
    processingStatus: AiProcessingStatus,
    pendingPdf: ChatAttachmentPdf?,
    pendingPhotos: List<ChatAttachmentPhoto>,
    suggestedDraft: String?,
    onConsumeDraft: () -> Unit,
    onLoadSimulationClick: () -> Unit,
    onAttachPdfClick: () -> Unit,
    onAttachPhotoClick: () -> Unit,
    onRemovePendingPdf: () -> Unit,
    onRemovePendingPhoto: (String) -> Unit,
    onSendPrompt: (String) -> Unit,
    onClearChat: () -> Unit,
    onOpenProjectInEditor: (Long) -> Unit,
    onExportGeneratedPdf: (File, String) -> Unit,
    modifier: Modifier = Modifier
) {
    var inputText by rememberSaveable { mutableStateOf("") }
    val listState = rememberLazyListState()

    LaunchedEffect(suggestedDraft) {
        if (!suggestedDraft.isNullOrBlank()) {
            inputText = suggestedDraft
            onConsumeDraft()
        }
    }

    LaunchedEffect(messages.size, processingStatus.isProcessing, processingStatus.currentStage) {
        val totalItems = messages.size + if (processingStatus.isProcessing) 1 else 0
        if (totalItems > 0) {
            listState.animateScrollToItem(totalItems - 1)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(NavyAbyss)
            .imePadding()
    ) {
        if (messages.isNotEmpty() && !processingStatus.isProcessing) {
            Row(
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 4.dp)
            ) {
                TextButton(
                    onClick = onClearChat,
                    modifier = Modifier.testTag("chat_clear_button")
                ) {
                    Icon(
                        imageVector = Icons.Outlined.DeleteSweep,
                        contentDescription = null,
                        tint = ElectricCyan,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Obrolan Baru", color = ElectricCyan)
                }
            }
        }

        // Main Chat Area (empty clean canvas before first chat)
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            if (messages.isEmpty() && !processingStatus.isProcessing) {
                EmptyChatState(
                    onLoadSimulationClick = onLoadSimulationClick,
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(horizontal = 28.dp)
                )
            } else {
                LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(messages, key = { it.id }) { msg ->
                        if (msg.isUser) {
                            UserChatBubble(message = msg)
                        } else {
                            AssistantChatBubble(
                                message = msg,
                                onOpenProjectInEditor = onOpenProjectInEditor,
                                onExportGeneratedPdf = onExportGeneratedPdf
                            )
                        }
                    }

                    if (processingStatus.isProcessing) {
                        item(key = "ai_processing_live_card") {
                            AiProcessingLiveCard(status = processingStatus)
                        }
                    }
                }
            }
        }

        // Bottom Chat Composer Bar with PDF + Photo Upload
        ChatComposerBar(
            inputText = inputText,
            onInputChange = { inputText = it },
            pendingPdf = pendingPdf,
            pendingPhotos = pendingPhotos,
            isProcessing = processingStatus.isProcessing,
            onAttachPdfClick = onAttachPdfClick,
            onAttachPhotoClick = onAttachPhotoClick,
            onRemovePendingPdf = onRemovePendingPdf,
            onRemovePendingPhoto = onRemovePendingPhoto,
            onSend = {
                val text = inputText
                inputText = ""
                onSendPrompt(text)
            }
        )
    }
}

@Composable
private fun EmptyChatState(
    onLoadSimulationClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val logoPreviewPainter = if (LocalInspectionMode.current) {
        painterResource(R.drawable.logo_gawipro)
    } else null

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = modifier.widthIn(max = 420.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(72.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(Color.White)
                .border(1.5.dp, ElectricCyan.copy(alpha = 0.7f), RoundedCornerShape(20.dp))
                .padding(8.dp)
        ) {
            AsyncImage(
                model = R.drawable.logo_gawipro,
                contentDescription = "Logo GawiPro",
                placeholder = logoPreviewPainter,
                error = logoPreviewPainter,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize()
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = "GawiPro AI Studio",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = TextPrimary,
            textAlign = TextAlign.Center
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Unggah PDF atau foto referensi di bawah, lalu tulis perintah untuk menyusun ulang teks, logo, stempel & tanda tangan.",
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
            textAlign = TextAlign.Center
        )

        Spacer(modifier = Modifier.height(18.dp))

        Surface(
            color = NavyElevated,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier
                .fillMaxWidth()
                .border(1.dp, ElectricBlue.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                .clickable(onClick = onLoadSimulationClick)
                .testTag("load_simulation_pdf_button")
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(ElectricContainer)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.PictureAsPdf,
                        contentDescription = null,
                        tint = ElectricCyan,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Simulasi: PO PT Bintang Bahari Maritim",
                        style = MaterialTheme.typography.titleSmall,
                        color = TextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Ketuk untuk memuat PDF simulasi ke kolom chat",
                        style = MaterialTheme.typography.bodySmall,
                        color = ElectricCyan,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun UserChatBubble(message: AiChatMessage) {
    Row(
        horizontalArrangement = Arrangement.End,
        modifier = Modifier.fillMaxWidth()
    ) {
        Surface(
            color = ElectricContainer,
            shape = RoundedCornerShape(18.dp, 18.dp, 4.dp, 18.dp),
            modifier = Modifier
                .widthIn(max = 320.dp)
                .border(1.dp, ElectricBlue.copy(alpha = 0.45f), RoundedCornerShape(18.dp, 18.dp, 4.dp, 18.dp))
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(14.dp)
            ) {
                if (!message.pdfName.isNullOrBlank()) {
                    Surface(
                        color = NavyPrimary.copy(alpha = 0.85f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.border(1.dp, ElectricCyan.copy(alpha = 0.35f), RoundedCornerShape(10.dp))
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.PictureAsPdf,
                                contentDescription = "PDF Terlampir",
                                tint = ElectricCyan,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = message.pdfName,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                if (!message.pdfMeta.isNullOrBlank()) {
                                    Text(
                                        text = message.pdfMeta,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextSecondary
                                    )
                                }
                            }
                        }
                    }
                }

                if (message.photoPaths.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(message.photoPaths) { path ->
                            val file = File(path)
                            if (file.exists()) {
                                AsyncImage(
                                    model = file,
                                    contentDescription = "Foto referensi terlampir",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(64.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .border(1.dp, ElectricCyan.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                                )
                            }
                        }
                    }
                }

                Text(
                    text = message.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextPrimary
                )
            }
        }
    }
}

@Composable
private fun AiProcessingLiveCard(status: AiProcessingStatus) {
    var msgIdx by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(2300L)
            msgIdx = (msgIdx + 1) % chatBanjarWaitMessages.size
        }
    }

    val orderedStages = listOf(
        AiPipelineStage.ANALYZING_PDF,
        AiPipelineStage.BUILDING_CLEAN_TEXT_PDF,
        AiPipelineStage.GENERATING_ASSETS,
        AiPipelineStage.FINALIZING_PDF
    )
    val currentStageIdx = orderedStages.indexOf(status.currentStage).coerceAtLeast(0)

    Surface(
        color = NavyElevated,
        shape = RoundedCornerShape(18.dp, 18.dp, 18.dp, 4.dp),
        modifier = Modifier
            .fillMaxWidth(0.95f)
            .border(1.dp, ElectricBlue.copy(alpha = 0.55f), RoundedCornerShape(18.dp, 18.dp, 18.dp, 4.dp))
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                GawiProAnimatedLogo(sizeDp = 50)
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "GawiPro AI",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = ElectricCyan
                    )
                    AnimatedContent(
                        targetState = chatBanjarWaitMessages[msgIdx],
                        transitionSpec = {
                            (fadeIn(tween(300)) + slideInVertically { it / 3 }) togetherWith
                                (fadeOut(tween(220)) + slideOutVertically { -it / 3 })
                        },
                        label = "chat_banjar_wait"
                    ) { banjarLine ->
                        Text(
                            text = banjarLine,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextPrimary,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    if (status.stageDetail.isNotBlank()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = status.stageDetail,
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }
                }
            }

            HorizontalDivider(color = BorderSubtle)

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                orderedStages.forEachIndexed { idx, stage ->
                    val isDone = idx < currentStageIdx
                    val isActive = idx == currentStageIdx
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        when {
                            isDone -> Icon(
                                imageVector = Icons.Outlined.CheckCircle,
                                contentDescription = null,
                                tint = EmeraldAccent,
                                modifier = Modifier.size(18.dp)
                            )
                            isActive -> CircularProgressIndicator(
                                strokeWidth = 2.dp,
                                color = ElectricCyan,
                                modifier = Modifier.size(16.dp)
                            )
                            else -> Box(
                                modifier = Modifier
                                    .size(16.dp)
                                    .padding(3.dp)
                                    .clip(CircleShape)
                                    .background(BorderSubtle)
                            )
                        }
                        Text(
                            text = stage.title,
                            style = MaterialTheme.typography.labelMedium,
                            color = when {
                                isDone -> EmeraldAccent
                                isActive -> TextPrimary
                                else -> TextMuted
                            },
                            fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal
                        )
                    }
                }
            }

            if (status.completedAssetPreviews.isNotEmpty()) {
                GeneratedAssetsStrip(assets = status.completedAssetPreviews)
            }
        }
    }
}

@Composable
private fun AssistantChatBubble(
    message: AiChatMessage,
    onOpenProjectInEditor: (Long) -> Unit,
    onExportGeneratedPdf: (File, String) -> Unit
) {
    val borderColor = if (message.isError) CoralDanger.copy(alpha = 0.65f) else BorderSubtle
    val containerColor = if (message.isError) CoralDanger.copy(alpha = 0.12f) else NavyElevated

    Surface(
        color = containerColor,
        shape = RoundedCornerShape(18.dp, 18.dp, 18.dp, 4.dp),
        modifier = Modifier
            .fillMaxWidth(0.95f)
            .border(1.dp, borderColor, RoundedCornerShape(18.dp, 18.dp, 18.dp, 4.dp))
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = if (message.isError) Icons.Outlined.ErrorOutline else Icons.Outlined.AutoAwesome,
                    contentDescription = null,
                    tint = if (message.isError) CoralDanger else ElectricCyan,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = if (message.isError) "Kendala Pemrosesan AI" else "GawiPro AI",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (message.isError) CoralDanger else ElectricCyan
                )
            }

            Text(
                text = message.text,
                style = MaterialTheme.typography.bodyMedium,
                color = TextPrimary
            )

            if (!message.designAnalysis.isNullOrBlank()) {
                Surface(
                    color = NavyPrimary,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, BorderSubtle, RoundedCornerShape(12.dp))
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(12.dp)
                    ) {
                        Text(
                            text = "ANALISIS DESAIN & TATA LETAK",
                            style = MaterialTheme.typography.labelSmall,
                            color = ElectricCyan
                        )
                        Text(
                            text = message.designAnalysis,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                }
            }

            val previewFile = message.resultPreviewPath?.let { File(it) }?.takeIf { it.exists() }
            if (previewFile != null) {
                Surface(
                    color = NavySurfaceHigh,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, ElectricBlue.copy(alpha = 0.4f), RoundedCornerShape(14.dp))
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(10.dp)
                    ) {
                        AsyncImage(
                            model = previewFile,
                            contentDescription = "Pratinjau halaman PDF hasil AI",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .width(76.dp)
                                .aspectRatio(0.72f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color.White)
                        )
                        Column(
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = "Dokumen PDF Siap",
                                style = MaterialTheme.typography.titleSmall,
                                color = TextPrimary
                            )
                            Text(
                                text = "Teks vektor bersih disusun terlebih dahulu, lalu aset visual tajam dipasang di posisi presisi.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    }
                }
            }

            if (message.generatedAssets.isNotEmpty()) {
                GeneratedAssetsStrip(assets = message.generatedAssets)
            }

            if (message.assetErrors.isNotEmpty()) {
                Surface(
                    color = CoralDanger.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, CoralDanger.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                ) {
                    Column(
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.padding(12.dp)
                    ) {
                        Text(
                            text = "KENDALA GENERASI ASET VISUAL AI",
                            style = MaterialTheme.typography.labelSmall,
                            color = CoralDanger
                        )
                        message.assetErrors.forEach { errLine ->
                            Text(
                                text = "• $errLine",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextPrimary
                            )
                        }
                    }
                }
            }

            val projectId = message.resultProjectId
            val pdfFile = message.resultPdfFilePath?.let { File(it) }?.takeIf { it.exists() }
            if (projectId != null || pdfFile != null) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (projectId != null) {
                        Button(
                            onClick = { onOpenProjectInEditor(projectId) },
                            colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("chat_open_editor_$projectId")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.EditNote,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Buka Editor", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    if (pdfFile != null) {
                        OutlinedButton(
                            onClick = {
                                val suggested = pdfFile.nameWithoutExtension
                                    .substringBeforeLast('_')
                                    .ifBlank { "GawiPro_AI" } + ".pdf"
                                onExportGeneratedPdf(pdfFile, suggested)
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("chat_export_pdf")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.SaveAlt,
                                contentDescription = null,
                                tint = ElectricCyan,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Simpan PDF", color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GeneratedAssetsStrip(assets: List<GeneratedVisualAssetPreview>) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = "ASET VISUAL YANG DIBUAT AI (${assets.size})",
            style = MaterialTheme.typography.labelSmall,
            color = TextMuted
        )
        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(assets, key = { "${it.assetType}_${it.imagePath}" }) { asset ->
                val imgFile = File(asset.imagePath)
                Surface(
                    color = Color.White,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .width(108.dp)
                        .border(1.dp, BorderSubtle, RoundedCornerShape(12.dp))
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(8.dp)
                    ) {
                        if (imgFile.exists()) {
                            AsyncImage(
                                model = imgFile,
                                contentDescription = asset.label,
                                contentScale = ContentScale.Fit,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = asset.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF0F172A),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatComposerBar(
    inputText: String,
    onInputChange: (String) -> Unit,
    pendingPdf: ChatAttachmentPdf?,
    pendingPhotos: List<ChatAttachmentPhoto>,
    isProcessing: Boolean,
    onAttachPdfClick: () -> Unit,
    onAttachPhotoClick: () -> Unit,
    onRemovePendingPdf: () -> Unit,
    onRemovePendingPhoto: (String) -> Unit,
    onSend: () -> Unit
) {
    val canSend = !isProcessing &&
        (inputText.isNotBlank() || pendingPdf != null || pendingPhotos.isNotEmpty())

    Surface(
        color = NavyPrimary,
        modifier = Modifier
            .fillMaxWidth()
            .border(width = 1.dp, color = BorderSubtle)
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            if (pendingPdf != null || pendingPhotos.isNotEmpty()) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (pendingPdf != null) {
                        item(key = "pending_pdf_chip") {
                            Surface(
                                color = ElectricContainer,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.border(1.dp, ElectricBlue.copy(alpha = 0.55f), RoundedCornerShape(12.dp))
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(start = 8.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)
                                ) {
                                    val thumbFile = pendingPdf.previewThumbPath?.let { File(it) }?.takeIf { it.exists() }
                                    if (thumbFile != null) {
                                        AsyncImage(
                                            model = thumbFile,
                                            contentDescription = pendingPdf.fileName,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier
                                                .size(width = 28.dp, height = 38.dp)
                                                .clip(RoundedCornerShape(6.dp))
                                                .background(Color.White)
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Outlined.PictureAsPdf,
                                            contentDescription = null,
                                            tint = ElectricCyan,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column(modifier = Modifier.widthIn(max = 170.dp)) {
                                        Text(
                                            text = pendingPdf.fileName,
                                            style = MaterialTheme.typography.labelMedium,
                                            color = TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${pendingPdf.pageCount} hal · ${pendingPdf.dimensionsLabel}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TextSecondary
                                        )
                                    }
                                    IconButton(
                                        onClick = onRemovePendingPdf,
                                        modifier = Modifier.testTag("remove_pending_pdf")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Outlined.Close,
                                            contentDescription = "Hapus lampiran PDF",
                                            tint = TextSecondary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    items(pendingPhotos, key = { it.id }) { photo ->
                        Box(modifier = Modifier.size(58.dp)) {
                            AsyncImage(
                                model = photo.localFile,
                                contentDescription = photo.fileName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clip(RoundedCornerShape(10.dp))
                                    .border(1.dp, ElectricCyan.copy(alpha = 0.5f), RoundedCornerShape(10.dp))
                            )
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .minimumInteractiveComponentSize()
                                    .size(22.dp)
                                    .clip(CircleShape)
                                    .background(NavyAbyss.copy(alpha = 0.9f))
                                    .clickable { onRemovePendingPhoto(photo.id) }
                                    .testTag("remove_pending_photo_${photo.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = "Hapus foto",
                                    tint = TextPrimary,
                                    modifier = Modifier.size(13.dp)
                                )
                            }
                        }
                    }
                }
            }

            Surface(
                color = NavyElevated,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, ElectricBlue.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
            ) {
                Row(
                    verticalAlignment = Alignment.Bottom,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                ) {
                    IconButton(
                        onClick = onAttachPdfClick,
                        enabled = !isProcessing,
                        modifier = Modifier.testTag("chat_upload_pdf_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.PictureAsPdf,
                            contentDescription = "Unggah PDF ke Chat",
                            tint = if (isProcessing) TextMuted else ElectricCyan
                        )
                    }

                    IconButton(
                        onClick = onAttachPhotoClick,
                        enabled = !isProcessing,
                        modifier = Modifier.testTag("chat_upload_photo_button")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.AddPhotoAlternate,
                            contentDescription = "Unggah Foto Referensi ke Chat",
                            tint = if (isProcessing) TextMuted else ElectricCyan
                        )
                    }

                    TextField(
                        value = inputText,
                        onValueChange = onInputChange,
                        enabled = !isProcessing,
                        placeholder = {
                            Text(
                                text = "Tulis instruksi PDF atau unggah file...",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextMuted
                            )
                        },
                        maxLines = 4,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                        keyboardActions = KeyboardActions(
                            onSend = {
                                if (canSend) onSend()
                            }
                        ),
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            disabledContainerColor = Color.Transparent,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                            disabledIndicatorColor = Color.Transparent,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary,
                            cursorColor = ElectricCyan
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("chat_prompt_input")
                    )

                    IconButton(
                        onClick = onSend,
                        enabled = canSend,
                        modifier = Modifier
                            .padding(end = 2.dp, bottom = 2.dp)
                            .clip(CircleShape)
                            .background(if (canSend) ElectricBlue else NavySurfaceHigh)
                            .testTag("chat_send_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = "Kirim ke GawiPro AI",
                            tint = if (canSend) Color.White else TextMuted,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
        }
    }
}
