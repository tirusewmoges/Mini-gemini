package com.example.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Share
import com.example.ui.theme.AppIcons
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.PendingAssistLaunch
import com.example.R
import com.example.assist.AssistRoleHelper
import com.example.auth.signOut
import com.example.data.AccentStyle
import com.example.data.AiMode
import com.example.data.ChatMessage
import com.example.data.ChatPdfExporter
import com.example.data.MediaStorageHelper
import com.example.data.ThemePreference
import com.example.data.UiScale
import com.example.ui.theme.LocalUiScale
import com.example.ui.theme.colorSchemeFor
import com.google.firebase.auth.FirebaseUser
import java.io.File
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    viewModel: ChatViewModel,
    currentUser: FirebaseUser?,
    pendingAssistLaunch: PendingAssistLaunch? = null,
    onConsumeAssistLaunch: () -> Unit = {},
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val conversationsState by viewModel.conversationsState.collectAsStateWithLifecycle()
    val cloudFilesState by viewModel.cloudFilesState.collectAsStateWithLifecycle()
    val messagesState by viewModel.messagesState.collectAsStateWithLifecycle()
    val activeConversationId by viewModel.activeConversationId.collectAsStateWithLifecycle()
    val composerState by viewModel.composerState.collectAsStateWithLifecycle()
    val settings by viewModel.settingsState.collectAsStateWithLifecycle()

    var promptDraft by remember { mutableStateOf("") }
    var showAccountDialog by remember { mutableStateOf(false) }
    var showCloudFilesSheet by remember { mutableStateOf(false) }
    var showPromptToolkit by remember { mutableStateOf(false) }
    var showAiOptionsSheet by remember { mutableStateOf(false) }
    var showAppCheckSheet by remember { mutableStateOf(false) }
    var showAppUpdateSheet by remember { mutableStateOf(false) }
    var showExportDialog by remember { mutableStateOf(false) }
    var isExportingPdf by remember { mutableStateOf(false) }

    val snackbarHostState = remember { SnackbarHostState() }
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)

    var pendingBitmapToSave by remember { mutableStateOf<Bitmap?>(null) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    var pendingCameraFile by remember { mutableStateOf<File?>(null) }

    LaunchedEffect(viewModel) {
        viewModel.transcribedVoiceEvents.collect { spoken ->
            promptDraft = if (promptDraft.isBlank()) spoken else "$promptDraft $spoken"
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.enhancedPromptEvents.collect { upgraded ->
            promptDraft = upgraded
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.statusMessages.collect { status ->
            snackbarHostState.showSnackbar(status)
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.attachImageFromUri(uri)
        }
    }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.attachFileFromUri(uri)
        }
    }

    val cloudPhotoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.uploadImageUriToCloud(uri)
        }
    }

    val cloudFilePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.uploadFileUriToCloud(uri)
        }
    }

    val saveImageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("image/png")
    ) { uri ->
        val bmp = pendingBitmapToSave
        pendingBitmapToSave = null
        if (uri != null && bmp != null) {
            scope.launch {
                val ok = withContext(Dispatchers.IO) {
                    MediaStorageHelper.writeBitmapToUri(context, uri, bmp)
                }
                snackbarHostState.showSnackbar(
                    if (ok) "Picture saved." else "Could not save picture."
                )
            }
        }
    }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val capturedUri = pendingCameraUri
        val capturedFile = pendingCameraFile
        pendingCameraUri = null
        pendingCameraFile = null
        if (success && capturedUri != null) {
            viewModel.attachImageFromUri(capturedUri)
        } else {
            capturedFile?.delete()
        }
    }

    val startCameraCaptureInternal: () -> Unit = {
        val pair = MediaStorageHelper.createCameraCaptureUri(context)
        if (pair != null) {
            pendingCameraUri = pair.first
            pendingCameraFile = pair.second
            takePictureLauncher.launch(pair.first)
        } else {
            scope.launch {
                snackbarHostState.showSnackbar("Could not prepare camera capture.")
            }
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            startCameraCaptureInternal()
        } else {
            scope.launch {
                snackbarHostState.showSnackbar("Camera permission is needed to take a photo.")
            }
        }
    }

    val launchCameraCapture: () -> Unit = {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.CAMERA
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            startCameraCaptureInternal()
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.startVoiceRecording()
        } else {
            scope.launch {
                snackbarHostState.showSnackbar("Microphone permission is needed for in-app voice input.")
            }
        }
    }

    val launchInAppVoiceInput: () -> Unit = {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            viewModel.startVoiceRecording()
        } else {
            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    LaunchedEffect(pendingAssistLaunch?.nonce) {
        val launch = pendingAssistLaunch ?: return@LaunchedEffect
        if (!launch.openConversationId.isNullOrBlank()) {
            viewModel.openConversationById(launch.openConversationId)
        }
        if (launch.openCloudFiles) {
            showCloudFilesSheet = true
        }
        if (launch.requestMicPermission) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        }
        onConsumeAssistLaunch()
    }

    val shareText: (String) -> Unit = { text ->
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(sendIntent, "Share Gemini response"))
    }

    val shareImage: (Bitmap) -> Unit = { bitmap ->
        scope.launch {
            val uri = withContext(Dispatchers.IO) {
                MediaStorageHelper.createShareImageUri(context, bitmap)
            }
            if (uri != null) {
                val shareIntent = Intent(Intent.ACTION_SEND).apply {
                    type = "image/png"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(shareIntent, "Share generated picture"))
            } else {
                snackbarHostState.showSnackbar("Unable to prepare picture for sharing.")
            }
        }
    }

    val saveImage: (Bitmap) -> Unit = { bitmap ->
        pendingBitmapToSave = bitmap
        saveImageLauncher.launch("mini_gemini_${System.currentTimeMillis()}.png")
    }

    val performSignOut: () -> Unit = {
        viewModel.stopSpeakingAi()
        signOut(credentialManager = CredentialManager.create(context), scope = scope)
    }

    val currentMessages = (messagesState as? UiState.Success)?.data.orEmpty()
    val activeTitle = (conversationsState as? UiState.Success)?.data
        ?.firstOrNull { it.id == activeConversationId }
        ?.title
        .orEmpty()

    val savePdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null && currentMessages.isNotEmpty()) {
            scope.launch {
                isExportingPdf = true
                try {
                    val bitmaps = viewModel.resolveBitmapsForExport(currentMessages)
                    val result = withContext(Dispatchers.IO) {
                        ChatPdfExporter.exportToUri(
                            context = context,
                            destinationUri = uri,
                            conversationTitle = activeTitle,
                            messages = currentMessages,
                            bitmapsByMessageId = bitmaps
                        )
                    }
                    result.onSuccess {
                        val picNote = if (bitmaps.isNotEmpty()) " (${bitmaps.size} picture(s) embedded)" else ""
                        snackbarHostState.showSnackbar("PDF saved$picNote.")
                    }.onFailure { err ->
                        snackbarHostState.showSnackbar(err.localizedMessage ?: "Failed to export PDF.")
                    }
                } finally {
                    isExportingPdf = false
                }
            }
        }
    }

    val saveActiveChatPdf: () -> Unit = {
        if (currentMessages.isNotEmpty()) {
            val safeSlug = activeTitle
                .replace(Regex("[^A-Za-z0-9_-]+"), "_")
                .trim('_')
                .take(28)
                .ifBlank { "mini_gemini_chat" }
            savePdfLauncher.launch("${safeSlug}_${System.currentTimeMillis()}.pdf")
        }
    }

    val shareActiveChatPdf: () -> Unit = {
        if (currentMessages.isNotEmpty()) {
            scope.launch {
                isExportingPdf = true
                try {
                    val bitmaps = viewModel.resolveBitmapsForExport(currentMessages)
                    val result = withContext(Dispatchers.IO) {
                        ChatPdfExporter.createSharePdfUri(
                            context = context,
                            conversationTitle = activeTitle,
                            messages = currentMessages,
                            bitmapsByMessageId = bitmaps
                        )
                    }
                    result.onSuccess { pdfUri ->
                        val sendIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "application/pdf"
                            putExtra(Intent.EXTRA_SUBJECT, activeTitle.ifBlank { "Mini Gemini Chat" })
                            putExtra(Intent.EXTRA_STREAM, pdfUri)
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        context.startActivity(Intent.createChooser(sendIntent, "Share chat PDF"))
                    }.onFailure { err ->
                        snackbarHostState.showSnackbar(err.localizedMessage ?: "Failed to create PDF.")
                    }
                } finally {
                    isExportingPdf = false
                }
            }
        }
    }

    val shareActiveChatMarkdown: () -> Unit = {
        if (currentMessages.isNotEmpty()) {
            val markdown = viewModel.buildConversationExportMarkdown(activeTitle, currentMessages)
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, activeTitle.ifBlank { "Mini Gemini Chat" })
                putExtra(Intent.EXTRA_TEXT, markdown)
            }
            context.startActivity(Intent.createChooser(sendIntent, "Export conversation"))
        }
    }

    val openExportOptions: () -> Unit = {
        if (currentMessages.isNotEmpty()) {
            showExportDialog = true
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val isExpandedLayout = maxWidth >= 840.dp

        if (isExpandedLayout) {
            Row(modifier = Modifier.fillMaxSize()) {
                Surface(
                    modifier = Modifier
                        .width(300.dp)
                        .fillMaxHeight(),
                    color = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                    tonalElevation = 1.dp
                ) {
                    ConversationSidebarContent(
                        conversationsState = conversationsState,
                        activeConversationId = activeConversationId,
                        searchQuery = composerState.searchQuery,
                        currentUser = currentUser,
                        onSearchQueryChange = viewModel::updateSearchQuery,
                        onNewChat = { viewModel.startNewChat() },
                        onSelectConversation = { viewModel.selectConversation(it) },
                        onRenameConversation = { conv, title ->
                            viewModel.renameConversation(conv.id, title)
                        },
                        onTogglePin = viewModel::togglePinConversation,
                        onDeleteConversation = { viewModel.deleteConversation(it.id) },
                        onOpenSettings = onOpenSettings,
                        onSignOutClick = { showAccountDialog = true }
                    )
                }
                VerticalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                ChatMainPane(
                    showMenuButton = false,
                    onOpenMenu = {},
                    onOpenSettings = onOpenSettings,
                    onOpenAppCheckSetup = { showAppCheckSheet = true },
                    onOpenAppUpdater = { showAppUpdateSheet = true },
                    onOpenCloudFiles = { showCloudFilesSheet = true },
                    currentUser = currentUser,
                    currentTheme = settings.theme,
                    currentUiScale = settings.uiScale,
                    currentAccentStyle = settings.accentStyle,
                    activePersonaLabel = settings.persona.label,
                    showMessageStats = settings.showMessageStats,
                    onSelectUiScale = viewModel::setUiScale,
                    onSelectAccentStyle = viewModel::setAccentStyle,
                    onOpenPromptToolkit = { showPromptToolkit = true },
                    onOpenAiOptions = { showAiOptionsSheet = true },
                    canExportChat = currentMessages.isNotEmpty(),
                    onExportChat = openExportOptions,
                    onExportChatPdf = saveActiveChatPdf,
                    messagesState = messagesState,
                    composerState = composerState,
                    promptDraft = promptDraft,
                    onPromptChange = { promptDraft = it },
                    onSendPrompt = { text ->
                        viewModel.sendMessage(text)
                        promptDraft = ""
                    },
                    onEnhancePrompt = { viewModel.enhanceDraftPrompt(promptDraft) },
                    onStopGenerating = viewModel::stopGenerating,
                    onPickImage = {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    onCapturePhoto = launchCameraCapture,
                    onPickFile = {
                        filePickerLauncher.launch(
                            arrayOf(
                                "application/pdf",
                                "text/*",
                                "application/json",
                                "application/xml",
                                "audio/*",
                                "image/*"
                            )
                        )
                    },
                    onStartVoiceRecording = launchInAppVoiceInput,
                    onCancelVoiceRecording = viewModel::cancelVoiceRecording,
                    onTranscribeVoiceRecording = viewModel::stopAndTranscribeVoice,
                    onSendVoiceRecording = {
                        viewModel.stopAndSendVoiceMessage(promptDraft)
                        promptDraft = ""
                    },
                    onClearImage = viewModel::clearAttachedImage,
                    onClearFile = viewModel::clearAttachedFile,
                    onSelectMode = viewModel::setMode,
                    onNewChat = viewModel::startNewChat,
                    onRegenerate = viewModel::regenerateLastResponse,
                    onTransformReply = viewModel::transformReply,
                    onReusePrompt = { text -> promptDraft = text },
                    onSpeakMessage = viewModel::speakMessageWithAi,
                    onShareMessage = shareText,
                    onSaveImage = saveImage,
                    onShareImage = shareImage,
                    onSaveImageToCloud = { bmp ->
                        viewModel.saveBitmapToCloud(bmp, "gemini_art_${System.currentTimeMillis()}.jpg")
                    },
                    onSaveNoteToCloud = { text ->
                        val title = activeTitle.ifBlank { "gemini_note" }.take(60) + ".md"
                        viewModel.saveMessageNoteToCloud(title, text)
                    },
                    onDismissError = viewModel::dismissAiError,
                    onAccountClick = { showAccountDialog = true },
                    snackbarHostState = snackbarHostState,
                    onShowMessage = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
                    modifier = Modifier.weight(1f)
                )
            }
        } else {
            ModalNavigationDrawer(
                drawerState = drawerState,
                drawerContent = {
                    ModalDrawerSheet(
                        modifier = Modifier.width(308.dp),
                        drawerContainerColor = MaterialTheme.colorScheme.surface,
                        drawerContentColor = MaterialTheme.colorScheme.onSurface
                    ) {
                        ConversationSidebarContent(
                            conversationsState = conversationsState,
                            activeConversationId = activeConversationId,
                            searchQuery = composerState.searchQuery,
                            currentUser = currentUser,
                            onSearchQueryChange = viewModel::updateSearchQuery,
                            onNewChat = {
                                viewModel.startNewChat()
                                scope.launch { drawerState.close() }
                            },
                            onSelectConversation = { conv ->
                                viewModel.selectConversation(conv)
                                scope.launch { drawerState.close() }
                            },
                            onRenameConversation = { conv, title ->
                                viewModel.renameConversation(conv.id, title)
                            },
                            onTogglePin = viewModel::togglePinConversation,
                            onDeleteConversation = { viewModel.deleteConversation(it.id) },
                            onOpenSettings = {
                                scope.launch { drawerState.close() }
                                onOpenSettings()
                            },
                            onSignOutClick = {
                                scope.launch { drawerState.close() }
                                showAccountDialog = true
                            }
                        )
                    }
                }
            ) {
                ChatMainPane(
                    showMenuButton = true,
                    onOpenMenu = { scope.launch { drawerState.open() } },
                    onOpenSettings = onOpenSettings,
                    onOpenAppCheckSetup = { showAppCheckSheet = true },
                    onOpenAppUpdater = { showAppUpdateSheet = true },
                    onOpenCloudFiles = { showCloudFilesSheet = true },
                    currentUser = currentUser,
                    currentTheme = settings.theme,
                    currentUiScale = settings.uiScale,
                    currentAccentStyle = settings.accentStyle,
                    activePersonaLabel = settings.persona.label,
                    showMessageStats = settings.showMessageStats,
                    onSelectUiScale = viewModel::setUiScale,
                    onSelectAccentStyle = viewModel::setAccentStyle,
                    onOpenPromptToolkit = { showPromptToolkit = true },
                    onOpenAiOptions = { showAiOptionsSheet = true },
                    canExportChat = currentMessages.isNotEmpty(),
                    onExportChat = openExportOptions,
                    onExportChatPdf = saveActiveChatPdf,
                    messagesState = messagesState,
                    composerState = composerState,
                    promptDraft = promptDraft,
                    onPromptChange = { promptDraft = it },
                    onSendPrompt = { text ->
                        viewModel.sendMessage(text)
                        promptDraft = ""
                    },
                    onEnhancePrompt = { viewModel.enhanceDraftPrompt(promptDraft) },
                    onStopGenerating = viewModel::stopGenerating,
                    onPickImage = {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    onCapturePhoto = launchCameraCapture,
                    onPickFile = {
                        filePickerLauncher.launch(
                            arrayOf(
                                "application/pdf",
                                "text/*",
                                "application/json",
                                "application/xml",
                                "audio/*",
                                "image/*"
                            )
                        )
                    },
                    onStartVoiceRecording = launchInAppVoiceInput,
                    onCancelVoiceRecording = viewModel::cancelVoiceRecording,
                    onTranscribeVoiceRecording = viewModel::stopAndTranscribeVoice,
                    onSendVoiceRecording = {
                        viewModel.stopAndSendVoiceMessage(promptDraft)
                        promptDraft = ""
                    },
                    onClearImage = viewModel::clearAttachedImage,
                    onClearFile = viewModel::clearAttachedFile,
                    onSelectMode = viewModel::setMode,
                    onNewChat = viewModel::startNewChat,
                    onRegenerate = viewModel::regenerateLastResponse,
                    onTransformReply = viewModel::transformReply,
                    onReusePrompt = { text -> promptDraft = text },
                    onSpeakMessage = viewModel::speakMessageWithAi,
                    onShareMessage = shareText,
                    onSaveImage = saveImage,
                    onShareImage = shareImage,
                    onSaveImageToCloud = { bmp ->
                        viewModel.saveBitmapToCloud(bmp, "gemini_art_${System.currentTimeMillis()}.jpg")
                    },
                    onSaveNoteToCloud = { text ->
                        val title = activeTitle.ifBlank { "gemini_note" }.take(60) + ".md"
                        viewModel.saveMessageNoteToCloud(title, text)
                    },
                    onDismissError = viewModel::dismissAiError,
                    onAccountClick = { showAccountDialog = true },
                    snackbarHostState = snackbarHostState,
                    onShowMessage = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }

    if (showCloudFilesSheet) {
        CloudFilesSheet(
            cloudFilesState = cloudFilesState,
            isUploading = composerState.isUploadingCloudFile,
            onDismiss = { showCloudFilesSheet = false },
            onUploadImageToCloud = {
                cloudPhotoPickerLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                )
            },
            onUploadDocumentToCloud = {
                cloudFilePickerLauncher.launch(
                    arrayOf(
                        "application/pdf",
                        "text/*",
                        "application/json",
                        "application/xml",
                        "image/*"
                    )
                )
            },
            onAttachCloudFile = { file ->
                viewModel.attachCloudFileToComposer(file, autoAnalyze = false)
                showCloudFilesSheet = false
            },
            onAnalyzeCloudFile = { file ->
                viewModel.attachCloudFileToComposer(file, autoAnalyze = true)
                showCloudFilesSheet = false
            },
            onTogglePin = viewModel::togglePinCloudFile,
            onRenameFile = { file, newName -> viewModel.renameCloudFile(file.id, newName) },
            onDeleteFile = { file -> viewModel.deleteCloudFile(file.id) }
        )
    }

    if (showPromptToolkit) {
        PromptToolkitSheet(
            onDismiss = { showPromptToolkit = false },
            onSelectTemplate = { item ->
                viewModel.setMode(item.recommendedMode)
                promptDraft = item.prompt
                showPromptToolkit = false
            }
        )
    }

    if (showAiOptionsSheet) {
        AiOptionsSheet(
            settings = settings,
            isSpeakingPreview = composerState.speakingMessageKey == "voice_preview",
            onDismiss = { showAiOptionsSheet = false },
            onSelectPersona = viewModel::setPersona,
            onSelectCreativity = viewModel::setCreativity,
            onSelectResponseLength = viewModel::setResponseLength,
            onSelectMemoryDepth = viewModel::setMemoryDepth,
            onSelectImageStyle = viewModel::setImageStyle,
            onSelectOutputLanguage = viewModel::setOutputLanguage,
            onSelectAiVoice = viewModel::setAiVoice,
            onPreviewAiVoice = viewModel::previewAiVoice,
            onStopSpeaking = viewModel::stopSpeakingAi,
            onSelectSpeechSpeed = viewModel::setSpeechSpeed,
            onSelectUiScale = viewModel::setUiScale,
            onSelectAccentStyle = viewModel::setAccentStyle,
            onToggleShowMessageStats = viewModel::setShowMessageStats,
            onToggleAutoFollowUps = viewModel::setAutoFollowUps,
            onToggleAutoSpeakReplies = viewModel::setAutoSpeakReplies,
            onOpenAppCheckSetup = { showAppCheckSheet = true },
            onOpenAppUpdater = { showAppUpdateSheet = true }
        )
    }

    if (showAppCheckSheet) {
        AppCheckControlSheet(
            onDismiss = { showAppCheckSheet = false },
            onRetryReady = {
                viewModel.dismissAiError()
                showAppCheckSheet = false
                scope.launch {
                    snackbarHostState.showSnackbar("App Check verified — you can send messages now.")
                }
            }
        )
    }

    if (showAppUpdateSheet) {
        AppUpdateSheet(
            onDismiss = { showAppUpdateSheet = false }
        )
    }

    if (showExportDialog) {
        AlertDialog(
            onDismissRequest = { if (!isExportingPdf) showExportDialog = false },
            title = { Text("Export chat history") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    val pictureCount = currentMessages.count { it.hasImage }
                    Text(
                        text = if (pictureCount > 0) {
                            "Includes ${currentMessages.size} messages and up to $pictureCount attached/generated picture(s) cached on this device."
                        } else {
                            "Export ${currentMessages.size} messages as a formatted document."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(
                        onClick = {
                            showExportDialog = false
                            saveActiveChatPdf()
                        },
                        enabled = !isExportingPdf,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("export_save_pdf_button")
                    ) {
                        Icon(
                            imageVector = AppIcons.PictureAsPdf,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.save_pdf))
                    }
                    OutlinedButton(
                        onClick = {
                            showExportDialog = false
                            shareActiveChatPdf()
                        },
                        enabled = !isExportingPdf,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("export_share_pdf_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Share,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.share_pdf))
                    }
                    OutlinedButton(
                        onClick = {
                            showExportDialog = false
                            shareActiveChatMarkdown()
                        },
                        enabled = !isExportingPdf,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("export_share_markdown_button")
                    ) {
                        Icon(
                            imageVector = AppIcons.Description,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.export_markdown))
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showExportDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    if (showAccountDialog) {
        AccountDialog(
            user = currentUser,
            onDismiss = { showAccountDialog = false },
            onOpenSettings = {
                showAccountDialog = false
                onOpenSettings()
            },
            onSignOut = {
                showAccountDialog = false
                performSignOut()
            }
        )
    }
}

@Composable
private fun ChatMainPane(
    showMenuButton: Boolean,
    onOpenMenu: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenAppCheckSetup: () -> Unit,
    onOpenAppUpdater: () -> Unit,
    onOpenCloudFiles: () -> Unit,
    currentUser: FirebaseUser?,
    currentTheme: ThemePreference,
    currentUiScale: UiScale,
    currentAccentStyle: AccentStyle,
    activePersonaLabel: String,
    showMessageStats: Boolean,
    onSelectUiScale: (UiScale) -> Unit,
    onSelectAccentStyle: (AccentStyle) -> Unit,
    onOpenPromptToolkit: () -> Unit,
    onOpenAiOptions: () -> Unit,
    canExportChat: Boolean,
    onExportChat: () -> Unit,
    onExportChatPdf: () -> Unit,
    messagesState: UiState<List<ChatMessage>>,
    composerState: ChatComposerState,
    promptDraft: String,
    onPromptChange: (String) -> Unit,
    onSendPrompt: (String) -> Unit,
    onEnhancePrompt: () -> Unit,
    onStopGenerating: () -> Unit,
    onPickImage: () -> Unit,
    onCapturePhoto: () -> Unit,
    onPickFile: () -> Unit,
    onStartVoiceRecording: () -> Unit,
    onCancelVoiceRecording: () -> Unit,
    onTranscribeVoiceRecording: () -> Unit,
    onSendVoiceRecording: () -> Unit,
    onClearImage: () -> Unit,
    onClearFile: () -> Unit,
    onSelectMode: (AiMode) -> Unit,
    onNewChat: () -> Unit,
    onRegenerate: () -> Unit,
    onTransformReply: (String, String) -> Unit,
    onReusePrompt: (String) -> Unit,
    onSpeakMessage: (String, String) -> Unit,
    onShareMessage: (String) -> Unit,
    onSaveImage: (Bitmap) -> Unit,
    onShareImage: (Bitmap) -> Unit,
    onSaveImageToCloud: (Bitmap) -> Unit,
    onSaveNoteToCloud: (String) -> Unit,
    onDismissError: () -> Unit,
    onAccountClick: () -> Unit,
    snackbarHostState: SnackbarHostState,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val primaryGlow = MaterialTheme.colorScheme.primary
    val secondaryGlow = MaterialTheme.colorScheme.secondary
    val backgroundColor = MaterialTheme.colorScheme.background

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .background(backgroundColor),
        containerColor = Color.Transparent,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            ChatTopBar(
                showMenuButton = showMenuButton,
                selectedMode = composerState.selectedMode,
                activePersonaLabel = activePersonaLabel,
                currentUser = currentUser,
                currentTheme = currentTheme,
                currentUiScale = currentUiScale,
                currentAccentStyle = currentAccentStyle,
                canExportChat = canExportChat,
                onOpenMenu = onOpenMenu,
                onNewChat = onNewChat,
                onSelectUiScale = onSelectUiScale,
                onSelectAccentStyle = onSelectAccentStyle,
                onOpenCloudFiles = onOpenCloudFiles,
                onOpenAiOptions = onOpenAiOptions,
                onOpenAppCheckSetup = onOpenAppCheckSetup,
                onOpenAppUpdater = onOpenAppUpdater,
                onExportChat = onExportChat,
                onExportChatPdf = onExportChatPdf,
                onOpenSettings = onOpenSettings,
                onAccountClick = onAccountClick
            )
        },
        bottomBar = {
            ChatComposerDock(
                promptDraft = promptDraft,
                composerState = composerState,
                onPromptChange = onPromptChange,
                onSelectMode = onSelectMode,
                onOpenCloudFiles = onOpenCloudFiles,
                onOpenPromptToolkit = onOpenPromptToolkit,
                onOpenAiOptions = onOpenAiOptions,
                onEnhancePrompt = onEnhancePrompt,
                onPickImage = onPickImage,
                onCapturePhoto = onCapturePhoto,
                onPickFile = onPickFile,
                onStartVoiceRecording = onStartVoiceRecording,
                onCancelVoiceRecording = onCancelVoiceRecording,
                onTranscribeVoiceRecording = onTranscribeVoiceRecording,
                onSendVoiceRecording = onSendVoiceRecording,
                onClearImage = onClearImage,
                onClearFile = onClearFile,
                onSend = { onSendPrompt(promptDraft) },
                onStop = onStopGenerating
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawBehind {
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(primaryGlow.copy(alpha = 0.14f), Color.Transparent),
                            center = Offset(size.width * 0.8f, size.height * 0.15f),
                            radius = size.maxDimension * 0.4f
                        )
                    )
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(secondaryGlow.copy(alpha = 0.09f), Color.Transparent),
                            center = Offset(size.width * 0.15f, size.height * 0.7f),
                            radius = size.maxDimension * 0.35f
                        )
                    )
                }
                .padding(innerPadding)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 780.dp)
                    .align(Alignment.TopCenter)
            ) {
                AnimatedVisibility(visible = composerState.aiError != null) {
                    val errorMsg = composerState.aiError.orEmpty()
                    val isImageOrQuotaError = composerState.selectedMode == AiMode.IMAGE ||
                        errorMsg.contains("chat mode", ignoreCase = true) ||
                        errorMsg.contains("image generation", ignoreCase = true) ||
                        errorMsg.contains("quota", ignoreCase = true)
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 176.dp)
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer
                        ),
                        shape = MaterialTheme.shapes.medium
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = AppIcons.ErrorOutline,
                                    contentDescription = "Error",
                                    tint = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.padding(top = 2.dp)
                                )
                                Text(
                                    text = errorMsg,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(max = 96.dp)
                                        .verticalScroll(rememberScrollState())
                                )
                                IconButton(
                                    onClick = onDismissError,
                                    modifier = Modifier.minimumInteractiveComponentSize()
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Dismiss error",
                                        tint = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                            val showAppCheckFix = errorMsg.contains("app check", ignoreCase = true) ||
                                errorMsg.contains("uuid", ignoreCase = true)
                            if (showAppCheckFix || isImageOrQuotaError) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    if (isImageOrQuotaError) {
                                        TextButton(
                                            onClick = {
                                                onSelectMode(AiMode.CHAT)
                                                onDismissError()
                                            },
                                            modifier = Modifier.testTag("error_switch_chat_button")
                                        ) {
                                            Text(
                                                text = "Switch to Chat",
                                                color = MaterialTheme.colorScheme.onErrorContainer,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }
                                    if (showAppCheckFix) {
                                        TextButton(
                                            onClick = onOpenAppCheckSetup,
                                            modifier = Modifier.testTag("error_appcheck_setup_button")
                                        ) {
                                            Text(
                                                text = "Fix UUID",
                                                color = MaterialTheme.colorScheme.onErrorContainer,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                when (messagesState) {
                    is UiState.Loading -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center
                        ) {
                            CircularProgressIndicator()
                        }
                    }

                    is UiState.Error -> {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = messagesState.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error
                            )
                        }
                    }

                    is UiState.Success -> {
                        val messages = messagesState.data
                        if (messages.isEmpty() && !composerState.isGenerating) {
                            WelcomeEmptyState(
                                currentUser = currentUser,
                                selectedMode = composerState.selectedMode,
                                onSelectMode = onSelectMode,
                                onOpenCloudFiles = onOpenCloudFiles,
                                onOpenPromptToolkit = onOpenPromptToolkit,
                                onOpenAiOptions = onOpenAiOptions,
                                onStarterPromptClick = { starter ->
                                    onSendPrompt(starter)
                                },
                                modifier = Modifier.weight(1f)
                            )
                        } else {
                            MessageFeed(
                                messages = messages,
                                composerState = composerState,
                                showMessageStats = showMessageStats,
                                onRegenerate = onRegenerate,
                                onTransformReply = onTransformReply,
                                onReusePrompt = onReusePrompt,
                                onExportChat = onExportChat,
                                onSpeakMessage = onSpeakMessage,
                                onShareMessage = onShareMessage,
                                onSaveImage = onSaveImage,
                                onShareImage = onShareImage,
                                onSaveImageToCloud = onSaveImageToCloud,
                                onSaveNoteToCloud = onSaveNoteToCloud,
                                onSuggestionClick = { suggestion ->
                                    onSendPrompt(suggestion)
                                },
                                onShowMessage = onShowMessage,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatTopBar(
    showMenuButton: Boolean,
    selectedMode: AiMode,
    activePersonaLabel: String,
    currentUser: FirebaseUser?,
    currentTheme: ThemePreference,
    currentUiScale: UiScale,
    currentAccentStyle: AccentStyle,
    canExportChat: Boolean,
    onOpenMenu: () -> Unit,
    onNewChat: () -> Unit,
    onSelectUiScale: (UiScale) -> Unit,
    onSelectAccentStyle: (AccentStyle) -> Unit,
    onOpenCloudFiles: () -> Unit,
    onOpenAiOptions: () -> Unit,
    onOpenAppCheckSetup: () -> Unit,
    onOpenAppUpdater: () -> Unit,
    onExportChat: () -> Unit,
    onExportChatPdf: () -> Unit,
    onOpenSettings: () -> Unit,
    onAccountClick: () -> Unit
) {
    var displayMenuExpanded by remember { mutableStateOf(false) }
    val uiScale = LocalUiScale.current
    val isDarkPreview = when (currentTheme) {
        ThemePreference.SYSTEM -> isSystemInDarkTheme()
        ThemePreference.DARK -> true
        ThemePreference.LIGHT -> false
    }
    val topBarContext = LocalContext.current
    val assistantRoleLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { }

    Surface(
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 1.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 8.dp, vertical = (6f * uiScale.spacingFactor.coerceIn(0.85f, 1.15f)).dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (showMenuButton) {
                    IconButton(
                        onClick = onOpenMenu,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("open_history_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Menu,
                            contentDescription = stringResource(R.string.open_history),
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }

                Column(modifier = Modifier.padding(start = if (showMenuButton) 0.dp else 8.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_mini_gemini_warm_logo_1796764900192),
                            contentDescription = "Mini Gemini logo",
                            modifier = Modifier
                                .size(22.dp)
                                .clip(RoundedCornerShape(6.dp)),
                            contentScale = ContentScale.Crop
                        )
                        Text(
                            text = "Mini Gemini",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = "${selectedMode.badgeModelName} • $activePersonaLabel",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(0.dp)
            ) {
                Box {
                    IconButton(
                        onClick = { displayMenuExpanded = true },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("display_size_menu_button")
                    ) {
                        Icon(
                            imageVector = AppIcons.FormatSize,
                            contentDescription = stringResource(R.string.display_size_menu),
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    DropdownMenu(
                        expanded = displayMenuExpanded,
                        onDismissRequest = { displayMenuExpanded = false }
                    ) {
                        Text(
                            text = "Interface size",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                        )
                        UiScale.entries.forEach { scale ->
                            DropdownMenuItem(
                                text = { Text(scale.label) },
                                leadingIcon = {
                                    if (currentUiScale == scale) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    } else {
                                        Icon(
                                            imageVector = AppIcons.FormatSize,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                },
                                onClick = {
                                    displayMenuExpanded = false
                                    onSelectUiScale(scale)
                                }
                            )
                        }
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        Text(
                            text = "Accent palette",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                        )
                        AccentStyle.entries.forEach { accent ->
                            val swatchScheme = colorSchemeFor(isDarkPreview, accent)
                            DropdownMenuItem(
                                text = { Text(accent.label) },
                                leadingIcon = {
                                    Box(
                                        modifier = Modifier
                                            .size(16.dp)
                                            .clip(CircleShape)
                                            .background(swatchScheme.primary)
                                    )
                                },
                                trailingIcon = if (currentAccentStyle == accent) {
                                    {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                } else null,
                                onClick = {
                                    displayMenuExpanded = false
                                    onSelectAccentStyle(accent)
                                }
                            )
                        }
                        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        DropdownMenuItem(
                            text = { Text("My Cloud Files") },
                            leadingIcon = {
                                Icon(AppIcons.CloudSync, contentDescription = null)
                            },
                            onClick = {
                                displayMenuExpanded = false
                                onOpenCloudFiles()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("AI & Model Options") },
                            leadingIcon = {
                                Icon(AppIcons.Tune, contentDescription = null)
                            },
                            onClick = {
                                displayMenuExpanded = false
                                onOpenAiOptions()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Screen Assistant (Home Key)") },
                            leadingIcon = {
                                Icon(AppIcons.ScreenAssist, contentDescription = null)
                            },
                            onClick = {
                                displayMenuExpanded = false
                                assistantRoleLauncher.launch(
                                    AssistRoleHelper.createRequestDefaultAssistantIntent(topBarContext)
                                )
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("App Check & Debug UUID") },
                            leadingIcon = {
                                Icon(AppIcons.VerifiedUser, contentDescription = null)
                            },
                            onClick = {
                                displayMenuExpanded = false
                                onOpenAppCheckSetup()
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("Check for App Updates") },
                            leadingIcon = {
                                Icon(AppIcons.SystemUpdate, contentDescription = null)
                            },
                            onClick = {
                                displayMenuExpanded = false
                                onOpenAppUpdater()
                            }
                        )
                        if (canExportChat) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.export_pdf)) },
                                leadingIcon = {
                                    Icon(AppIcons.PictureAsPdf, contentDescription = null)
                                },
                                onClick = {
                                    displayMenuExpanded = false
                                    onExportChatPdf()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.export_chat)) },
                                leadingIcon = {
                                    Icon(Icons.Rounded.Share, contentDescription = null)
                                },
                                onClick = {
                                    displayMenuExpanded = false
                                    onExportChat()
                                }
                            )
                        }
                    }
                }

                IconButton(
                    onClick = onNewChat,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("new_chat_button")
                ) {
                    Icon(
                        imageVector = AppIcons.EditNote,
                        contentDescription = stringResource(R.string.new_chat),
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("settings_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Settings,
                        contentDescription = stringResource(R.string.settings),
                        tint = MaterialTheme.colorScheme.onSurface
                    )
                }
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(CircleShape)
                        .clickable(onClick = onAccountClick)
                        .padding(4.dp)
                        .testTag("account_button"),
                    contentAlignment = Alignment.Center
                ) {
                    UserAvatarBadge(user = currentUser, size = 32)
                }
            }
        }
    }
}

@Composable
private fun WelcomeEmptyState(
    currentUser: FirebaseUser?,
    selectedMode: AiMode,
    onSelectMode: (AiMode) -> Unit,
    onOpenCloudFiles: () -> Unit,
    onOpenPromptToolkit: () -> Unit,
    onOpenAiOptions: () -> Unit,
    onStarterPromptClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val uiScale = LocalUiScale.current
    val spacingFactor = uiScale.spacingFactor
    val firstName = currentUser?.displayName?.split(" ")?.firstOrNull()?.takeIf { it.isNotBlank() }
        ?: "there"

    val starters = remember {
        listOf(
            StarterPrompt(
                icon = AppIcons.AutoFixHigh,
                title = "Generate a picture",
                prompt = "Generate a picture of golden twilight lanterns illuminating mountain terraces in Lalibela"
            ),
            StarterPrompt(
                icon = AppIcons.Translate,
                title = "Ask in አማርኛ / Oromoo / ትግርኛ",
                prompt = "ሰላም Mini Gemini! ስለ ኢትዮጵያ ቡና ባህል እና ታሪክ በግልጽ አማርኛ አጭር ማብራሪያ ስጠኝ።"
            ),
            StarterPrompt(
                icon = AppIcons.Code,
                title = "Write clean Kotlin",
                prompt = "Write a clean Kotlin Coroutine retry helper with exponential backoff."
            ),
            StarterPrompt(
                icon = AppIcons.Psychology,
                title = "Think through a plan",
                prompt = "Help me design a 4-week study plan to master Jetpack Compose and system design."
            )
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(
                horizontal = (18f * spacingFactor).dp,
                vertical = (16f * spacingFactor).dp
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size((80f * spacingFactor.coerceIn(0.82f, 1.25f)).dp)
                .clip(RoundedCornerShape(22.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_mini_gemini_warm_logo_1796764900192),
                contentDescription = "Mini Gemini welcome illustration",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        }

        Spacer(modifier = Modifier.height((14f * spacingFactor).dp))

        Text(
            text = "Hello, $firstName",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground
        )
        Spacer(modifier = Modifier.height((4f * spacingFactor).dp))
        Text(
            text = "Choose an intelligence mode, pick a template, or start below.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height((16f * spacingFactor).dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            AiMode.entries.forEach { mode ->
                val isSelected = mode == selectedMode
                FilterChip(
                    selected = isSelected,
                    onClick = { onSelectMode(mode) },
                    label = { Text(mode.displayName) },
                    leadingIcon = {
                        Icon(
                            imageVector = iconForMode(mode),
                            contentDescription = null,
                            modifier = Modifier.size((16f * spacingFactor.coerceIn(0.88f, 1.2f)).dp)
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                )
            }
        }

        Spacer(modifier = Modifier.height((14f * spacingFactor).dp))

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy((10f * spacingFactor).dp)
        ) {
            starters.forEach { starter ->
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.medium)
                        .clickable { onStarterPromptClick(starter.prompt) },
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                    border = BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                    ),
                    tonalElevation = 1.dp
                ) {
                    Row(
                        modifier = Modifier.padding((13f * spacingFactor).dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy((12f * spacingFactor).dp)
                    ) {
                        Surface(
                            modifier = Modifier.size((36f * spacingFactor.coerceIn(0.85f, 1.25f)).dp),
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = starter.icon,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.size((19f * spacingFactor.coerceIn(0.85f, 1.2f)).dp)
                                )
                            }
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = starter.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = starter.prompt,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onOpenCloudFiles,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("welcome_cloud_files_button"),
                    shape = MaterialTheme.shapes.medium
                ) {
                    Icon(
                        imageVector = AppIcons.CloudSync,
                        contentDescription = null,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text("Cloud", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }

                OutlinedButton(
                    onClick = onOpenPromptToolkit,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("welcome_prompt_toolkit_button"),
                    shape = MaterialTheme.shapes.medium
                ) {
                    Icon(
                        imageVector = AppIcons.Widgets,
                        contentDescription = null,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text("Prompts", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }

                OutlinedButton(
                    onClick = onOpenAiOptions,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("welcome_ai_options_button"),
                    shape = MaterialTheme.shapes.medium
                ) {
                    Icon(
                        imageVector = AppIcons.Tune,
                        contentDescription = null,
                        modifier = Modifier.size(17.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text("Options", maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun MessageFeed(
    messages: List<ChatMessage>,
    composerState: ChatComposerState,
    showMessageStats: Boolean,
    onRegenerate: () -> Unit,
    onTransformReply: (String, String) -> Unit,
    onReusePrompt: (String) -> Unit,
    onExportChat: () -> Unit,
    onSpeakMessage: (String, String) -> Unit,
    onShareMessage: (String) -> Unit,
    onSaveImage: (Bitmap) -> Unit,
    onShareImage: (Bitmap) -> Unit,
    onSaveImageToCloud: (Bitmap) -> Unit,
    onSaveNoteToCloud: (String) -> Unit,
    onSuggestionClick: (String) -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val canScrollForward by remember { derivedStateOf { listState.canScrollForward } }
    val clipboard = LocalClipboardManager.current
    val copiedLabel = stringResource(R.string.copied_to_clipboard)
    val uiScale = LocalUiScale.current
    val spacingFactor = uiScale.spacingFactor
    val wordCount = remember(messages) {
        messages.sumOf { msg ->
            msg.text.trim().split(Regex("\\s+")).count { it.isNotEmpty() }
        }
    }

    LaunchedEffect(messages.size, composerState.streamingText, composerState.isGenerating) {
        val total = messages.size + 1 + if (composerState.isGenerating) 1 else 0
        if (total > 1) {
            listState.animateScrollToItem(total - 1)
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                horizontal = (14f * spacingFactor).dp,
                vertical = (12f * spacingFactor).dp
            ),
            verticalArrangement = Arrangement.spacedBy((14f * spacingFactor).dp)
        ) {
            if (showMessageStats && messages.isNotEmpty()) {
                item(key = "thread_stats_header") {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(
                                    horizontal = (14f * spacingFactor).dp,
                                    vertical = (6f * spacingFactor.coerceIn(0.85f, 1.15f)).dp
                                ),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${messages.size} messages • ~$wordCount words",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .clickable(onClick = onExportChat)
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                                    .testTag("export_chat_pill_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Share,
                                    contentDescription = stringResource(R.string.export_chat),
                                    modifier = Modifier.size(14.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Text(
                                    text = "Export",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }

            itemsIndexed(
                items = messages,
                key = { index, item -> item.id.ifBlank { "msg_$index" } }
            ) { index, message ->
                if (message.role == "user") {
                    UserMessageBubble(
                        message = message,
                        sessionBitmap = composerState.sessionImagesByMessageId[message.id],
                        onReuse = { onReusePrompt(message.text) }
                    )
                } else {
                val isLastModelMessage = index == messages.lastIndex && !composerState.isGenerating
                val msgKey = message.id.ifBlank { "msg_$index" }
                val generatedBitmap = composerState.sessionImagesByMessageId[message.id]
                ModelMessageCard(
                    text = message.text,
                    modelLabel = message.modelUsed ?: "gemini-4-hydrogen",
                    generatedBitmap = generatedBitmap,
                    isStreaming = false,
                    isSpeaking = composerState.speakingMessageKey == msgKey,
                    isSynthesizingSpeech = composerState.speakingMessageKey == msgKey && composerState.isSynthesizingSpeech,
                    showRegenerate = isLastModelMessage,
                    onCopy = {
                        clipboard.setText(AnnotatedString(message.text))
                        onShowMessage(copiedLabel)
                    },
                    onSpeak = { onSpeakMessage(msgKey, message.text) },
                    onShare = { onShareMessage(message.text) },
                    onSaveToCloud = { onSaveNoteToCloud(message.text) },
                    onSaveImage = { generatedBitmap?.let(onSaveImage) },
                    onShareImage = { generatedBitmap?.let(onShareImage) },
                    onSaveImageToCloud = { generatedBitmap?.let(onSaveImageToCloud) },
                    onCopyCode = { onShowMessage(copiedLabel) },
                    onRegenerate = onRegenerate,
                    onTransformReply = { instruction ->
                        onTransformReply(message.text, instruction)
                    }
                )
            }
        }

        if (composerState.isGenerating) {
            item(key = "streaming_turn") {
                if (composerState.isGeneratingImage) {
                    ThinkingIndicatorCard(
                        label = "Creating picture with Nano Banana 2.1 (may take 30–60s)…"
                    )
                } else if (composerState.streamingText.isBlank()) {
                    ThinkingIndicatorCard(label = "Mini Gemini is thinking…")
                } else {
                    ModelMessageCard(
                        text = composerState.streamingText,
                        modelLabel = composerState.streamingModel ?: "gemini-4-hydrogen",
                        generatedBitmap = null,
                        isStreaming = true,
                        isSpeaking = false,
                        isSynthesizingSpeech = false,
                        showRegenerate = false,
                        onCopy = {},
                        onSpeak = {},
                        onShare = {},
                        onSaveToCloud = {},
                        onSaveImage = {},
                        onShareImage = {},
                        onSaveImageToCloud = {},
                        onCopyCode = {},
                        onRegenerate = {}
                    )
                }
            }
        }

        if (!composerState.isGenerating && composerState.followUpSuggestions.isNotEmpty()) {
            item(key = "follow_up_chips") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    composerState.followUpSuggestions.forEach { suggestion ->
                        SuggestionChip(
                            onClick = { onSuggestionClick(suggestion) },
                            label = { Text(suggestion, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            icon = {
                                Icon(
                                    imageVector = AppIcons.AutoAwesome,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp)
                                )
                            }
                        )
                    }
                }
            }
        }
        }

        AnimatedVisibility(
            visible = canScrollForward,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 8.dp)
        ) {
            Surface(
                onClick = {
                    val lastIdx = (listState.layoutInfo.totalItemsCount - 1).coerceAtLeast(0)
                    scope.launch { listState.animateScrollToItem(lastIdx) }
                },
                shape = RoundedCornerShape(999.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
                tonalElevation = 4.dp,
                shadowElevation = 4.dp,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.28f)),
                modifier = Modifier.testTag("jump_to_latest_button")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.KeyboardArrowDown,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                    Text(
                        text = "Jump to latest",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun UserMessageBubble(
    message: ChatMessage,
    sessionBitmap: Bitmap?,
    onReuse: () -> Unit
) {
    val spacingFactor = LocalUiScale.current.spacingFactor
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End,
        verticalAlignment = Alignment.Bottom
    ) {
        IconButton(
            onClick = onReuse,
            modifier = Modifier
                .size(32.dp)
                .padding(end = 4.dp)
                .testTag("reuse_prompt_button")
        ) {
            Icon(
                imageVector = Icons.Rounded.Edit,
                contentDescription = "Edit and reuse prompt",
                modifier = Modifier.size(15.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f)
            )
        }
        Surface(
            modifier = Modifier.widthIn(max = 540.dp),
            shape = RoundedCornerShape(
                topStart = (20f * spacingFactor.coerceIn(0.85f, 1.2f)).dp,
                topEnd = 6.dp,
                bottomStart = (20f * spacingFactor.coerceIn(0.85f, 1.2f)).dp,
                bottomEnd = (20f * spacingFactor.coerceIn(0.85f, 1.2f)).dp
            ),
            color = MaterialTheme.colorScheme.primaryContainer,
            tonalElevation = 2.dp
        ) {
            Column(
                modifier = Modifier.padding(
                    horizontal = (16f * spacingFactor).dp,
                    vertical = (12f * spacingFactor).dp
                ),
                verticalArrangement = Arrangement.spacedBy((8f * spacingFactor).dp)
            ) {
                if (sessionBitmap != null) {
                    Image(
                        bitmap = sessionBitmap.asImageBitmap(),
                        contentDescription = "Attached image",
                        modifier = Modifier
                            .fillMaxWidth()
                            .height((170f * spacingFactor.coerceIn(0.82f, 1.28f)).dp)
                            .clip(RoundedCornerShape(12.dp)),
                        contentScale = ContentScale.Crop
                    )
                } else if (message.hasImage) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = AppIcons.Image,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp),
                            tint = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = "Image attached",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
                Text(
                    text = message.text,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }
    }
}

@Composable
private fun ModelMessageCard(
    text: String,
    modelLabel: String,
    generatedBitmap: Bitmap?,
    isStreaming: Boolean,
    isSpeaking: Boolean,
    isSynthesizingSpeech: Boolean,
    showRegenerate: Boolean,
    onCopy: () -> Unit,
    onSpeak: () -> Unit,
    onShare: () -> Unit,
    onSaveToCloud: () -> Unit,
    onSaveImage: () -> Unit,
    onShareImage: () -> Unit,
    onSaveImageToCloud: () -> Unit,
    onCopyCode: (String) -> Unit,
    onRegenerate: () -> Unit,
    onTransformReply: ((String) -> Unit)? = null
) {
    val spacingFactor = LocalUiScale.current.spacingFactor
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape((20f * spacingFactor.coerceIn(0.85f, 1.2f)).dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.28f)),
        tonalElevation = 1.dp
    ) {
        Column(
            modifier = Modifier.padding((14f * spacingFactor).dp),
            verticalArrangement = Arrangement.spacedBy((10f * spacingFactor).dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy((8f * spacingFactor).dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier.size((26f * spacingFactor.coerceIn(0.85f, 1.25f)).dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = AppIcons.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size((15f * spacingFactor.coerceIn(0.85f, 1.25f)).dp)
                            )
                        }
                    }
                    Text(
                        text = modelLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }

                if (!isStreaming) {
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        IconButton(
                            onClick = onSpeak,
                            modifier = Modifier.size(34.dp)
                        ) {
                            if (isSynthesizingSpeech) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            } else {
                                Icon(
                                    imageVector = if (isSpeaking) AppIcons.StopCircle else AppIcons.VolumeUp,
                                    contentDescription = stringResource(
                                        if (isSpeaking) R.string.stop_reading else R.string.read_aloud
                                    ),
                                    modifier = Modifier.size(17.dp),
                                    tint = if (isSpeaking) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                        }
                        IconButton(
                            onClick = onSaveToCloud,
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                imageVector = AppIcons.CloudUpload,
                                contentDescription = stringResource(R.string.save_to_cloud),
                                modifier = Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = onCopy,
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                imageVector = AppIcons.ContentCopy,
                                contentDescription = stringResource(R.string.copy_message),
                                modifier = Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = onShare,
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Share,
                                contentDescription = stringResource(R.string.share_message),
                                modifier = Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (showRegenerate) {
                            IconButton(
                                onClick = onRegenerate,
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = stringResource(R.string.regenerate_reply),
                                    modifier = Modifier.size(17.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            if (generatedBitmap != null) {
                Image(
                    bitmap = generatedBitmap.asImageBitmap(),
                    contentDescription = "Generated picture",
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 180.dp, max = 360.dp)
                        .clip(RoundedCornerShape(16.dp)),
                    contentScale = ContentScale.Fit
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(onClick = onSaveImage) {
                        Icon(
                            imageVector = AppIcons.Download,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.save_image))
                    }
                    OutlinedButton(onClick = onSaveImageToCloud) {
                        Icon(
                            imageVector = AppIcons.CloudUpload,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.save_to_cloud))
                    }
                    OutlinedButton(onClick = onShareImage) {
                        Icon(
                            imageVector = Icons.Rounded.Share,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.share_image))
                    }
                }
            }

            RichMessageText(
                markdown = if (isStreaming) "$text ▍" else text,
                textColor = MaterialTheme.colorScheme.onSurface,
                onCopyCode = onCopyCode
            )

            if (!isStreaming && showRegenerate && generatedBitmap == null && onTransformReply != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val quickActions = listOf(
                        "አማርኛ" to "Translate and summarize your previous answer clearly in fluent Amharic (አማርኛ).",
                        "Afaan Oromoo" to "Translate and summarize your previous answer clearly in standard Afaan Oromoo.",
                        "ትግርኛ" to "Translate and summarize your previous answer clearly in fluent Tigrinya (ትግርኛ).",
                        "Shorter" to "Rewrite your previous answer in half the length, keeping the core facts crisp.",
                        "Deeper" to "Expand on your previous answer with deeper technical detail and concrete examples.",
                        "Bullets" to "Reformat your previous answer as clean, scannable bullet points with bold key terms.",
                        "Action Steps" to "Turn your previous answer into a numbered step-by-step action checklist."
                    )
                    quickActions.forEach { (label, instruction) ->
                        FilterChip(
                            selected = false,
                            onClick = { onTransformReply(instruction) },
                            label = { Text(label, style = MaterialTheme.typography.labelSmall) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ThinkingIndicatorCard(label: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.28f))
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                strokeWidth = 2.4.dp,
                color = MaterialTheme.colorScheme.secondary
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun AccountDialog(
    user: FirebaseUser?,
    onDismiss: () -> Unit,
    onOpenSettings: () -> Unit,
    onSignOut: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Google Account") },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                UserAvatarBadge(user = user, size = 60)
                Text(
                    text = user?.displayName?.takeIf { it.isNotBlank() } ?: "Signed-in User",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                if (!user?.email.isNullOrBlank()) {
                    Text(
                        text = user.email.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                HorizontalDivider(modifier = Modifier.padding(top = 4.dp))
                Text(
                    text = "Your Mini Gemini threads are encrypted in transit and scoped privately to your account.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onSignOut,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                ),
                modifier = Modifier.testTag("confirm_sign_out_button")
            ) {
                Icon(
                    imageVector = AppIcons.Logout,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.sign_out))
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                TextButton(onClick = onOpenSettings) {
                    Text(stringResource(R.string.settings))
                }
                OutlinedButton(onClick = onDismiss) {
                    Text(stringResource(R.string.cancel))
                }
            }
        }
    )
}

private data class StarterPrompt(
    val icon: ImageVector,
    val title: String,
    val prompt: String
)
