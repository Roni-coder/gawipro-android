package com.example.ui

import android.app.Application
import android.content.Intent
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.SaveAlt
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.di.AppContainer
import com.example.model.AssetCategory
import com.example.ui.components.GawiProLoadingOverlay
import com.example.ui.components.GawiProSplashScreen
import com.example.ui.components.SignaturePadDialog
import com.example.ui.components.StudioCompactBottomBar
import com.example.ui.components.StudioSidebarContent
import com.example.ui.components.StudioTopAppBar
import com.example.ui.navigation.StudioRoute
import com.example.ui.screens.AssetLibraryScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.MyProjectsScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.UploadPdfScreen
import com.example.ui.screens.editor.EditorScreen
import com.example.ui.theme.BorderSubtle
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldAccent
import com.example.ui.theme.NavyAbyss
import com.example.ui.theme.NavyElevated
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.ui.viewmodel.StudioEvent
import com.example.ui.viewmodel.StudioViewModel
import java.io.File
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun BegawiStudioApp(
    appContainer: AppContainer
) {
    val context = LocalContext.current
    val application = context.applicationContext as Application
    val viewModel: StudioViewModel = viewModel(
        factory = StudioViewModel.factory(application, appContainer)
    )

    val projects by viewModel.projects.collectAsStateWithLifecycle()
    val assets by viewModel.assets.collectAsStateWithLifecycle()
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val editorState by viewModel.editorState.collectAsStateWithLifecycle()
    val uploadState by viewModel.uploadState.collectAsStateWithLifecycle()
    val cacheSizeBytes by viewModel.cacheSizeBytes.collectAsStateWithLifecycle()
    val aiChatMessages by viewModel.aiChatMessages.collectAsStateWithLifecycle()
    val aiProcessingStatus by viewModel.aiProcessingStatus.collectAsStateWithLifecycle()
    val pendingChatPdf by viewModel.pendingChatPdf.collectAsStateWithLifecycle()
    val pendingChatPhotos by viewModel.pendingChatPhotos.collectAsStateWithLifecycle()
    val suggestedChatDraft by viewModel.suggestedChatDraft.collectAsStateWithLifecycle()

    val navController = rememberNavController()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDest = navBackStackEntry?.destination
    val snackbarHostState = remember { SnackbarHostState() }
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()

    var showStartupSplash by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        delay(1100L)
        showStartupSplash = false
    }

    val currentRoute: StudioRoute = when {
        currentDest?.hasRoute<StudioRoute.UploadPdf>() == true -> StudioRoute.UploadPdf
        currentDest?.hasRoute<StudioRoute.Editor>() == true -> StudioRoute.Editor(editorState.project?.id)
        currentDest?.hasRoute<StudioRoute.AssetLibrary>() == true -> StudioRoute.AssetLibrary
        currentDest?.hasRoute<StudioRoute.MyProjects>() == true -> StudioRoute.MyProjects
        currentDest?.hasRoute<StudioRoute.Settings>() == true -> StudioRoute.Settings
        else -> StudioRoute.Dashboard
    }

    var openPdfImmediatelyAfterPick by remember { mutableStateOf(true) }
    var imagePickTargetCategory by remember { mutableStateOf<AssetCategory?>(null) }
    var showSignatureDialog by remember { mutableStateOf(false) }
    var signatureAddToPageDefault by remember { mutableStateOf(false) }
    var exportedFileReady by remember { mutableStateOf<Pair<File, String>?>(null) }

    val pdfPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importPdf(uri, openImmediately = openPdfImmediatelyAfterPick)
        }
    }

    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val cat = imagePickTargetCategory
            if (cat == null) {
                viewModel.addImageFromUri(uri)
            } else {
                viewModel.importAssetToLibrary(uri, cat)
            }
        }
    }

    val saveExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        val ready = exportedFileReady
        if (uri != null && ready != null) {
            viewModel.saveExportedFileToUri(ready.first, uri)
            exportedFileReady = null
        }
    }

    val chatPdfPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.attachPdfToChat(uri)
        }
    }

    val chatPhotoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.attachPhotoToChat(uri)
        }
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is StudioEvent.ShowMessage -> {
                    snackbarHostState.showSnackbar(event.message)
                }

                is StudioEvent.OpenEditor -> {
                    navController.navigate(StudioRoute.Editor(event.projectId)) {
                        launchSingleTop = true
                    }
                }

                is StudioEvent.ExportReady -> {
                    exportedFileReady = event.file to event.suggestedName
                }
            }
        }
    }

    val navigateToRoute: (StudioRoute) -> Unit = { target ->
        scope.launch { drawerState.close() }
        val alreadyOnSameEditor = target is StudioRoute.Editor &&
            currentRoute is StudioRoute.Editor &&
            (target.projectId == null || target.projectId == currentRoute.projectId)
        if (!alreadyOnSameEditor) {
            navController.navigate(target) {
                launchSingleTop = true
            }
        }
    }

    val launchPdfPicker: (Boolean) -> Unit = { openImmediately ->
        openPdfImmediatelyAfterPick = openImmediately
        pdfPickerLauncher.launch(arrayOf("application/pdf"))
    }

    val launchImagePickerForEditor: () -> Unit = {
        imagePickTargetCategory = null
        imagePickerLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
    }

    val launchImagePickerForLibrary: (AssetCategory) -> Unit = { category ->
        imagePickTargetCategory = category
        imagePickerLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
    }

    Box(modifier = Modifier.fillMaxSize()) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(NavyAbyss)
        ) {
            val isWideScreen = maxWidth >= 720.dp
            val isEditorScreen = currentRoute is StudioRoute.Editor

            val mainContent: @Composable () -> Unit = {
                Scaffold(
                    containerColor = NavyAbyss,
                    snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                    topBar = {
                        if (!isEditorScreen) {
                            val (title, subtitle) = when (currentRoute) {
                                is StudioRoute.Dashboard -> "GawiPro" to "Smart Document. Easy Editing."
                                is StudioRoute.UploadPdf -> "Unggah & Buat PDF" to "Kualitas vektor asli tetap terjaga"
                                is StudioRoute.AssetLibrary -> "Galeri Aset" to "Tanda tangan, stempel & logo"
                                is StudioRoute.MyProjects -> "Proyek Saya" to "${projects.size} dokumen tersimpan"
                                is StudioRoute.Settings -> "Pengaturan Studio" to "GawiPro – Intelligent PDF Studio"
                                else -> "GawiPro" to "Intelligent PDF Studio"
                            }
                            StudioTopAppBar(
                                title = title,
                                subtitle = subtitle,
                                showMenuButton = !isWideScreen,
                                onMenuClick = { scope.launch { drawerState.open() } }
                            )
                        }
                    },
                    bottomBar = {
                        if (!isWideScreen && !isEditorScreen) {
                            StudioCompactBottomBar(
                                currentRoute = currentRoute,
                                onSelectRoute = navigateToRoute
                            )
                        }
                    }
                ) { innerPadding ->
                    NavHost(
                        navController = navController,
                        startDestination = StudioRoute.Dashboard,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(
                                top = if (isEditorScreen) 0.dp else innerPadding.calculateTopPadding(),
                                bottom = if (isEditorScreen) 0.dp else innerPadding.calculateBottomPadding()
                            )
                    ) {
                        composable<StudioRoute.Dashboard> {
                            DashboardScreen(
                                messages = aiChatMessages,
                                processingStatus = aiProcessingStatus,
                                pendingPdf = pendingChatPdf,
                                pendingPhotos = pendingChatPhotos,
                                suggestedDraft = suggestedChatDraft,
                                onConsumeDraft = { viewModel.consumeSuggestedChatDraft() },
                                onLoadSimulationClick = { viewModel.loadSimulationPdfIntoChat(prefillPrompt = true) },
                                onAttachPdfClick = {
                                    chatPdfPickerLauncher.launch(arrayOf("application/pdf"))
                                },
                                onAttachPhotoClick = {
                                    chatPhotoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                onRemovePendingPdf = { viewModel.removePendingChatPdf() },
                                onRemovePendingPhoto = { id -> viewModel.removePendingChatPhoto(id) },
                                onSendPrompt = { text -> viewModel.sendAiChatPrompt(text) },
                                onClearChat = { viewModel.clearAiChatSession() },
                                onOpenProjectInEditor = { projectId ->
                                    viewModel.loadProjectIntoEditor(projectId)
                                    navigateToRoute(StudioRoute.Editor(projectId))
                                },
                                onExportGeneratedPdf = { file, suggested ->
                                    viewModel.triggerExportDialogForFile(file, suggested)
                                }
                            )
                        }

                        composable<StudioRoute.UploadPdf> {
                            UploadPdfScreen(
                                uploadState = uploadState,
                                defaultPageSize = settings.defaultPageSize,
                                onBrowsePdfAndInspect = { launchPdfPicker(false) },
                                onBrowsePdfAndOpenDirectly = { launchPdfPicker(true) },
                                onOpenInspectedInEditor = { projectId ->
                                    viewModel.loadProjectIntoEditor(projectId)
                                    navigateToRoute(StudioRoute.Editor(projectId))
                                },
                                onCreateBlankPdf = { title, size, pages ->
                                    viewModel.createBlankProject(title, size, pages)
                                },
                                onOpenStarterTemplate = { template ->
                                    viewModel.openStarterTemplate(template)
                                },
                                onOpenSimulationPdf = {
                                    viewModel.openBundledSimulationInEditor()
                                }
                            )
                        }

                        composable<StudioRoute.Editor> { backStackEntry ->
                            val route = backStackEntry.toRoute<StudioRoute.Editor>()
                            LaunchedEffect(route.projectId) {
                                viewModel.ensureActiveProjectLoaded(route.projectId)
                            }
                            EditorScreen(
                                state = editorState,
                                assets = assets,
                                settings = settings,
                                showSidebarMenuButton = !isWideScreen,
                                onMenuOrBackClick = {
                                    if (!isWideScreen) {
                                        scope.launch { drawerState.open() }
                                    } else {
                                        navController.popBackStack()
                                    }
                                },
                                onUploadPdfClick = { launchPdfPicker(true) },
                                onPickImageClick = launchImagePickerForEditor,
                                onOpenSignaturePad = {
                                    signatureAddToPageDefault = true
                                    showSignatureDialog = true
                                },
                                onInsertAsset = { asset -> viewModel.addAssetToCurrentPage(asset) },
                                onAddText = { txt, font, size, color, bold, bg ->
                                    viewModel.addTextElement(txt, font, size, color, bold, bg)
                                },
                                onUpdateText = { id, txt, font, size, color, bold, bg ->
                                    viewModel.updateTextElement(id, txt, font, size, color, bold, bg)
                                },
                                onGoToPage = { idx -> viewModel.goToPage(idx) },
                                onLoadThumbnails = { viewModel.ensureThumbnailsLoaded() },
                                onZoomIn = { viewModel.zoomIn() },
                                onZoomOut = { viewModel.zoomOut() },
                                onResetZoom = { viewModel.resetZoom() },
                                onSetZoom = { z -> viewModel.setZoom(z) },
                                onSelectElement = { id -> viewModel.selectElement(id) },
                                onBeginTransformGesture = { viewModel.beginTransformGesture() },
                                onUpdateTransformLive = { id, cx, cy, w, h, rot ->
                                    viewModel.updateElementTransformLive(id, cx, cy, w, h, rot)
                                },
                                onCommitTransformGesture = { viewModel.commitTransformGesture() },
                                onCycleOpacity = { id -> viewModel.cycleElementOpacity(id) },
                                onUndo = { viewModel.undo() },
                                onRedo = { viewModel.redo() },
                                onDuplicateElement = { id -> viewModel.duplicateElement(id) },
                                onDeleteElement = { id -> viewModel.deleteElement(id) },
                                onBringForward = { id -> viewModel.bringForward(id) },
                                onSendBackward = { id -> viewModel.sendBackward(id) },
                                onBringToFront = { id -> viewModel.bringToFront(id) },
                                onSendToBack = { id -> viewModel.sendToBack(id) },
                                onSaveNow = { viewModel.saveProjectNow() },
                                onExportPdf = { viewModel.exportCurrentProject() }
                            )
                        }

                        composable<StudioRoute.AssetLibrary> {
                            AssetLibraryScreen(
                                assets = assets,
                                hasActiveProject = editorState.project != null,
                                onUploadImageAsset = launchImagePickerForLibrary,
                                onOpenSignaturePad = {
                                    signatureAddToPageDefault = false
                                    showSignatureDialog = true
                                },
                                onUseAssetInEditor = { asset ->
                                    if (editorState.project != null) {
                                        viewModel.addAssetToCurrentPage(asset)
                                        navigateToRoute(StudioRoute.Editor(editorState.project?.id))
                                    } else {
                                        val latest = projects.firstOrNull()
                                        if (latest != null) {
                                            viewModel.loadProjectIntoEditor(latest.id)
                                            scope.launch {
                                                snackbarHostState.showSnackbar("Pilih '${asset.name}' dari menu Stempel di dalam Editor")
                                            }
                                            navigateToRoute(StudioRoute.Editor(latest.id))
                                        } else {
                                            scope.launch {
                                                snackbarHostState.showSnackbar("Unggah atau buat PDF terlebih dahulu untuk menempel aset ini")
                                            }
                                            navigateToRoute(StudioRoute.UploadPdf)
                                        }
                                    }
                                },
                                onDeleteAsset = { asset -> viewModel.deleteAsset(asset) }
                            )
                        }

                        composable<StudioRoute.MyProjects> {
                            MyProjectsScreen(
                                projects = projects,
                                onOpenProject = { projectId ->
                                    viewModel.loadProjectIntoEditor(projectId)
                                    navigateToRoute(StudioRoute.Editor(projectId))
                                },
                                onRenameProject = { id, newName -> viewModel.renameProject(id, newName) },
                                onDuplicateProject = { id -> viewModel.duplicateProject(id) },
                                onDeleteProject = { project -> viewModel.deleteProject(project) },
                                onUploadNewPdf = { launchPdfPicker(true) }
                            )
                        }

                        composable<StudioRoute.Settings> {
                            LaunchedEffect(Unit) { viewModel.refreshCacheSize() }
                            SettingsScreen(
                                settings = settings,
                                cacheSizeBytes = cacheSizeBytes,
                                onToggleGridGuides = { viewModel.setShowGridGuides(it) },
                                onToggleCoordinateHud = { viewModel.setShowCoordinateHud(it) },
                                onToggleAutoSave = { viewModel.setAutoSaveEdits(it) },
                                onSelectExportQuality = { viewModel.setExportQuality(it) },
                                onSelectDefaultPageSize = { viewModel.setDefaultPageSize(it) },
                                onClearCache = { viewModel.clearCache() }
                            )
                        }
                    }
                }
            }

            if (isWideScreen) {
                Row(modifier = Modifier.fillMaxSize()) {
                    StudioSidebarContent(
                        currentRoute = currentRoute,
                        activeProjectName = editorState.project?.name,
                        onSelectRoute = navigateToRoute,
                        modifier = Modifier.fillMaxHeight()
                    )
                    VerticalDivider(color = BorderSubtle)
                    Box(modifier = Modifier.weight(1f)) {
                        mainContent()
                    }
                }
            } else {
                ModalNavigationDrawer(
                    drawerState = drawerState,
                    gesturesEnabled = !isEditorScreen,
                    drawerContent = {
                        ModalDrawerSheet(
                            drawerContainerColor = NavyPrimary,
                            drawerContentColor = TextPrimary
                        ) {
                            StudioSidebarContent(
                                currentRoute = currentRoute,
                                activeProjectName = editorState.project?.name,
                                onSelectRoute = navigateToRoute
                            )
                        }
                    }
                ) {
                    mainContent()
                }
            }
        }

        // Banjar-language animated loading overlay when importing or exporting PDF
        GawiProLoadingOverlay(
            visible = uploadState.isInspecting || editorState.isExporting
        )

        // Animated Startup Splash with moving GawiPro logo & Banjar wait text
        AnimatedVisibility(
            visible = showStartupSplash,
            enter = fadeIn(),
            exit = fadeOut()
        ) {
            GawiProSplashScreen()
        }
    }

    if (showSignatureDialog) {
        SignaturePadDialog(
            showAddToPageOption = editorState.project != null,
            onDismiss = { showSignatureDialog = false },
            onSaveSignature = { bitmap, name, addToPage ->
                viewModel.saveSignatureToLibrary(
                    bitmap = bitmap,
                    name = name,
                    addToCurrentPage = addToPage || signatureAddToPageDefault
                )
                showSignatureDialog = false
            }
        )
    }

    exportedFileReady?.let { (file, suggestedName) ->
        val sizeStr = Formatter.formatShortFileSize(context, file.length())
        AlertDialog(
            onDismissRequest = { exportedFileReady = null },
            containerColor = NavyElevated,
            shape = RoundedCornerShape(20.dp),
            icon = {
                Icon(
                    imageVector = Icons.Outlined.CheckCircle,
                    contentDescription = null,
                    tint = EmeraldAccent,
                    modifier = Modifier.size(34.dp)
                )
            },
            title = {
                Text(
                    text = "PDF Siap Diekspor",
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Dokumen baru sudah tuntung diolah dengan halaman vektor asli tetap terjaga ($sizeStr).",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Button(
                        onClick = { saveExportLauncher.launch(suggestedName) },
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricBlue),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("export_save_device_button")
                    ) {
                        Icon(Icons.Outlined.SaveAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Simpan PDF ke Perangkat")
                    }
                    OutlinedButton(
                        onClick = {
                            val uri = FileProvider.getUriForFile(
                                context,
                                "${context.packageName}.fileprovider",
                                file
                            )
                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "application/pdf"
                                putExtra(Intent.EXTRA_STREAM, uri)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            context.startActivity(Intent.createChooser(shareIntent, "Bagikan PDF Hasil Edit"))
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("export_share_button")
                    ) {
                        Icon(Icons.Outlined.Share, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Bagikan PDF", color = TextPrimary)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { exportedFileReady = null }) {
                    Text("Selesai", color = ElectricCyan)
                }
            }
        )
    }
}
