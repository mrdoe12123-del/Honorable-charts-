package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.rounded.ChatBubble
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DonutLarge
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsOff
import androidx.compose.material.icons.rounded.PersonAdd
import androidx.compose.material.icons.rounded.QrCode2
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.firebase.ChatThread
import com.example.data.firebase.DashboardCall
import com.example.data.firebase.DashboardMessage
import com.example.data.firebase.StatusUpdate
import com.example.data.firebase.UserProfile
import com.example.ui.UiState
import com.example.ui.components.ChatsTabContent
import com.example.ui.components.ConnectTabContent
import com.example.ui.components.DashboardTabContent
import com.example.ui.components.OngoingCallBanner
import com.example.ui.components.PeerAvatar
import com.example.ui.components.UpdatesTabContent
import com.example.ui.components.VoiceAssistantTabContent
import com.example.ui.theme.LocalAirChatColors

enum class HomeTab {
    DASHBOARD, CHATS, UPDATES, CONNECT, ASSISTANT
}

@Composable
fun HomeScreen(
    currentUserId: String,
    profileState: UiState<UserProfile?>,
    dashboardMessagesState: UiState<List<DashboardMessage>>,
    dashboardReplyTarget: DashboardMessage?,
    globalCallState: UiState<DashboardCall?>,
    chatsState: UiState<List<ChatThread>>,
    statusesState: UiState<List<StatusUpdate>>,
    searchQuery: String,
    isOnline: Boolean,
    isCallBusy: Boolean,
    notificationSoundEnabled: Boolean,
    actionError: String?,
    selectedChatId: String?,
    snackbarHostState: SnackbarHostState,
    onSearchQueryChange: (String) -> Unit,
    onToggleNotificationSound: () -> Unit,
    onStartOrJoinCall: (String) -> Unit,
    onSendDashboardMessage: (String) -> Unit,
    onSendDashboardVoiceMessage: (String, Int, List<Int>) -> Unit,
    onSetDashboardReplyTarget: (DashboardMessage?) -> Unit,
    onToggleDashboardReaction: (DashboardMessage, String) -> Unit,
    onCopyMessage: (String) -> Unit,
    onDeleteDashboardMessage: (String) -> Unit,
    onCopyCode: (String) -> Unit,
    onShareCode: (String) -> Unit,
    onOpenAddFriend: () -> Unit,
    onOpenPostStatus: () -> Unit,
    onSelectStatus: (StatusUpdate) -> Unit,
    onOpenChat: (String) -> Unit,
    onOpenProfileEditor: () -> Unit,
    onOpenHowItWorks: () -> Unit,
    onDismissError: () -> Unit,
    modifier: Modifier = Modifier
) {
    val profile = (profileState as? UiState.Success)?.data
    val activeCall = (globalCallState as? UiState.Success)?.data
    var activeTab by rememberSaveable { mutableStateOf(HomeTab.DASHBOARD) }

    val unreadTotal = (chatsState as? UiState.Success)?.data
        ?.count { it.myUnreadCount(currentUserId) > 0 } ?: 0
    val statusCount = (statusesState as? UiState.Success)?.data?.size ?: 0

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            contentWindowInsets = WindowInsets.safeDrawing,
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            floatingActionButton = {
                when (activeTab) {
                    HomeTab.DASHBOARD -> Unit
                    HomeTab.CHATS -> {
                        FloatingActionButton(
                            onClick = onOpenAddFriend,
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.testTag("fab_add_friend")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PersonAdd,
                                contentDescription = stringResource(R.string.action_add_friend)
                            )
                        }
                    }
                    HomeTab.UPDATES -> {
                        FloatingActionButton(
                            onClick = onOpenPostStatus,
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.testTag("fab_post_status")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = stringResource(R.string.action_post_status)
                            )
                        }
                    }
                    HomeTab.CONNECT -> Unit
                    HomeTab.ASSISTANT -> Unit
                }
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 3.dp
                    ) {
                        HomeNavBarItems(
                            activeTab = activeTab,
                            unreadTotal = unreadTotal,
                            statusCount = statusCount,
                            onSelectTab = { activeTab = it }
                        )
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.fillMaxHeight()
                    ) {
                        HomeNavRailItems(
                            activeTab = activeTab,
                            unreadTotal = unreadTotal,
                            statusCount = statusCount,
                            onSelectTab = { activeTab = it }
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    HomeTopHeader(
                        profile = profile,
                        isOnline = isOnline,
                        notificationSoundEnabled = notificationSoundEnabled,
                        onToggleNotificationSound = onToggleNotificationSound,
                        onOpenHowItWorks = onOpenHowItWorks,
                        onOpenProfileEditor = onOpenProfileEditor
                    )

                    AnimatedVisibility(visible = activeCall?.isOngoing() == true) {
                        if (activeCall != null) {
                            OngoingCallBanner(
                                call = activeCall,
                                isBusy = isCallBusy,
                                onJoinCall = { onStartOrJoinCall(activeCall.callType) }
                            )
                        }
                    }

                    AnimatedVisibility(visible = !actionError.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.tertiaryContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = actionError.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(
                                    onClick = onDismissError,
                                    modifier = Modifier
                                        .size(36.dp)
                                        .testTag("dismiss_error_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Dismiss",
                                        tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }

                    when (activeTab) {
                        HomeTab.DASHBOARD -> DashboardTabContent(
                            currentUserId = currentUserId,
                            profile = profile,
                            messagesState = dashboardMessagesState,
                            replyTarget = dashboardReplyTarget,
                            activeCall = activeCall,
                            isCallBusy = isCallBusy,
                            isOnline = isOnline,
                            onStartOrJoinCall = onStartOrJoinCall,
                            onSendMessage = onSendDashboardMessage,
                            onSendVoiceMessage = onSendDashboardVoiceMessage,
                            onSetReplyTarget = onSetDashboardReplyTarget,
                            onToggleReaction = onToggleDashboardReaction,
                            onCopyMessage = onCopyMessage,
                            onDeleteMessage = onDeleteDashboardMessage,
                            onOpenProfileEditor = onOpenProfileEditor,
                            modifier = Modifier.weight(1f)
                        )
                        HomeTab.CHATS -> ChatsTabContent(
                            currentUserId = currentUserId,
                            chatsState = chatsState,
                            searchQuery = searchQuery,
                            isOnline = isOnline,
                            selectedChatId = selectedChatId,
                            onSearchQueryChange = onSearchQueryChange,
                            onOpenChat = onOpenChat,
                            onOpenAddFriend = onOpenAddFriend,
                            modifier = Modifier.weight(1f)
                        )
                        HomeTab.UPDATES -> UpdatesTabContent(
                            currentUserId = currentUserId,
                            profile = profile,
                            statusesState = statusesState,
                            onOpenPostStatus = onOpenPostStatus,
                            onSelectStatus = onSelectStatus,
                            modifier = Modifier.weight(1f)
                        )
                        HomeTab.CONNECT -> ConnectTabContent(
                            profile = profile,
                            isOnline = isOnline,
                            onCopyCode = onCopyCode,
                            onShareCode = onShareCode,
                            onAddFriendClick = onOpenAddFriend,
                            modifier = Modifier.weight(1f)
                        )
                        HomeTab.ASSISTANT -> VoiceAssistantTabContent(
                            currentUserId = currentUserId,
                            onCopyText = onCopyMessage,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeTopHeader(
    profile: UserProfile?,
    isOnline: Boolean,
    notificationSoundEnabled: Boolean,
    onToggleNotificationSound: () -> Unit,
    onOpenHowItWorks: () -> Unit,
    onOpenProfileEditor: () -> Unit
) {
    val extendedColors = LocalAirChatColors.current
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 1.dp
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (isOnline) stringResource(R.string.tagline_cloud)
                        else stringResource(R.string.status_cloud_offline),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (isOnline) MaterialTheme.colorScheme.onSurfaceVariant
                        else MaterialTheme.colorScheme.tertiary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Surface(
                        onClick = onToggleNotificationSound,
                        shape = CircleShape,
                        color = if (notificationSoundEnabled) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceVariant,
                        border = BorderStroke(1.dp, extendedColors.cardBorder),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("notification_sound_toggle")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = if (notificationSoundEnabled) Icons.Rounded.NotificationsActive
                                else Icons.Rounded.NotificationsOff,
                                contentDescription = stringResource(R.string.cd_toggle_notification_sound),
                                tint = if (notificationSoundEnabled) MaterialTheme.colorScheme.onPrimaryContainer
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = stringResource(
                                    if (notificationSoundEnabled) R.string.notification_sound_on
                                    else R.string.notification_sound_off
                                ),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (notificationSoundEnabled) MaterialTheme.colorScheme.onPrimaryContainer
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1
                            )
                        }
                    }

                    IconButton(
                        onClick = onOpenHowItWorks,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("how_it_works_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.HelpOutline,
                            contentDescription = stringResource(R.string.cd_how_it_works),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Surface(
                        onClick = onOpenProfileEditor,
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.background,
                        border = BorderStroke(1.dp, extendedColors.cardBorder),
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("profile_settings_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(start = 5.dp, end = 10.dp, top = 5.dp, bottom = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            PeerAvatar(
                                name = profile?.displayName ?: "Me",
                                colorIndex = profile?.avatarColorIndex?.toInt() ?: 0,
                                isOnline = isOnline,
                                size = 30.dp
                            )
                            Text(
                                text = profile?.displayName ?: "Profile",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
            HorizontalDivider(thickness = 0.5.dp, color = extendedColors.cardBorder)
        }
    }
}

@Composable
private fun RowScope.HomeNavBarItems(
    activeTab: HomeTab,
    unreadTotal: Int,
    statusCount: Int,
    onSelectTab: (HomeTab) -> Unit
) {
    val entries = listOf(
        Triple(HomeTab.DASHBOARD, stringResource(R.string.tab_dashboard), Icons.Rounded.Groups),
        Triple(HomeTab.CHATS, stringResource(R.string.tab_chats), Icons.Rounded.ChatBubble),
        Triple(HomeTab.UPDATES, stringResource(R.string.tab_status), Icons.Rounded.DonutLarge),
        Triple(HomeTab.CONNECT, stringResource(R.string.tab_connect), Icons.Rounded.QrCode2),
        Triple(HomeTab.ASSISTANT, stringResource(R.string.tab_assistant), Icons.Rounded.RecordVoiceOver)
    )
    entries.forEach { (tab, label, icon) ->
        val badgeCount = when (tab) {
            HomeTab.DASHBOARD -> 0
            HomeTab.CHATS -> unreadTotal
            HomeTab.UPDATES -> statusCount
            HomeTab.CONNECT -> 0
            HomeTab.ASSISTANT -> 0
        }
        NavigationBarItem(
            selected = activeTab == tab,
            onClick = { onSelectTab(tab) },
            icon = { NavTabIcon(icon = icon, label = label, badgeCount = badgeCount) },
            label = {
                Text(
                    text = label,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            },
            modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}")
        )
    }
}

@Composable
private fun HomeNavRailItems(
    activeTab: HomeTab,
    unreadTotal: Int,
    statusCount: Int,
    onSelectTab: (HomeTab) -> Unit
) {
    val entries = listOf(
        Triple(HomeTab.DASHBOARD, stringResource(R.string.tab_dashboard), Icons.Rounded.Groups),
        Triple(HomeTab.CHATS, stringResource(R.string.tab_chats), Icons.Rounded.ChatBubble),
        Triple(HomeTab.UPDATES, stringResource(R.string.tab_status), Icons.Rounded.DonutLarge),
        Triple(HomeTab.CONNECT, stringResource(R.string.tab_connect), Icons.Rounded.QrCode2),
        Triple(HomeTab.ASSISTANT, stringResource(R.string.tab_assistant), Icons.Rounded.RecordVoiceOver)
    )
    entries.forEach { (tab, label, icon) ->
        val badgeCount = when (tab) {
            HomeTab.DASHBOARD -> 0
            HomeTab.CHATS -> unreadTotal
            HomeTab.UPDATES -> statusCount
            HomeTab.CONNECT -> 0
            HomeTab.ASSISTANT -> 0
        }
        NavigationRailItem(
            selected = activeTab == tab,
            onClick = { onSelectTab(tab) },
            icon = { NavTabIcon(icon = icon, label = label, badgeCount = badgeCount) },
            label = {
                Text(
                    text = label,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            },
            modifier = Modifier.testTag("nav_tab_${tab.name.lowercase()}")
        )
    }
}

@Composable
private fun NavTabIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    badgeCount: Int
) {
    if (badgeCount > 0) {
        BadgedBox(
            badge = {
                Badge { Text(if (badgeCount > 99) "99+" else badgeCount.toString()) }
            }
        ) {
            Icon(imageVector = icon, contentDescription = label)
        }
    } else {
        Icon(imageVector = icon, contentDescription = label)
    }
}
