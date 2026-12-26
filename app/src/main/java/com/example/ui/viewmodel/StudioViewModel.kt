package com.example.ui.viewmodel

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.ai.AiChatMessage
import com.example.ai.AiDocumentStudioService
import com.example.ai.AiPipelineStage
import com.example.ai.AiProcessingStatus
import com.example.ai.ChatAttachmentPdf
import com.example.ai.ChatAttachmentPhoto
import com.example.ai.GeneratedVisualAssetPreview
import com.example.data.local.AssetEntity
import com.example.data.local.ProjectEntity
import com.example.data.preferences.SettingsRepository
import com.example.data.repository.StudioRepository
import com.example.di.AppContainer
import com.example.model.AssetCategory
import com.example.model.DocumentMetadata
import com.example.model.ExportQuality
import com.example.model.ImageElement
import com.example.model.PageElement
import com.example.model.PdfPageSizeOption
import com.example.model.StarterTemplate
import com.example.model.StudioSettings
import com.example.model.TextElement
import com.example.model.TextFontStyle
import com.example.pdf.PdfEngine
import com.example.pdf.RenderedPage
import java.io.File
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class EditorUiState(
    val project: ProjectEntity? = null,
    val currentPageIndex: Int = 0,
    val pageCount: Int = 0,
    val renderedPage: RenderedPage? = null,
    val isRenderingPage: Boolean = false,
    val zoomScale: Float = 1f,
    val elements: List<PageElement> = emptyList(),
    val selectedElementId: String? = null,
    val canUndo: Boolean = false,
    val canRedo: Boolean = false,
    val isExporting: Boolean = false,
    val isSaving: Boolean = false,
    val lastExportedFile: File? = null,
    val pageThumbnails: Map<Int, Bitmap> = emptyMap()
)

data class UploadInspectionState(
    val isInspecting: Boolean = false,
    val inspectedProject: ProjectEntity? = null,
    val metadata: DocumentMetadata? = null,
    val previewBitmap: Bitmap? = null,
    val errorMessage: String? = null
)

sealed interface StudioEvent {
    data class ShowMessage(val message: String) : StudioEvent
    data class OpenEditor(val projectId: Long) : StudioEvent
    data class ExportReady(val file: File, val suggestedName: String) : StudioEvent
}

class StudioViewModel(
    application: Application,
    private val repository: StudioRepository,
    private val settingsRepository: SettingsRepository,
    private val aiService: AiDocumentStudioService
) : AndroidViewModel(application) {

    val projects: StateFlow<List<ProjectEntity>> = repository.projectsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val assets: StateFlow<List<AssetEntity>> = repository.assetsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val settings: StateFlow<StudioSettings> = settingsRepository.settingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = StudioSettings()
    )

    private val _editorState = MutableStateFlow(EditorUiState())
    val editorState: StateFlow<EditorUiState> = _editorState.asStateFlow()

    private val _uploadState = MutableStateFlow(UploadInspectionState())
    val uploadState: StateFlow<UploadInspectionState> = _uploadState.asStateFlow()

    private val _cacheSizeBytes = MutableStateFlow(0L)
    val cacheSizeBytes: StateFlow<Long> = _cacheSizeBytes.asStateFlow()

    private val _aiChatMessages = MutableStateFlow<List<AiChatMessage>>(emptyList())
    val aiChatMessages: StateFlow<List<AiChatMessage>> = _aiChatMessages.asStateFlow()

    private val _aiProcessingStatus = MutableStateFlow(AiProcessingStatus())
    val aiProcessingStatus: StateFlow<AiProcessingStatus> = _aiProcessingStatus.asStateFlow()

    private val _pendingChatPdf = MutableStateFlow<ChatAttachmentPdf?>(null)
    val pendingChatPdf: StateFlow<ChatAttachmentPdf?> = _pendingChatPdf.asStateFlow()

    private val _pendingChatPhotos = MutableStateFlow<List<ChatAttachmentPhoto>>(emptyList())
    val pendingChatPhotos: StateFlow<List<ChatAttachmentPhoto>> = _pendingChatPhotos.asStateFlow()

    private val _suggestedChatDraft = MutableStateFlow<String?>(null)
    val suggestedChatDraft: StateFlow<String?> = _suggestedChatDraft.asStateFlow()

    private var activeSessionPdf: ChatAttachmentPdf? = null

    private val _events = MutableSharedFlow<StudioEvent>()
    val events: SharedFlow<StudioEvent> = _events.asSharedFlow()

    private val undoStack = ArrayDeque<List<PageElement>>()
    private val redoStack = ArrayDeque<List<PageElement>>()
    private var gestureStartSnapshot: List<PageElement>? = null
    private var renderJob: Job? = null
    private var thumbJob: Job? = null

    init {
        viewModelScope.launch {
            repository.ensureBuiltInAssets()
            refreshCacheSize()
        }
    }

    fun refreshCacheSize() {
        _cacheSizeBytes.value = repository.getCacheSizeBytes()
    }

    fun clearCache() {
        viewModelScope.launch {
            val size = repository.clearCache()
            _cacheSizeBytes.value = size
            _events.emit(StudioEvent.ShowMessage("Cache sementara studio berhasil dibersihkan"))
        }
    }

    fun importPdf(uri: Uri, openImmediately: Boolean) {
        viewModelScope.launch {
            _uploadState.update { it.copy(isInspecting = true, errorMessage = null) }
            runCatching {
                val project = repository.importPdfFromUri(uri)
                val file = File(project.sourcePdfPath)
                val meta = PdfEngine.inspectPdf(file)
                val preview = PdfEngine.renderPage(file, 0, targetWidthPx = 720)?.bitmap
                Triple(project, meta, preview)
            }.onSuccess { (project, meta, preview) ->
                _uploadState.value = UploadInspectionState(
                    isInspecting = false,
                    inspectedProject = project,
                    metadata = meta,
                    previewBitmap = preview
                )
                if (openImmediately) {
                    loadProjectIntoEditor(project.id)
                    _events.emit(StudioEvent.OpenEditor(project.id))
                } else {
                    _events.emit(StudioEvent.ShowMessage("PDF diimpor: ${project.name}"))
                }
            }.onFailure { err ->
                _uploadState.update {
                    it.copy(
                        isInspecting = false,
                        errorMessage = err.message ?: "Gagal mengimpor file PDF."
                    )
                }
                _events.emit(StudioEvent.ShowMessage(err.message ?: "Gagal mengimpor PDF"))
            }
        }
    }

    fun createBlankProject(
        title: String,
        pageSize: PdfPageSizeOption,
        pageCount: Int,
        openImmediately: Boolean = true
    ) {
        viewModelScope.launch {
            runCatching {
                repository.createBlankProject(title, pageSize, pageCount)
            }.onSuccess { project ->
                if (openImmediately) {
                    loadProjectIntoEditor(project.id)
                    _events.emit(StudioEvent.OpenEditor(project.id))
                }
            }.onFailure { err ->
                _events.emit(StudioEvent.ShowMessage(err.message ?: "Gagal membuat PDF kosong"))
            }
        }
    }

    fun openStarterTemplate(template: StarterTemplate) {
        viewModelScope.launch {
            runCatching {
                repository.createTemplateProject(template)
            }.onSuccess { project ->
                loadProjectIntoEditor(project.id)
                _events.emit(StudioEvent.OpenEditor(project.id))
            }.onFailure { err ->
                _events.emit(StudioEvent.ShowMessage(err.message ?: "Gagal membuka template"))
            }
        }
    }

    fun loadProjectIntoEditor(projectId: Long) {
        viewModelScope.launch {
            val project = repository.getProject(projectId)
            if (project == null) {
                _events.emit(StudioEvent.ShowMessage("Proyek tidak ditemukan"))
                return@launch
            }
            val file = File(project.sourcePdfPath)
            if (!file.exists()) {
                _events.emit(StudioEvent.ShowMessage("File PDF asli tidak ditemukan"))
                return@launch
            }

            undoStack.clear()
            redoStack.clear()
            gestureStartSnapshot = null

            val decoded = repository.decodeElements(project.elementsJson)
            _editorState.value = EditorUiState(
                project = project,
                currentPageIndex = 0,
                pageCount = project.pageCount.coerceAtLeast(1),
                renderedPage = null,
                isRenderingPage = true,
                zoomScale = 1f,
                elements = decoded,
                selectedElementId = null,
                canUndo = false,
                canRedo = false,
                lastExportedFile = project.lastExportPath?.let { File(it) }?.takeIf { it.exists() }
            )
            renderCurrentPage(file, 0, targetWidthPx = 1200)
        }
    }

    fun ensureActiveProjectLoaded(projectId: Long?) {
        val currentId = _editorState.value.project?.id
        if (projectId != null && projectId > 0L && projectId != currentId) {
            loadProjectIntoEditor(projectId)
        } else if (projectId == null && currentId == null) {
            val latest = projects.value.firstOrNull()
            if (latest != null) {
                loadProjectIntoEditor(latest.id)
            }
        }
    }

    fun goToPage(pageIndex: Int) {
        val state = _editorState.value
        val project = state.project ?: return
        val clamped = pageIndex.coerceIn(0, (state.pageCount - 1).coerceAtLeast(0))
        if (clamped == state.currentPageIndex && state.renderedPage != null) return

        _editorState.update {
            it.copy(
                currentPageIndex = clamped,
                selectedElementId = null,
                isRenderingPage = true
            )
        }
        renderCurrentPage(File(project.sourcePdfPath), clamped, targetWidthPx = 1200)
    }

    fun ensureThumbnailsLoaded() {
        val state = _editorState.value
        val project = state.project ?: return
        if (project.pageCount <= 1 || state.pageThumbnails.isNotEmpty()) return
        preloadThumbnails(File(project.sourcePdfPath), project.pageCount)
    }

    fun setZoom(newZoom: Float) {
        val clamped = newZoom.coerceIn(0.5f, 4.0f)
        _editorState.update { it.copy(zoomScale = clamped) }
    }

    fun zoomIn() = setZoom(_editorState.value.zoomScale + 0.25f)
    fun zoomOut() = setZoom(_editorState.value.zoomScale - 0.25f)
    fun resetZoom() = setZoom(1f)

    private fun renderCurrentPage(file: File, pageIndex: Int, targetWidthPx: Int) {
        renderJob?.cancel()
        renderJob = viewModelScope.launch {
            val rendered = PdfEngine.renderPage(file, pageIndex, targetWidthPx)
            _editorState.update {
                if (it.currentPageIndex == pageIndex) {
                    it.copy(renderedPage = rendered, isRenderingPage = false)
                } else {
                    it
                }
            }
        }
    }

    private fun preloadThumbnails(file: File, pageCount: Int) {
        thumbJob?.cancel()
        thumbJob = viewModelScope.launch {
            val cap = pageCount.coerceAtMost(12)
            for (idx in 0 until cap) {
                val rendered = PdfEngine.renderPage(file, idx, targetWidthPx = 140)
                if (rendered != null) {
                    _editorState.update { state ->
                        state.copy(pageThumbnails = state.pageThumbnails + (idx to rendered.bitmap))
                    }
                }
            }
        }
    }

    fun selectElement(id: String?) {
        _editorState.update { it.copy(selectedElementId = id) }
    }

    fun beginTransformGesture() {
        if (gestureStartSnapshot == null) {
            gestureStartSnapshot = _editorState.value.elements
        }
    }

    fun updateElementTransformLive(
        elementId: String,
        centerX: Float? = null,
        centerY: Float? = null,
        widthNorm: Float? = null,
        heightNorm: Float? = null,
        rotationDeg: Float? = null,
        opacity: Float? = null
    ) {
        _editorState.update { state ->
            val metrics = state.renderedPage?.metrics
            val pageAspect = if (metrics != null && metrics.displayHeightPt > 0f) {
                metrics.displayWidthPt / metrics.displayHeightPt
            } else {
                0.707f
            }
            val updated = state.elements.map { el ->
                if (el.id == elementId) {
                    val nextCenterX = (centerX ?: el.centerX).coerceIn(0.02f, 0.98f)
                    val nextCenterY = (centerY ?: el.centerY).coerceIn(0.02f, 0.98f)
                    val nextW = (widthNorm ?: el.widthNorm).coerceIn(0.04f, 1.3f)
                    val nextH = if (el is ImageElement && el.aspectRatio > 0f) {
                        (nextW * pageAspect) / el.aspectRatio
                    } else {
                        (heightNorm ?: el.heightNorm).coerceIn(0.03f, 1.3f)
                    }
                    val nextRot = ((rotationDeg ?: el.rotationDeg) % 360f + 360f) % 360f
                    val nextOp = (opacity ?: el.opacity).coerceIn(0.1f, 1f)
                    el.withTransform(
                        centerX = nextCenterX,
                        centerY = nextCenterY,
                        widthNorm = nextW,
                        heightNorm = nextH,
                        rotationDeg = nextRot,
                        opacity = nextOp
                    )
                } else {
                    el
                }
            }
            state.copy(elements = updated)
        }
    }

    fun cycleElementOpacity(elementId: String) {
        val current = _editorState.value.elements.find { it.id == elementId } ?: return
        val nextOpacity = when {
            current.opacity > 0.92f -> 0.80f
            current.opacity > 0.70f -> 0.60f
            else -> 1.0f
        }
        val nextList = _editorState.value.elements.map { el ->
            if (el.id == elementId) el.withTransform(opacity = nextOpacity) else el
        }
        applyElementsMutation(nextElements = nextList, selectedId = elementId)
    }

    fun commitTransformGesture() {
        val snapshot = gestureStartSnapshot ?: return
        gestureStartSnapshot = null
        val current = _editorState.value.elements
        if (snapshot != current) {
            pushUndoSnapshot(snapshot)
            autoSaveIfEnabled()
        }
    }

    fun addImageFromUri(uri: Uri) {
        viewModelScope.launch {
            runCatching {
                repository.importImageAssetFromUri(uri, AssetCategory.IMAGE)
            }.onSuccess { asset ->
                addAssetToCurrentPage(asset)
                _events.emit(StudioEvent.ShowMessage("Menambahkan ${asset.name} ke halaman"))
            }.onFailure { err ->
                _events.emit(StudioEvent.ShowMessage(err.message ?: "Gagal mengimpor gambar"))
            }
        }
    }

    fun importAssetToLibrary(uri: Uri, category: AssetCategory) {
        viewModelScope.launch {
            runCatching {
                repository.importImageAssetFromUri(uri, category)
            }.onSuccess { asset ->
                _events.emit(StudioEvent.ShowMessage("'${asset.name}' disimpan ke Galeri Aset"))
            }.onFailure { err ->
                _events.emit(StudioEvent.ShowMessage(err.message ?: "Format gambar tidak didukung"))
            }
        }
    }

    fun saveSignatureToLibrary(bitmap: Bitmap, name: String, addToCurrentPage: Boolean) {
        viewModelScope.launch {
            runCatching {
                repository.saveSignatureBitmap(bitmap, name.ifBlank { "Tanda Tangan" })
            }.onSuccess { asset ->
                if (addToCurrentPage && _editorState.value.project != null) {
                    addAssetToCurrentPage(asset)
                }
                _events.emit(StudioEvent.ShowMessage("Tanda tangan disimpan ke Galeri Aset"))
            }.onFailure { err ->
                _events.emit(StudioEvent.ShowMessage(err.message ?: "Gagal menyimpan tanda tangan"))
            }
        }
    }

    fun addAssetToCurrentPage(asset: AssetEntity) {
        val state = _editorState.value
        val pageMetrics = state.renderedPage?.metrics
        val pageAspect = if (pageMetrics != null && pageMetrics.displayHeightPt > 0f) {
            pageMetrics.displayWidthPt / pageMetrics.displayHeightPt
        } else {
            0.707f
        }
        val imgAspect = (asset.widthPx.toFloat() / asset.heightPx.coerceAtLeast(1).toFloat())
            .coerceIn(0.2f, 5f)
        val initialW = when (asset.category) {
            AssetCategory.SIGNATURE.name -> 0.30f
            AssetCategory.STAMP.name -> 0.26f
            AssetCategory.LOGO.name -> 0.20f
            else -> 0.34f
        }
        val maxWForHeight = (0.70f * imgAspect) / pageAspect
        val widthNorm = minOf(initialW, maxWForHeight).coerceAtLeast(0.06f)
        // Keep exact aspect ratio without independent clamping so images never deform
        val heightNorm = (widthNorm * pageAspect) / imgAspect
        val nextZ = (state.elements.filter { it.pageIndex == state.currentPageIndex }
            .maxOfOrNull { it.zIndex } ?: -1) + 1

        val newElement = ImageElement(
            id = UUID.randomUUID().toString(),
            pageIndex = state.currentPageIndex,
            assetPath = asset.filePath,
            label = asset.name,
            aspectRatio = imgAspect,
            centerX = 0.5f,
            centerY = 0.5f,
            widthNorm = widthNorm,
            heightNorm = heightNorm,
            rotationDeg = 0f,
            opacity = 1f,
            zIndex = nextZ
        )
        applyElementsMutation(
            nextElements = state.elements + newElement,
            selectedId = newElement.id
        )
    }

    fun addTextElement(
        text: String,
        fontStyle: TextFontStyle,
        fontSizePt: Float,
        colorArgb: Long,
        isBold: Boolean,
        backgroundArgb: Long?
    ) {
        val state = _editorState.value
        val nextZ = (state.elements.filter { it.pageIndex == state.currentPageIndex }
            .maxOfOrNull { it.zIndex } ?: -1) + 1
        val lineCount = text.split("\n").size.coerceAtLeast(1)
        val heightNorm = (0.05f + lineCount * 0.03f).coerceIn(0.06f, 0.35f)

        val newElement = TextElement(
            id = UUID.randomUUID().toString(),
            pageIndex = state.currentPageIndex,
            text = text,
            fontStyle = fontStyle,
            fontSizePt = fontSizePt,
            colorArgb = colorArgb,
            isBold = isBold,
            backgroundArgb = backgroundArgb,
            centerX = 0.5f,
            centerY = 0.42f,
            widthNorm = 0.46f,
            heightNorm = heightNorm,
            rotationDeg = 0f,
            opacity = 1f,
            zIndex = nextZ
        )
        applyElementsMutation(
            nextElements = state.elements + newElement,
            selectedId = newElement.id
        )
    }

    fun updateTextElement(
        elementId: String,
        text: String,
        fontStyle: TextFontStyle,
        fontSizePt: Float,
        colorArgb: Long,
        isBold: Boolean,
        backgroundArgb: Long?
    ) {
        val current = _editorState.value.elements
        val next = current.map { el ->
            if (el is TextElement && el.id == elementId) {
                el.copy(
                    text = text,
                    fontStyle = fontStyle,
                    fontSizePt = fontSizePt,
                    colorArgb = colorArgb,
                    isBold = isBold,
                    backgroundArgb = backgroundArgb
                )
            } else {
                el
            }
        }
        applyElementsMutation(nextElements = next, selectedId = elementId)
    }

    fun deleteElement(elementId: String) {
        val current = _editorState.value.elements
        if (current.none { it.id == elementId }) return
        val next = current.filterNot { it.id == elementId }
        val nextSel = if (_editorState.value.selectedElementId == elementId) null else _editorState.value.selectedElementId
        applyElementsMutation(nextElements = next, selectedId = nextSel)
    }

    fun duplicateElement(elementId: String) {
        val state = _editorState.value
        val source = state.elements.find { it.id == elementId } ?: return
        val nextZ = (state.elements.filter { it.pageIndex == source.pageIndex }
            .maxOfOrNull { it.zIndex } ?: 0) + 1
        val copy = source
            .withIdAndPage(id = UUID.randomUUID().toString(), pageIndex = source.pageIndex)
            .withTransform(
                centerX = (source.centerX + 0.04f).coerceIn(0.08f, 0.92f),
                centerY = (source.centerY + 0.04f).coerceIn(0.08f, 0.92f),
                zIndex = nextZ
            )
        applyElementsMutation(nextElements = state.elements + copy, selectedId = copy.id)
    }

    fun bringForward(elementId: String) = reorderLayer(elementId, moveDelta = +1, toExtreme = false)
    fun sendBackward(elementId: String) = reorderLayer(elementId, moveDelta = -1, toExtreme = false)
    fun bringToFront(elementId: String) = reorderLayer(elementId, moveDelta = +1, toExtreme = true)
    fun sendToBack(elementId: String) = reorderLayer(elementId, moveDelta = -1, toExtreme = true)

    private fun reorderLayer(elementId: String, moveDelta: Int, toExtreme: Boolean) {
        val state = _editorState.value
        val target = state.elements.find { it.id == elementId } ?: return
        val pageElems = state.elements
            .filter { it.pageIndex == target.pageIndex }
            .sortedBy { it.zIndex }
            .toMutableList()
        val idx = pageElems.indexOfFirst { it.id == elementId }
        if (idx == -1) return

        val newIdx = when {
            toExtreme && moveDelta > 0 -> pageElems.lastIndex
            toExtreme && moveDelta < 0 -> 0
            else -> (idx + moveDelta).coerceIn(0, pageElems.lastIndex)
        }
        if (newIdx == idx) return

        val item = pageElems.removeAt(idx)
        pageElems.add(newIdx, item)
        val reassigned = pageElems.mapIndexed { z, el -> el.withTransform(zIndex = z) }.associateBy { it.id }
        val nextAll = state.elements.map { reassigned[it.id] ?: it }
        applyElementsMutation(nextElements = nextAll, selectedId = elementId)
    }

    fun undo() {
        val prev = undoStack.removeLastOrNull() ?: return
        redoStack.addLast(_editorState.value.elements)
        _editorState.update {
            val sel = it.selectedElementId?.takeIf { id -> prev.any { e -> e.id == id } }
            it.copy(
                elements = prev,
                selectedElementId = sel,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
        autoSaveIfEnabled()
    }

    fun redo() {
        val next = redoStack.removeLastOrNull() ?: return
        undoStack.addLast(_editorState.value.elements)
        _editorState.update {
            val sel = it.selectedElementId?.takeIf { id -> next.any { e -> e.id == id } }
            it.copy(
                elements = next,
                selectedElementId = sel,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
        autoSaveIfEnabled()
    }

    private fun applyElementsMutation(nextElements: List<PageElement>, selectedId: String?) {
        pushUndoSnapshot(_editorState.value.elements)
        _editorState.update {
            it.copy(
                elements = nextElements,
                selectedElementId = selectedId,
                canUndo = undoStack.isNotEmpty(),
                canRedo = redoStack.isNotEmpty()
            )
        }
        autoSaveIfEnabled()
    }

    private fun pushUndoSnapshot(snapshot: List<PageElement>) {
        if (undoStack.size >= 40) {
            undoStack.removeFirst()
        }
        undoStack.addLast(snapshot)
        redoStack.clear()
    }

    fun saveProjectNow(showToast: Boolean = true) {
        val projectId = _editorState.value.project?.id ?: return
        val elements = _editorState.value.elements
        viewModelScope.launch {
            _editorState.update { it.copy(isSaving = true) }
            repository.saveProjectElements(projectId, elements)
            val refreshed = repository.getProject(projectId)
            _editorState.update { it.copy(isSaving = false, project = refreshed ?: it.project) }
            if (showToast) {
                _events.emit(StudioEvent.ShowMessage("Proyek berhasil disimpan"))
            }
        }
    }

    private fun autoSaveIfEnabled() {
        if (settings.value.autoSaveEdits) {
            saveProjectNow(showToast = false)
        }
    }

    fun exportCurrentProject() {
        val state = _editorState.value
        val project = state.project ?: return
        if (state.isExporting) return

        viewModelScope.launch {
            _editorState.update { it.copy(isExporting = true) }
            runCatching {
                repository.exportProjectToInternalFile(
                    projectId = project.id,
                    elements = state.elements,
                    quality = settings.value.exportQuality
                )
            }.onSuccess { exportedFile ->
                val refreshed = repository.getProject(project.id)
                _editorState.update {
                    it.copy(
                        isExporting = false,
                        lastExportedFile = exportedFile,
                        project = refreshed ?: it.project
                    )
                }
                _events.emit(
                    StudioEvent.ExportReady(
                        file = exportedFile,
                        suggestedName = "${project.name}_diedit.pdf"
                    )
                )
            }.onFailure { err ->
                _editorState.update { it.copy(isExporting = false) }
                _events.emit(StudioEvent.ShowMessage("Ekspor gagal: ${err.message}"))
            }
        }
    }

    fun saveExportedFileToUri(sourceFile: File, destUri: Uri) {
        viewModelScope.launch {
            runCatching {
                repository.copyExportToUri(sourceFile, destUri)
            }.onSuccess {
                _events.emit(StudioEvent.ShowMessage("PDF hasil ekspor berhasil disimpan"))
            }.onFailure { err ->
                _events.emit(StudioEvent.ShowMessage("Tidak dapat menyimpan file: ${err.message}"))
            }
        }
    }

    fun renameProject(projectId: Long, newName: String) {
        viewModelScope.launch {
            repository.renameProject(projectId, newName)
            if (_editorState.value.project?.id == projectId) {
                val refreshed = repository.getProject(projectId)
                _editorState.update { it.copy(project = refreshed ?: it.project) }
            }
            _events.emit(StudioEvent.ShowMessage("Nama proyek diperbarui"))
        }
    }

    fun duplicateProject(projectId: Long) {
        viewModelScope.launch {
            val copy = repository.duplicateProject(projectId)
            if (copy != null) {
                _events.emit(StudioEvent.ShowMessage("Diduplikasi menjadi ${copy.name}"))
            }
        }
    }

    fun deleteProject(project: ProjectEntity) {
        viewModelScope.launch {
            repository.deleteProject(project)
            if (_editorState.value.project?.id == project.id) {
                _editorState.value = EditorUiState()
            }
            _events.emit(StudioEvent.ShowMessage("Proyek dihapus"))
        }
    }

    fun deleteAsset(asset: AssetEntity) {
        viewModelScope.launch {
            repository.deleteAsset(asset)
            _events.emit(StudioEvent.ShowMessage("Aset dihapus"))
        }
    }

    fun setShowGridGuides(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setShowGridGuides(enabled) }
    }

    fun setShowCoordinateHud(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setShowCoordinateHud(enabled) }
    }

    fun setDefaultPageSize(option: PdfPageSizeOption) {
        viewModelScope.launch { settingsRepository.setDefaultPageSize(option) }
    }

    fun setExportQuality(quality: ExportQuality) {
        viewModelScope.launch { settingsRepository.setExportQuality(quality) }
    }

    fun setAutoSaveEdits(enabled: Boolean) {
        viewModelScope.launch { settingsRepository.setAutoSaveEdits(enabled) }
    }

    fun attachPdfToChat(uri: Uri) {
        viewModelScope.launch {
            runCatching {
                repository.stageChatPdfAttachment(uri)
            }.onSuccess { pdf ->
                _pendingChatPdf.value = pdf
                activeSessionPdf = pdf
            }.onFailure { err ->
                _events.emit(StudioEvent.ShowMessage(err.message ?: "Gagal membaca file PDF"))
            }
        }
    }

    fun attachPhotoToChat(uri: Uri) {
        viewModelScope.launch {
            runCatching {
                repository.stageChatPhotoAttachment(uri)
            }.onSuccess { photo ->
                _pendingChatPhotos.update { (it + photo).takeLast(4) }
            }.onFailure { err ->
                _events.emit(StudioEvent.ShowMessage(err.message ?: "Gagal membaca foto referensi"))
            }
        }
    }

    fun removePendingChatPdf() {
        _pendingChatPdf.value = null
    }

    fun consumeSuggestedChatDraft() {
        _suggestedChatDraft.value = null
    }

    fun loadSimulationPdfIntoChat(prefillPrompt: Boolean = true) {
        if (_aiProcessingStatus.value.isProcessing) return
        viewModelScope.launch {
            runCatching {
                repository.stageBundledSimulationPdf()
            }.onSuccess { simPdf ->
                _pendingChatPdf.value = simPdf
                activeSessionPdf = simPdf
                if (prefillPrompt) {
                    _suggestedChatDraft.value =
                        "Ubah PO ini menjadi dari PT PELAYARAN NUSANTARA untuk PT MAJU BERSAMA, ganti nama penandatangan menjadi Budi Santoso, susun teks bersih dahulu lalu buatkan logo, stempel tinta, dan tanda tangannya."
                }
                _events.emit(StudioEvent.ShowMessage("PDF simulasi PT Bintang Bahari Maritim siap di chat"))
            }.onFailure { err ->
                _events.emit(StudioEvent.ShowMessage(err.message ?: "Gagal memuat PDF simulasi"))
            }
        }
    }

    fun openBundledSimulationInEditor() {
        viewModelScope.launch {
            runCatching {
                repository.importBundledSimulationProject()
            }.onSuccess { project ->
                loadProjectIntoEditor(project.id)
                _events.emit(StudioEvent.OpenEditor(project.id))
            }.onFailure { err ->
                _events.emit(StudioEvent.ShowMessage(err.message ?: "Gagal membuka PDF simulasi"))
            }
        }
    }

    fun removePendingChatPhoto(id: String) {
        _pendingChatPhotos.update { list -> list.filterNot { it.id == id } }
    }

    fun clearAiChatSession() {
        if (_aiProcessingStatus.value.isProcessing) return
        _aiChatMessages.value = emptyList()
        _pendingChatPdf.value = null
        _pendingChatPhotos.value = emptyList()
        activeSessionPdf = null
    }

    fun triggerExportDialogForFile(file: File, suggestedName: String) {
        viewModelScope.launch {
            if (!file.exists()) {
                _events.emit(StudioEvent.ShowMessage("File PDF tidak ditemukan"))
                return@launch
            }
            _events.emit(StudioEvent.ExportReady(file = file, suggestedName = suggestedName))
        }
    }

    fun sendAiChatPrompt(rawPrompt: String) {
        if (_aiProcessingStatus.value.isProcessing) return
        val trimmedPrompt = rawPrompt.trim()
        val attachedPdf = _pendingChatPdf.value
        val attachedPhotos = _pendingChatPhotos.value
        if (trimmedPrompt.isBlank() && attachedPdf == null && attachedPhotos.isEmpty()) return

        val effectivePdf = attachedPdf ?: activeSessionPdf
        val displayPrompt = trimmedPrompt.ifBlank {
            if (attachedPdf != null) {
                "Pelajari desain, font, tata letak, dan seluruh isi PDF ini, lalu buat ulang dokumen dengan teks yang rapi beserta logo, stempel, dan tanda tangan yang tajam."
            } else {
                "Proses foto referensi ini menjadi dokumen PDF rapi."
            }
        }

        val userMessage = AiChatMessage(
            id = UUID.randomUUID().toString(),
            isUser = true,
            text = displayPrompt,
            pdfName = attachedPdf?.fileName,
            pdfMeta = attachedPdf?.let { "${it.pageCount} halaman · ${it.dimensionsLabel}" },
            photoPaths = attachedPhotos.map { it.localFile.absolutePath }
        )

        val recentContext = _aiChatMessages.value.takeLast(4).joinToString("\n") { msg ->
            val role = if (msg.isUser) "User" else "GawiPro AI"
            "$role: ${msg.text}"
        }

        _aiChatMessages.update { it + userMessage }
        _pendingChatPdf.value = null
        _pendingChatPhotos.value = emptyList()

        viewModelScope.launch {
            _aiProcessingStatus.value = AiProcessingStatus(
                isProcessing = true,
                currentStage = AiPipelineStage.ANALYZING_PDF,
                stageDetail = if (effectivePdf != null) {
                    "Mempelajari desain, font, ukuran, tata letak & elemen pada ${effectivePdf.fileName}..."
                } else {
                    "Memahami instruksi dan merancang tata letak dokumen PDF..."
                },
                completedAssetPreviews = emptyList()
            )

            try {
                // Stage 1: Analyze document layout, fonts, sizes, visual assets
                val plan = aiService.analyzeAndPlanDocument(
                    userPrompt = displayPrompt,
                    attachedPdf = effectivePdf,
                    attachedPhotos = attachedPhotos,
                    recentConversationContext = recentContext
                )

                if (!plan.shouldBuildPdf) {
                    _aiChatMessages.update {
                        it + AiChatMessage(
                            id = UUID.randomUUID().toString(),
                            isUser = false,
                            text = plan.assistantReply.ifBlank {
                                "Silakan unggah file PDF atau foto referensi, lalu tulis perubahan yang Anda inginkan."
                            }
                        )
                    }
                    _aiProcessingStatus.value = AiProcessingStatus(isProcessing = false)
                    return@launch
                }

                // Stage 2: Build clean text & vector layout PDF FIRST (no blurry logos/stamps/signatures)
                _aiProcessingStatus.update {
                    it.copy(
                        currentStage = AiPipelineStage.BUILDING_CLEAN_TEXT_PDF,
                        stageDetail = "Menyusun seluruh teks, tabel & garis vektor bersih untuk '${plan.projectTitle}'..."
                    )
                }
                val baseTextPdf = repository.createAiTextBasePdf(plan)

                // Stage 3: Generate Logo, Ink Stamp, Signature ONE BY ONE & map exact coordinates
                val imageElements = mutableListOf<ImageElement>()
                val assetPreviews = mutableListOf<GeneratedVisualAssetPreview>()
                val assetErrors = mutableListOf<String>()
                val pageAspect = (plan.pageWidthPt / plan.pageHeightPt.coerceAtLeast(1f)).coerceIn(0.4f, 2.5f)
                var imageServiceBlockedReason: String? = null

                plan.visualAssets.forEachIndexed { index, spec ->
                    val assetTypeLabel = when (spec.assetType.uppercase()) {
                        "LOGO" -> "Logo"
                        "STAMP" -> "Stempel Tinta"
                        else -> "Tanda Tangan"
                    }
                    val blockedReason = imageServiceBlockedReason
                    if (blockedReason != null) {
                        assetErrors.add("$assetTypeLabel (${spec.label}): dilewati — $blockedReason")
                        return@forEachIndexed
                    }

                    _aiProcessingStatus.update {
                        it.copy(
                            currentStage = AiPipelineStage.GENERATING_ASSETS,
                            stageDetail = "Merancang grafis vektor AI $assetTypeLabel (${index + 1}/${plan.visualAssets.size}): ${spec.label}..."
                        )
                    }

                    try {
                        val generated = aiService.generateSingleVisualAsset(
                            spec = spec,
                            attachedPhotos = attachedPhotos
                        )
                        val savedAsset = repository.saveAiAssetBitmap(
                            bitmap = generated.bitmap,
                            name = spec.label,
                            category = generated.category
                        )
                        if (!generated.bitmap.isRecycled) {
                            generated.bitmap.recycle()
                        }

                        val imgAspect = (savedAsset.widthPx.toFloat() / savedAsset.heightPx.coerceAtLeast(1).toFloat())
                            .coerceIn(0.25f, 4.5f)
                        val maxWForHeight = (0.28f * imgAspect) / pageAspect
                        val wNorm = minOf(spec.widthNorm.coerceIn(0.08f, 0.42f), maxWForHeight).coerceAtLeast(0.06f)
                        val hNorm = (wNorm * pageAspect) / imgAspect

                        imageElements.add(
                            ImageElement(
                                id = UUID.randomUUID().toString(),
                                pageIndex = 0,
                                assetPath = savedAsset.filePath,
                                label = spec.label,
                                aspectRatio = imgAspect,
                                centerX = spec.centerX.coerceIn(0.08f, 0.92f),
                                centerY = spec.centerY.coerceIn(0.06f, 0.94f),
                                widthNorm = wNorm,
                                heightNorm = hNorm,
                                rotationDeg = spec.rotationDeg,
                                opacity = if (generated.category == AssetCategory.STAMP) 0.92f else 1f,
                                zIndex = index
                            )
                        )

                        val previewItem = GeneratedVisualAssetPreview(
                            assetType = spec.assetType,
                            label = spec.label,
                            imagePath = savedAsset.filePath
                        )
                        assetPreviews.add(previewItem)
                        _aiProcessingStatus.update {
                            it.copy(completedAssetPreviews = assetPreviews.toList())
                        }
                    } catch (e: TimeoutCancellationException) {
                        Log.e(TAG, "Visual asset generation timed out for ${spec.label}", e)
                        assetErrors.add("$assetTypeLabel (${spec.label}): batas waktu generasi vektor AI terlampaui.")
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        Log.e(TAG, "Visual asset generation failed for ${spec.label}", e)
                        val reason = e.localizedMessage ?: "Gagal merancang aset vektor."
                        assetErrors.add("$assetTypeLabel (${spec.label}): $reason")
                        val lower = reason.lowercase()
                        if ("403" in lower || "app check" in lower) {
                            imageServiceBlockedReason = "akses Firebase AI / App Check ditolak (403)"
                        }
                    }
                }

                // Stage 4: Merge clean text PDF + all generated visual assets into final PDF & save Project
                _aiProcessingStatus.update {
                    it.copy(
                        currentStage = AiPipelineStage.FINALIZING_PDF,
                        stageDetail = "Memasang seluruh aset ke PDF bersih & menyiapkan pratinjau..."
                    )
                }

                val (savedProject, finalPdfFile, thumbFile) = repository.finalizeAiReconstructedProject(
                    title = plan.projectTitle,
                    baseTextPdf = baseTextPdf,
                    imageElements = imageElements,
                    quality = settings.value.exportQuality
                )

                activeSessionPdf = ChatAttachmentPdf(
                    uri = Uri.fromFile(finalPdfFile),
                    fileName = "${savedProject.name}.pdf",
                    localFile = finalPdfFile,
                    pageCount = savedProject.pageCount,
                    dimensionsLabel = "${plan.pageWidthPt.toInt()}×${plan.pageHeightPt.toInt()} pt"
                )

                val finalReplyText = buildString {
                    append(
                        plan.assistantReply.ifBlank {
                            "Dokumen '${savedProject.name}' selesai direkonstruksi dengan teks bersih serta ${assetPreviews.size} aset visual tajam."
                        }
                    )
                    if (assetErrors.isNotEmpty()) {
                        append("\n\nCatatan: PDF teks bersih tetap berhasil dibuat dan bisa langsung dibuka di Editor atau diekspor, namun sebagian aset visual AI belum dapat digenerate (lihat detail kendala di bawah).")
                    }
                }

                _aiChatMessages.update {
                    it + AiChatMessage(
                        id = UUID.randomUUID().toString(),
                        isUser = false,
                        text = finalReplyText,
                        designAnalysis = plan.designAnalysis.takeIf { d -> d.isNotBlank() },
                        resultProjectId = savedProject.id,
                        resultPreviewPath = thumbFile?.absolutePath,
                        resultPdfFilePath = finalPdfFile.absolutePath,
                        generatedAssets = assetPreviews.toList(),
                        assetErrors = assetErrors.toList()
                    )
                }
                _aiProcessingStatus.value = AiProcessingStatus(
                    isProcessing = false,
                    currentStage = AiPipelineStage.COMPLETED
                )
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI document processing timed out", e)
                _aiProcessingStatus.value = AiProcessingStatus(isProcessing = false)
                _aiChatMessages.update {
                    it + AiChatMessage(
                        id = UUID.randomUUID().toString(),
                        isUser = false,
                        text = "Proses AI melebihi batas waktu koneksi. Silakan coba kirim ulang.",
                        isError = true
                    )
                }
            } catch (e: CancellationException) {
                _aiProcessingStatus.value = AiProcessingStatus(isProcessing = false)
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI document processing failed", e)
                _aiProcessingStatus.value = AiProcessingStatus(isProcessing = false)
                _aiChatMessages.update {
                    it + AiChatMessage(
                        id = UUID.randomUUID().toString(),
                        isUser = false,
                        text = e.localizedMessage ?: "Gagal memproses dokumen PDF dengan AI.",
                        isError = true
                    )
                }
            }
        }
    }

    companion object {
        private const val TAG = "StudioViewModel"

        fun factory(application: Application, container: AppContainer): ViewModelProvider.Factory =
            viewModelFactory {
                initializer {
                    StudioViewModel(
                        application = application,
                        repository = container.studioRepository,
                        settingsRepository = container.settingsRepository,
                        aiService = container.aiDocumentStudioService
                    )
                }
            }
    }
}
