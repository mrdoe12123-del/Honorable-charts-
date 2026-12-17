package com.example.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.example.R
import com.example.audio.MessageNotificationManager
import com.example.auth.authStateFlow
import com.example.auth.signOut
import com.example.data.firebase.StatusUpdate
import com.example.data.firebase.observeNetworkOnline
import com.example.data.repository.ChatRepository
import com.example.ui.components.AddFriendDialog
import com.example.ui.components.CreateChatNameDialog
import com.example.ui.components.EditProfileDialog
import com.example.ui.components.HowItWorksDialog
import com.example.ui.components.PostStatusDialog
import com.example.ui.components.StatusViewerDialog
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.ChatScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.theme.LocalAirChatColors
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

const val ROUTE_HOME = "home"
const val ROUTE_CHAT = "chat/{chatId}"

@Composable
fun AirChatApp() {
    val auth = Firebase.auth
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = {})
    } else {
        key(user.uid) {
            AuthenticatedHonorablesContent(
                currentUserId = user.uid,
                defaultDisplayName = user.displayName
            )
        }
    }
}

@Composable
private fun AuthenticatedHonorablesContent(
    currentUserId: String,
    defaultDisplayName: String?
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: AirChatViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                AirChatViewModel(
                    repository = ChatRepository(db = db, auth = Firebase.auth),
                    notificationManager = MessageNotificationManager(app.applicationContext),
                    currentUserId = currentUserId,
                    defaultDisplayName = defaultDisplayName
                )
            }
        }
    )

    val profileState by viewModel.profileState.collectAsStateWithLifecycle()
    val dashboardMessagesState by viewModel.dashboardMessagesState.collectAsStateWithLifecycle()
    val dashboardReplyTarget by viewModel.dashboardReplyTarget.collectAsStateWithLifecycle()
    val chatsState by viewModel.chatsState.collectAsStateWithLifecycle()
    val statusesState by viewModel.statusesState.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val replyTarget by viewModel.replyTarget.collectAsStateWithLifecycle()
    val selectedChatId by viewModel.selectedChatId.collectAsStateWithLifecycle()
    val actionError by viewModel.actionError.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()
    val notificationSoundEnabled by viewModel.notificationSoundEnabled.collectAsStateWithLifecycle()
    val notificationVibrateEnabled by viewModel.notificationVibrateEnabled.collectAsStateWithLifecycle()
    val isOnline by remember(context) { observeNetworkOnline(context) }
        .collectAsStateWithLifecycle(initialValue = true)

    var showAddFriendDialog by remember { mutableStateOf(false) }
    var showProfileDialog by remember { mutableStateOf(false) }
    var showHowItWorksDialog by remember { mutableStateOf(false) }
    var showPostStatusDialog by remember { mutableStateOf(false) }
    var viewingStatus by remember { mutableStateOf<StatusUpdate?>(null) }

    val copyText: (String, String) -> Unit = { label, value ->
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText(label, value))
        scope.launch {
            snackbarHostState.showSnackbar("Copied $label")
        }
    }

    val copyCode: (String) -> Unit = { code ->
        copyText("code $code", code)
    }

    val shareCode: (String) -> Unit = { code ->
        val text = "Join me on Honorables Charts so we can text free anywhere—even out of town—with no SMS fees! My friend code is: $code"
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(shareIntent, "Share Honorables Charts Code"))
    }

    val toggleNotificationSound: () -> Unit = {
        val nowEnabled = viewModel.toggleNotificationSound()
        scope.launch {
            snackbarHostState.showSnackbar(
                if (nowEnabled) "Notification sound On" else "Notification sound Off"
            )
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isTwoPane = maxWidth >= 720.dp

        if (isTwoPane) {
            BackHandler(enabled = selectedChatId != null) {
                viewModel.selectChat(null)
            }

            Row(modifier = Modifier.fillMaxSize()) {
                HomeScreen(
                    currentUserId = currentUserId,
                    profileState = profileState,
                    dashboardMessagesState = dashboardMessagesState,
                    dashboardReplyTarget = dashboardReplyTarget,
                    chatsState = chatsState,
                    statusesState = statusesState,
                    searchQuery = searchQuery,
                    isOnline = isOnline,
                    notificationSoundEnabled = notificationSoundEnabled,
                    actionError = actionError,
                    selectedChatId = selectedChatId,
                    snackbarHostState = snackbarHostState,
                    onSearchQueryChange = viewModel::onSearchQueryChange,
                    onToggleNotificationSound = toggleNotificationSound,
                    onSendDashboardMessage = viewModel::sendDashboardMessage,
                    onSendDashboardVoiceMessage = viewModel::sendDashboardVoiceMessage,
                    onSetDashboardReplyTarget = viewModel::setDashboardReplyTarget,
                    onToggleDashboardReaction = viewModel::toggleDashboardReaction,
                    onCopyMessage = { msgText -> copyText("message", msgText) },
                    onDeleteDashboardMessage = viewModel::deleteDashboardMessage,
                    onCopyCode = copyCode,
                    onShareCode = shareCode,
                    onOpenAddFriend = { showAddFriendDialog = true },
                    onOpenPostStatus = { showPostStatusDialog = true },
                    onSelectStatus = { viewingStatus = it },
                    onOpenChat = viewModel::selectChat,
                    onOpenProfileEditor = { showProfileDialog = true },
                    onOpenHowItWorks = { showHowItWorksDialog = true },
                    onDismissError = viewModel::clearError,
                    modifier = Modifier.width(380.dp)
                )

                Surface(
                    color = LocalAirChatColors.current.cardBorder,
                    modifier = Modifier
                        .fillMaxHeight()
                        .width(1.dp)
                ) {}

                Box(modifier = Modifier.weight(1f)) {
                    val activeId = selectedChatId
                    if (activeId != null) {
                        val chatFlow = remember(activeId) { viewModel.observeChat(activeId) }
                        val messagesFlow = remember(activeId) { viewModel.observeMessages(activeId) }
                        val chatState by chatFlow.collectAsStateWithLifecycle(initialValue = UiState.Loading)
                        val messagesState by messagesFlow.collectAsStateWithLifecycle(initialValue = UiState.Loading)

                        ChatScreen(
                            currentUserId = currentUserId,
                            chatState = chatState,
                            messagesState = messagesState,
                            replyTarget = replyTarget,
                            isOnline = isOnline,
                            notificationSoundEnabled = notificationSoundEnabled,
                            showBackButton = false,
                            onBack = { viewModel.selectChat(null) },
                            onToggleNotificationSound = toggleNotificationSound,
                            onSendMessage = viewModel::sendMessage,
                            onSendVoiceMessage = viewModel::sendVoiceMessage,
                            onDraftChanged = viewModel::onDraftChanged,
                            onClearTyping = viewModel::clearTyping,
                            onMarkChatRead = viewModel::markChatRead,
                            onSetReplyTarget = viewModel::setReplyTarget,
                            onToggleReaction = viewModel::toggleReaction,
                            onCopyMessage = { msgText -> copyText("message", msgText) },
                            onDeleteMessage = viewModel::deleteMessage,
                            onDeleteChat = { viewModel.deleteChat(activeId) }
                        )
                    } else {
                        EmptyDetailPlaceholder()
                    }
                }
            }
        } else {
            val navController = rememberNavController()

            NavHost(
                navController = navController,
                startDestination = ROUTE_HOME
            ) {
                composable(ROUTE_HOME) {
                    HomeScreen(
                        currentUserId = currentUserId,
                        profileState = profileState,
                        dashboardMessagesState = dashboardMessagesState,
                        dashboardReplyTarget = dashboardReplyTarget,
                        chatsState = chatsState,
                        statusesState = statusesState,
                        searchQuery = searchQuery,
                        isOnline = isOnline,
                        notificationSoundEnabled = notificationSoundEnabled,
                        actionError = actionError,
                        selectedChatId = null,
                        snackbarHostState = snackbarHostState,
                        onSearchQueryChange = viewModel::onSearchQueryChange,
                        onToggleNotificationSound = toggleNotificationSound,
                        onSendDashboardMessage = viewModel::sendDashboardMessage,
                        onSendDashboardVoiceMessage = viewModel::sendDashboardVoiceMessage,
                        onSetDashboardReplyTarget = viewModel::setDashboardReplyTarget,
                        onToggleDashboardReaction = viewModel::toggleDashboardReaction,
                        onCopyMessage = { msgText -> copyText("message", msgText) },
                        onDeleteDashboardMessage = viewModel::deleteDashboardMessage,
                        onCopyCode = copyCode,
                        onShareCode = shareCode,
                        onOpenAddFriend = { showAddFriendDialog = true },
                        onOpenPostStatus = { showPostStatusDialog = true },
                        onSelectStatus = { viewingStatus = it },
                        onOpenChat = { chatId ->
                            viewModel.selectChat(chatId)
                            navController.navigate("chat/${Uri.encode(chatId)}")
                        },
                        onOpenProfileEditor = { showProfileDialog = true },
                        onOpenHowItWorks = { showHowItWorksDialog = true },
                        onDismissError = viewModel::clearError
                    )
                }

                composable(
                    route = ROUTE_CHAT,
                    arguments = listOf(navArgument("chatId") { type = NavType.StringType })
                ) { backStackEntry ->
                    val chatId = Uri.decode(backStackEntry.arguments?.getString("chatId").orEmpty())
                    val chatFlow = remember(chatId) { viewModel.observeChat(chatId) }
                    val messagesFlow = remember(chatId) { viewModel.observeMessages(chatId) }
                    val chatState by chatFlow.collectAsStateWithLifecycle(initialValue = UiState.Loading)
                    val messagesState by messagesFlow.collectAsStateWithLifecycle(initialValue = UiState.Loading)

                    DisposableEffect(chatId) {
                        viewModel.selectChat(chatId)
                        onDispose { viewModel.selectChat(null) }
                    }

                    ChatScreen(
                        currentUserId = currentUserId,
                        chatState = chatState,
                        messagesState = messagesState,
                        replyTarget = replyTarget,
                        isOnline = isOnline,
                        notificationSoundEnabled = notificationSoundEnabled,
                        showBackButton = true,
                        onBack = { navController.popBackStack() },
                        onToggleNotificationSound = toggleNotificationSound,
                        onSendMessage = viewModel::sendMessage,
                        onSendVoiceMessage = viewModel::sendVoiceMessage,
                        onDraftChanged = viewModel::onDraftChanged,
                        onClearTyping = viewModel::clearTyping,
                        onMarkChatRead = viewModel::markChatRead,
                        onSetReplyTarget = viewModel::setReplyTarget,
                        onToggleReaction = viewModel::toggleReaction,
                        onCopyMessage = { msgText -> copyText("message", msgText) },
                        onDeleteMessage = viewModel::deleteMessage,
                        onDeleteChat = {
                            viewModel.deleteChat(chatId) {
                                navController.popBackStack()
                            }
                        }
                    )
                }
            }

            if (showAddFriendDialog) {
                AddFriendDialog(
                    isBusy = isBusy,
                    onDismiss = { showAddFriendDialog = false },
                    onSubmitCode = { code ->
                        viewModel.addFriendByCode(code) { chatId ->
                            showAddFriendDialog = false
                            navController.navigate("chat/${Uri.encode(chatId)}")
                        }
                    }
                )
            }
        }

        if (isTwoPane && showAddFriendDialog) {
            AddFriendDialog(
                isBusy = isBusy,
                onDismiss = { showAddFriendDialog = false },
                onSubmitCode = { code ->
                    viewModel.addFriendByCode(code) {
                        showAddFriendDialog = false
                    }
                }
            )
        }
    }

    val currentProfile = (profileState as? UiState.Success)?.data
    if (currentProfile != null && !currentProfile.chatNameChosen && !showProfileDialog) {
        CreateChatNameDialog(
            profile = currentProfile,
            onSave = { name, about, colorIdx ->
                viewModel.updateProfile(name, about, colorIdx)
            }
        )
    }

    if (showProfileDialog && currentProfile != null) {
        EditProfileDialog(
            profile = currentProfile,
            notificationSoundEnabled = notificationSoundEnabled,
            onNotificationSoundChanged = { viewModel.setNotificationSoundEnabled(it) },
            notificationVibrateEnabled = notificationVibrateEnabled,
            onNotificationVibrateChanged = { viewModel.setNotificationVibrateEnabled(it) },
            onDismiss = { showProfileDialog = false },
            onSave = { name, about, colorIdx ->
                viewModel.updateProfile(name, about, colorIdx)
                showProfileDialog = false
            },
            onSignOut = {
                showProfileDialog = false
                signOut(credentialManager = credentialManager, scope = scope)
            }
        )
    }

    if (showPostStatusDialog) {
        PostStatusDialog(
            isBusy = isBusy,
            onDismiss = { showPostStatusDialog = false },
            onPost = { text, bgColorIndex ->
                viewModel.postStatus(text, bgColorIndex) {
                    showPostStatusDialog = false
                }
            }
        )
    }

    val activeStatus = viewingStatus
    if (activeStatus != null) {
        StatusViewerDialog(
            status = activeStatus,
            isMine = activeStatus.authorId == currentUserId,
            onDismiss = { viewingStatus = null },
            onDelete = {
                viewModel.deleteStatus(activeStatus.id) {
                    viewingStatus = null
                }
            }
        )
    }

    if (showHowItWorksDialog) {
        HowItWorksDialog(
            onDismiss = { showHowItWorksDialog = false },
            onShareCode = {
                showHowItWorksDialog = false
                currentProfile?.shareCode?.let(shareCode)
            }
        )
    }
}

@Composable
private fun EmptyDetailPlaceholder() {
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                imageVector = Icons.Rounded.Public,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(48.dp)
            )
            HorizontalDivider(modifier = Modifier.width(64.dp).padding(vertical = 12.dp))
            Text(
                text = "Pick a private chat or use the Dashboard",
                style = MaterialTheme.typography.titleLarge
            )
            Text(
                text = "Message everyone on the left Dashboard tab, or select any private chat to open it here.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp)
            )
        }
    }
}
