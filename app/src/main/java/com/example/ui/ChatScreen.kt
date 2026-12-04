package com.example.ui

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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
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
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.VerticalDivider
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.auth.signOut
import com.example.data.AiMode
import com.example.data.ChatMessage
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    viewModel: ChatViewModel,
    currentUser: FirebaseUser?,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val conversationsState by viewModel.conversationsState.collectAsStateWithLifecycle()
    val messagesState by viewModel.messagesState.collectAsStateWithLifecycle()
    val activeConversationId by viewModel.activeConversationId.collectAsStateWithLifecycle()
    val composerState by viewModel.composerState.collectAsStateWithLifecycle()

    var promptDraft by remember { mutableStateOf("") }
    var showAccountDialog by remember { mutableStateOf(false) }

    val snackbarHostState = remember { SnackbarHostState() }
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.attachImageFromUri(context, uri)
        }
    }

    val performSignOut: () -> Unit = {
        signOut(credentialManager = credentialManager, scope = scope)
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
                        onSignOutClick = { showAccountDialog = true }
                    )
                }
                VerticalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
                ChatMainPane(
                    showMenuButton = false,
                    onOpenMenu = {},
                    currentUser = currentUser,
                    messagesState = messagesState,
                    composerState = composerState,
                    promptDraft = promptDraft,
                    onPromptChange = { promptDraft = it },
                    onSendPrompt = { text ->
                        viewModel.sendMessage(text)
                        promptDraft = ""
                    },
                    onStopGenerating = viewModel::stopGenerating,
                    onPickImage = {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    onClearImage = viewModel::clearAttachedImage,
                    onSelectMode = viewModel::setMode,
                    onNewChat = viewModel::startNewChat,
                    onRegenerate = viewModel::regenerateLastResponse,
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
                        drawerContainerColor = MaterialTheme.colorScheme.surface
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
                    currentUser = currentUser,
                    messagesState = messagesState,
                    composerState = composerState,
                    promptDraft = promptDraft,
                    onPromptChange = { promptDraft = it },
                    onSendPrompt = { text ->
                        viewModel.sendMessage(text)
                        promptDraft = ""
                    },
                    onStopGenerating = viewModel::stopGenerating,
                    onPickImage = {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    onClearImage = viewModel::clearAttachedImage,
                    onSelectMode = viewModel::setMode,
                    onNewChat = viewModel::startNewChat,
                    onRegenerate = viewModel::regenerateLastResponse,
                    onDismissError = viewModel::dismissAiError,
                    onAccountClick = { showAccountDialog = true },
                    snackbarHostState = snackbarHostState,
                    onShowMessage = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
    }

    if (showAccountDialog) {
        AccountDialog(
            user = currentUser,
            onDismiss = { showAccountDialog = false },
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
    currentUser: FirebaseUser?,
    messagesState: UiState<List<ChatMessage>>,
    composerState: ChatComposerState,
    promptDraft: String,
    onPromptChange: (String) -> Unit,
    onSendPrompt: (String) -> Unit,
    onStopGenerating: () -> Unit,
    onPickImage: () -> Unit,
    onClearImage: () -> Unit,
    onSelectMode: (AiMode) -> Unit,
    onNewChat: () -> Unit,
    onRegenerate: () -> Unit,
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
                currentUser = currentUser,
                onOpenMenu = onOpenMenu,
                onNewChat = onNewChat,
                onAccountClick = onAccountClick
            )
        },
        bottomBar = {
            ChatComposerDock(
                promptDraft = promptDraft,
                composerState = composerState,
                onPromptChange = onPromptChange,
                onSelectMode = onSelectMode,
                onPickImage = onPickImage,
                onClearImage = onClearImage,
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
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer
                        ),
                        shape = MaterialTheme.shapes.medium
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ErrorOutline,
                                contentDescription = "Error",
                                tint = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Text(
                                text = composerState.aiError.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = onDismissError,
                                modifier = Modifier.size(32.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Dismiss error",
                                    tint = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.size(16.dp)
                                )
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
                                onStarterPromptClick = { starter ->
                                    onSendPrompt(starter)
                                },
                                modifier = Modifier.weight(1f)
                            )
                        } else {
                            MessageFeed(
                                messages = messages,
                                composerState = composerState,
                                onRegenerate = onRegenerate,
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
    currentUser: FirebaseUser?,
    onOpenMenu: () -> Unit,
    onNewChat: () -> Unit,
    onAccountClick: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.background.copy(alpha = 0.88f),
        tonalElevation = 0.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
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
                            contentDescription = stringResource(R.string.open_history)
                        )
                    }
                }

                Column(modifier = Modifier.padding(start = if (showMenuButton) 0.dp else 8.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Mini Gemini",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    Text(
                        text = selectedMode.badgeModelName,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                IconButton(
                    onClick = onNewChat,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("new_chat_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.EditNote,
                        contentDescription = stringResource(R.string.new_chat)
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
                    UserAvatarBadge(user = currentUser, size = 34)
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
    onStarterPromptClick: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val firstName = currentUser?.displayName?.split(" ")?.firstOrNull()?.takeIf { it.isNotBlank() }
        ?: "there"

    val starters = remember {
        listOf(
            StarterPrompt(
                icon = Icons.Rounded.Code,
                title = "Write clean Kotlin",
                prompt = "Write a clean Kotlin Coroutine retry helper with exponential backoff."
            ),
            StarterPrompt(
                icon = Icons.Rounded.Psychology,
                title = "Think through a plan",
                prompt = "Help me design a 4-week study plan to master Jetpack Compose and system design."
            ),
            StarterPrompt(
                icon = Icons.Rounded.Brush,
                title = "Brainstorm creative ideas",
                prompt = "Give me 5 original weekend side-project app ideas that solve real everyday problems."
            ),
            StarterPrompt(
                icon = Icons.Rounded.Bolt,
                title = "Explain simply",
                prompt = "Explain how large language models stream tokens in plain, intuitive terms."
            )
        )
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            modifier = Modifier
                .size(84.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_gemini_welcome_1796413860586),
                contentDescription = "Mini Gemini welcome illustration",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        }

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = "Hello, $firstName",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "Choose an intelligence mode or start with a prompt below.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(20.dp))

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
                            modifier = Modifier.size(16.dp)
                        )
                    },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                )
            }
        }

        Spacer(modifier = Modifier.height(18.dp))

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            starters.forEach { starter ->
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.medium)
                        .clickable { onStarterPromptClick(starter.prompt) },
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                    border = BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.outline.copy(alpha = 0.35f)
                    ),
                    tonalElevation = 1.dp
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Surface(
                            modifier = Modifier.size(38.dp),
                            shape = RoundedCornerShape(11.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = starter.icon,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.size(20.dp)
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
        }
    }
}

@Composable
private fun MessageFeed(
    messages: List<ChatMessage>,
    composerState: ChatComposerState,
    onRegenerate: () -> Unit,
    onSuggestionClick: (String) -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    val clipboard = LocalClipboardManager.current
    val copiedLabel = stringResource(R.string.copied_to_clipboard)

    LaunchedEffect(messages.size, composerState.streamingText, composerState.isGenerating) {
        val total = messages.size + if (composerState.isGenerating) 1 else 0
        if (total > 0) {
            listState.animateScrollToItem(total - 1)
        }
    }

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        itemsIndexed(
            items = messages,
            key = { index, item -> item.id.ifBlank { "msg_$index" } }
        ) { index, message ->
            if (message.role == "user") {
                UserMessageBubble(
                    message = message,
                    sessionBitmap = composerState.sessionImagesByMessageId[message.id]
                )
            } else {
                val isLastModelMessage = index == messages.lastIndex && !composerState.isGenerating
                ModelMessageCard(
                    text = message.text,
                    modelLabel = message.modelUsed ?: "gemini-4-hydrogen",
                    isStreaming = false,
                    showRegenerate = isLastModelMessage,
                    onCopy = {
                        clipboard.setText(AnnotatedString(message.text))
                        onShowMessage(copiedLabel)
                    },
                    onCopyCode = { onShowMessage(copiedLabel) },
                    onRegenerate = onRegenerate
                )
            }
        }

        if (composerState.isGenerating) {
            item(key = "streaming_turn") {
                if (composerState.streamingText.isBlank()) {
                    ThinkingIndicatorCard()
                } else {
                    ModelMessageCard(
                        text = composerState.streamingText,
                        modelLabel = composerState.streamingModel ?: "gemini-4-hydrogen",
                        isStreaming = true,
                        showRegenerate = false,
                        onCopy = {},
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
                                    imageVector = Icons.Rounded.AutoAwesome,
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
}

@Composable
private fun UserMessageBubble(
    message: ChatMessage,
    sessionBitmap: Bitmap?
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.End
    ) {
        Surface(
            modifier = Modifier.widthIn(max = 520.dp),
            shape = RoundedCornerShape(
                topStart = 20.dp,
                topEnd = 6.dp,
                bottomStart = 20.dp,
                bottomEnd = 20.dp
            ),
            color = MaterialTheme.colorScheme.primaryContainer,
            tonalElevation = 2.dp
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (sessionBitmap != null) {
                    Image(
                        bitmap = sessionBitmap.asImageBitmap(),
                        contentDescription = "Attached image",
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(170.dp)
                            .clip(RoundedCornerShape(12.dp)),
                        contentScale = ContentScale.Crop
                    )
                } else if (message.hasImage) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Image,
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
    isStreaming: Boolean,
    showRegenerate: Boolean,
    onCopy: () -> Unit,
    onCopyCode: (String) -> Unit,
    onRegenerate: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.28f)),
        tonalElevation = 1.dp
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier.size(28.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(16.dp)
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
                            onClick = onCopy,
                            modifier = Modifier.size(36.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ContentCopy,
                                contentDescription = stringResource(R.string.copy_message),
                                modifier = Modifier.size(17.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (showRegenerate) {
                            IconButton(
                                onClick = onRegenerate,
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = stringResource(R.string.regenerate_reply),
                                    modifier = Modifier.size(18.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            RichMessageText(
                markdown = if (isStreaming) "$text ▍" else text,
                textColor = MaterialTheme.colorScheme.onSurface,
                onCopyCode = onCopyCode
            )
        }
    }
}

@Composable
private fun ThinkingIndicatorCard() {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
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
                text = "Mini Gemini is thinking…",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ChatComposerDock(
    promptDraft: String,
    composerState: ChatComposerState,
    onPromptChange: (String) -> Unit,
    onSelectMode: (AiMode) -> Unit,
    onPickImage: () -> Unit,
    onClearImage: () -> Unit,
    onSend: () -> Unit,
    onStop: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .imePadding()
            .navigationBarsPadding(),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f),
        tonalElevation = 3.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 780.dp)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AiMode.entries.forEach { mode ->
                    val selected = mode == composerState.selectedMode
                    FilterChip(
                        selected = selected,
                        onClick = { onSelectMode(mode) },
                        label = {
                            Text(
                                text = mode.shortLabel,
                                style = MaterialTheme.typography.labelMedium
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = iconForMode(mode),
                                contentDescription = null,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    )
                }
            }

            AnimatedVisibility(visible = composerState.attachedImage != null) {
                composerState.attachedImage?.let { bitmap ->
                    Box(modifier = Modifier.padding(top = 2.dp)) {
                        Image(
                            bitmap = bitmap.asImageBitmap(),
                            contentDescription = "Selected image preview",
                            modifier = Modifier
                                .size(78.dp)
                                .clip(RoundedCornerShape(14.dp)),
                            contentScale = ContentScale.Crop
                        )
                        Surface(
                            modifier = Modifier
                                .align(Alignment.TopEnd)
                                .padding(3.dp)
                                .size(24.dp)
                                .clip(CircleShape)
                                .clickable(onClick = onClearImage),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                            shape = CircleShape
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = stringResource(R.string.remove_image),
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.35f))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.Bottom
                ) {
                    IconButton(
                        onClick = onPickImage,
                        enabled = !composerState.isGenerating,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("attach_image_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AddPhotoAlternate,
                            contentDescription = stringResource(R.string.attach_image),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }

                    TextField(
                        value = promptDraft,
                        onValueChange = onPromptChange,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("prompt_input"),
                        placeholder = {
                            Text(
                                text = stringResource(R.string.ask_gemini_hint),
                                style = MaterialTheme.typography.bodyLarge
                            )
                        },
                        maxLines = 5,
                        textStyle = MaterialTheme.typography.bodyLarge,
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                            disabledIndicatorColor = Color.Transparent
                        )
                    )

                    val canSend = promptDraft.isNotBlank() || composerState.attachedImage != null
                    if (composerState.isGenerating) {
                        IconButton(
                            onClick = onStop,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("stop_button")
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.errorContainer,
                                modifier = Modifier.size(38.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Rounded.Stop,
                                        contentDescription = "Stop generating",
                                        tint = MaterialTheme.colorScheme.onErrorContainer,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    } else {
                        IconButton(
                            onClick = onSend,
                            enabled = canSend,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("send_button")
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = if (canSend) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                },
                                modifier = Modifier.size(38.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.Send,
                                        contentDescription = stringResource(R.string.send_prompt),
                                        tint = if (canSend) {
                                            MaterialTheme.colorScheme.onPrimary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                        },
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AccountDialog(
    user: FirebaseUser?,
    onDismiss: () -> Unit,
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
                    imageVector = Icons.AutoMirrored.Rounded.Logout,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.sign_out))
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) {
                Text(stringResource(R.string.cancel))
            }
        }
    )
}

private data class StarterPrompt(
    val icon: ImageVector,
    val title: String,
    val prompt: String
)

private fun iconForMode(mode: AiMode): ImageVector = when (mode) {
    AiMode.CHAT -> Icons.Rounded.AutoAwesome
    AiMode.REASON -> Icons.Rounded.Psychology
    AiMode.FAST -> Icons.Rounded.Bolt
    AiMode.CREATIVE -> Icons.Rounded.Brush
}
