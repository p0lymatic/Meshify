package com.polymatic.meshify.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.nestedscroll.nestedScroll
import com.polymatic.meshify.debug.DebugEntry
import com.polymatic.meshify.mesh.Channel
import com.polymatic.meshify.mesh.Contact
import com.polymatic.meshify.mesh.MeshProtocol
import com.polymatic.meshify.mesh.NodeInfo
import com.polymatic.meshify.mesh.TextCompressionMode
import com.polymatic.meshify.ui.MeshUiState
import com.polymatic.meshify.ui.NodeAvatar
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.animateColorAsState
import com.polymatic.meshify.ui.ChatSort
import com.polymatic.meshify.ui.ChannelSort
import com.polymatic.meshify.ui.uiText
import kotlinx.coroutines.launch
import kotlin.math.abs

// ── Stub tabs ──────────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChannelsTab(
    state: MeshUiState,
    onOpenChannel: (Channel) -> Unit,
    onAddChannel: (Int, String, String) -> Unit,
    onDeleteChannel: (Int) -> Unit,
    onTogglePinned: (Int) -> Unit,
    onMoveChannel: (Int, Int) -> Unit,
    onSetChannelSort: (ChannelSort) -> Unit,
) {
    val activeChannels = state.channels.filter { !it.isEmpty }
    var showAddDialog by remember { mutableStateOf(false) }
    var showQrScanner by remember { mutableStateOf(false) }
    var editingChannel by remember { mutableStateOf<Channel?>(null) }
    var pendingDelete by remember { mutableStateOf<Channel?>(null) }
    var showSortMenu by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val nextFreeIndex = state.channels.firstOrNull { it.isEmpty }?.index ?: -1
    val noFreeSlotsMessage = uiText("Все 8 слотов каналов заняты", "All 8 channel slots are occupied")

    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            TopAppBar(
                title = { Text(uiText("Каналы", "Channels"), fontWeight = FontWeight.Bold) },
                scrollBehavior = scrollBehavior,
                actions = {
                    Box {
                        IconButton(onClick = { showSortMenu = true }) { Icon(Icons.Rounded.Sort, uiText("Сортировка каналов", "Sort channels")) }
                        DropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false }) {
                            ChannelSort.entries.forEach { sort ->
                                DropdownMenuItem(
                                    text = { Text(channelSortLabel(sort)) },
                                    onClick = { onSetChannelSort(sort); showSortMenu = false },
                                    leadingIcon = { Icon(channelSortIcon(sort), null) },
                                    trailingIcon = { if (state.channelSort == sort) Icon(Icons.Rounded.Check, null) },
                                )
                            }
                        }
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    if (nextFreeIndex >= 0) {
                        editingChannel = null
                        showAddDialog = true
                    } else {
                        scope.launch { snackbarHostState.showSnackbar(noFreeSlotsMessage) }
                    }
                },
                containerColor = MaterialTheme.colorScheme.primaryContainer,
            ) {
                Icon(Icons.Rounded.Add, uiText("Добавить канал", "Add channel"))
            }
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, top = 4.dp, end = 16.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (activeChannels.isEmpty()) {
                    item { EmptyListLabel(uiText("Каналов пока нет", "No channels yet")) }
                }
                items(activeChannels, key = { it.index }) { channel ->
                    ChannelCard(
                        channel = channel,
                        lastMessage = state.channelMessages[channel.index]?.maxByOrNull { it.timestamp },
                        unreadCount = state.channelUnread[channel.index] ?: 0,
                        onOpenChannel = onOpenChannel,
                        onTogglePinned = { onTogglePinned(channel.index) },
                        onEdit = { editingChannel = channel; showAddDialog = true },
                        onDelete = { pendingDelete = channel },
                        onMove = { direction -> onMoveChannel(channel.index, direction) },
                    )
                }
                item { Spacer(Modifier.height(72.dp)) }
            }
        }
    }

    if (showAddDialog) {
        AddChannelDialog(
            initialChannel = editingChannel,
            defaultIndex = nextFreeIndex.coerceAtLeast(0),
            onDismiss = { showAddDialog = false; editingChannel = null },
            onAdd = { index, name, psk ->
                onAddChannel(index, name, psk)
                editingChannel = null
            },
            onScanQr = {
                showAddDialog = false
                editingChannel = null
                showQrScanner = true
            }
        )
    }

    if (showQrScanner) {
        QrChannelScanner(
            defaultIndex = nextFreeIndex,
            onDismiss = { showQrScanner = false },
            onScanned = { index, name, psk ->
                onAddChannel(index, name, psk)
                showQrScanner = false
                scope.launch { snackbarHostState.showSnackbar("Канал $name добавлен в слот $index") }
            }
        )
    }

    pendingDelete?.let { channel ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            icon = { Icon(Icons.Rounded.DeleteOutline, null) },
            title = { Text(uiText("Удалить #${channel.name}?", "Delete #${channel.name}?")) },
            text = { Text(uiText("Канал будет удалён из слота ${channel.index}. История сообщений и непрочитанные будут очищены.", "The channel will be removed from slot ${channel.index}. Its message history and unread count will be cleared.")) },
            confirmButton = {
                Button(
                    onClick = { onDeleteChannel(channel.index); pendingDelete = null },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                ) { Text(uiText("Удалить", "Delete")) }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text(uiText("Отмена", "Cancel")) } },
        )
    }

}

@Composable
private fun ChannelCard(
    channel: Channel,
    lastMessage: com.polymatic.meshify.mesh.ChannelMessage?,
    unreadCount: Int,
    onOpenChannel: (Channel) -> Unit,
    onTogglePinned: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onMove: (Int) -> Unit,
) {
    var showMenu by remember { mutableStateOf(false) }
    var dragOffsetPx by remember(channel.index) { mutableFloatStateOf(0f) }
    var dragging by remember(channel.index) { mutableStateOf(false) }
    val hapticFeedback = LocalHapticFeedback.current
    Card(
        shape = MaterialTheme.shapes.medium,
        modifier = Modifier
            .graphicsLayer {
                translationY = dragOffsetPx
                scaleX = if (dragging) 1.015f else 1f
                scaleY = if (dragging) 1.015f else 1f
                shadowElevation = if (dragging) 16.dp.toPx() else 0f
            }
            .clickable { onOpenChannel(channel) }
            .pointerInput(channel.index) {
                val threshold = 54.dp.toPx()
                detectDragGesturesAfterLongPress(
                    onDragStart = {
                        dragging = true
                        hapticFeedback.performHapticFeedback(HapticFeedbackType.LongPress)
                    },
                    onDragCancel = { dragging = false; dragOffsetPx = 0f },
                    onDragEnd = { dragging = false; dragOffsetPx = 0f },
                    onDrag = { change, amount ->
                        change.consume()
                        dragOffsetPx += amount.y
                        if (abs(dragOffsetPx) >= threshold) {
                            onMove(if (dragOffsetPx < 0f) -1 else 1)
                            dragOffsetPx = 0f
                        }
                    },
                )
            },
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NodeAvatar(channel.name, channel.name, channel = true)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(channel.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    if (channel.pinned) {
                        Spacer(Modifier.width(6.dp))
                        Icon(Icons.Rounded.PushPin, uiText("Закреплён", "Pinned"), Modifier.size(15.dp), tint = MaterialTheme.colorScheme.primary)
                    }
                }
                if (lastMessage != null) {
                    Text(
                        "${lastMessage.senderName}: ${builtInStickerFromWireText(lastMessage.text)?.name ?: lastMessage.text}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    )
                } else {
                    Text(
                        "Channel ${channel.index}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (unreadCount > 0) Badge { Text(if (unreadCount > 99) "99+" else unreadCount.toString()) }
            Icon(Icons.Rounded.DragHandle, uiText("Удерживайте для перемещения", "Long-press to reorder"), Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = .65f))
            Box {
                IconButton(onClick = { showMenu = true }) { Icon(Icons.Rounded.MoreVert, uiText("Действия с каналом", "Channel actions")) }
                DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                    DropdownMenuItem(
                        text = { Text(if (channel.pinned) uiText("Открепить", "Unpin") else uiText("Закрепить", "Pin")) },
                        onClick = { showMenu = false; onTogglePinned() },
                        leadingIcon = { Icon(if (channel.pinned) Icons.Rounded.PushPin else Icons.Rounded.PushPin, null) },
                    )
                    DropdownMenuItem(
                        text = { Text(uiText("Изменить", "Edit")) },
                        onClick = { showMenu = false; onEdit() },
                        leadingIcon = { Icon(Icons.Rounded.Edit, null) },
                    )
                    if (channel.index != 0) {
                        HorizontalDivider()
                        DropdownMenuItem(
                            text = { Text(uiText("Удалить", "Delete"), color = MaterialTheme.colorScheme.error) },
                            onClick = { showMenu = false; onDelete() },
                            leadingIcon = { Icon(Icons.Rounded.DeleteOutline, null, tint = MaterialTheme.colorScheme.error) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun channelSortLabel(sort: ChannelSort): String = when (sort) {
    ChannelSort.Custom -> uiText("Мой порядок", "Custom order")
    ChannelSort.RecentMessages -> uiText("Новые сообщения", "Newest messages")
    ChannelSort.Unread -> uiText("Сначала непрочитанные", "Unread first")
    ChannelSort.Name -> uiText("По имени", "Name")
    ChannelSort.Slot -> uiText("По слоту ноды", "Node slot")
}

private fun channelSortIcon(sort: ChannelSort): ImageVector = when (sort) {
    ChannelSort.Custom -> Icons.Rounded.DragHandle
    ChannelSort.RecentMessages -> Icons.Rounded.Schedule
    ChannelSort.Unread -> Icons.Rounded.MarkChatUnread
    ChannelSort.Name -> Icons.Rounded.SortByAlpha
    ChannelSort.Slot -> Icons.Rounded.Tag
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MessagesTab(
    state: MeshUiState,
    onOpenChat: (Contact) -> Unit,
    onSetChatSort: (ChatSort) -> Unit,
    onOpenChannel: (Channel) -> Unit,
    onBrowseChannels: () -> Unit,
) {
    var showSortMenu by remember { mutableStateOf(false) }
    val chatContacts = state.contacts.filter { it.type == com.polymatic.meshify.mesh.ContactType.Chat }.sortedWith(
        when (state.chatSort) {
            ChatSort.RecentMessages -> compareByDescending<Contact> { state.messages[it.publicKey]?.maxOfOrNull { message -> message.timestamp } ?: 0L }
            ChatSort.Unread -> compareByDescending<Contact> { state.contactUnread[it.publicKey] ?: 0 }
            ChatSort.Name -> compareBy<Contact> { it.name.lowercase() }
        }.thenBy { it.name.lowercase() },
    )
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    Column(Modifier.fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection)) {
        TopAppBar(
            title = { Text(uiText("Чаты", "Chats"), fontWeight = FontWeight.Bold) },
            scrollBehavior = scrollBehavior,
            actions = {
                Box {
                    if (chatContacts.size > 1) IconButton(onClick = { showSortMenu = true }) {
                        Icon(Icons.Rounded.Sort, uiText("Сортировка чатов", "Sort chats"))
                    }
                    DropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false }) {
                        ChatSort.entries.forEach { sort ->
                            DropdownMenuItem(
                                text = { Text(chatSortLabel(sort)) },
                                onClick = { onSetChatSort(sort); showSortMenu = false },
                                trailingIcon = { if (state.chatSort == sort) Icon(Icons.Rounded.Check, null) },
                            )
                        }
                    }
                }
            },
        )
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (chatContacts.isEmpty()) {
                item {
                    Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.primaryContainer) {
                        Column(Modifier.fillMaxWidth().padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.primary) {
                                Icon(Icons.Rounded.Forum, null, Modifier.padding(12.dp).size(28.dp))
                            }
                            Text(uiText("Личные сообщения", "Direct messages"),
                                style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                            Text(uiText("Когда нода обнаружит собеседников, они появятся здесь. Выберите имя, чтобы начать переписку.",
                                "People discovered by your node will appear here. Tap a name to start a conversation."),
                                style = MaterialTheme.typography.bodyMedium)
                            Button(onClick = onBrowseChannels, shapes = ButtonDefaults.shapes()) {
                                Icon(Icons.Rounded.Tag, null)
                                Spacer(Modifier.width(8.dp))
                                Text(uiText("Открыть каналы", "Browse channels"))
                            }
                        }
                    }
                }
                val available = state.channels.filterNot { it.isEmpty }
                    .sortedByDescending { state.channelMessages[it.index]?.lastOrNull()?.timestamp ?: 0L }
                if (available.isNotEmpty()) item {
                    Text(uiText("Доступные каналы", "Available channels"), Modifier.padding(start = 4.dp, top = 12.dp),
                        style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
                items(available, key = { it.index }) { channel ->
                    val latest = state.channelMessages[channel.index]?.lastOrNull()
                    Surface(onClick = { onOpenChannel(channel) }, color = MaterialTheme.colorScheme.surfaceContainer,
                        shape = MaterialTheme.shapes.large) {
                        Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            NodeAvatar(channel.name, channel.name, channel = true)
                            Column(Modifier.weight(1f)) {
                                Text(channel.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                latest?.let {
                                    Text(builtInStickerFromWireText(it.text)?.name ?: it.text, maxLines = 1,
                                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            Icon(Icons.Rounded.ChevronRight, null)
                        }
                    }
                }
            }
            items(chatContacts, key = { it.publicKey }) { contact ->
                val messageList = state.messages[contact.publicKey] ?: emptyList()
                val lastMessage = messageList.lastOrNull()
                DirectMessageCard(contact, lastMessage, state.contactUnread[contact.publicKey] ?: 0, onOpenChat)
            }
        }
    }
}

@Composable
private fun EmptyListLabel(text: String) {
    Text(
        text,
        modifier = Modifier.padding(vertical = 24.dp),
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun chatSortLabel(sort: ChatSort): String = when (sort) {
    ChatSort.RecentMessages -> uiText("Недавние сообщения", "Recent messages")
    ChatSort.Unread -> uiText("Непрочитанные", "Unread")
    ChatSort.Name -> uiText("По имени", "Name")
}

@Composable
private fun DirectMessageCard(contact: Contact, lastMessage: com.polymatic.meshify.mesh.Message?, unreadCount: Int, onOpenChat: (Contact) -> Unit) {
    Card(onClick = { onOpenChat(contact) }, shape = MaterialTheme.shapes.medium) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NodeAvatar(contact.name, contact.publicKey)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    contact.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                )
                if (lastMessage != null) {
                    Text(
                        builtInStickerFromWireText(lastMessage.text)?.name?.let { "✦ $it" } ?: lastMessage.text,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                    )
                } else {
                    Text(
                        "Сообщений пока нет",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            if (unreadCount > 0) Badge { Text(if (unreadCount > 99) "99+" else unreadCount.toString()) }
            Spacer(Modifier.width(8.dp))
            if (lastMessage != null) Text(
                java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault()).format(java.util.Date(lastMessage.timestamp)),
                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun MapTab() {
    StubScreen(Icons.Rounded.Map, "Карта", "Карта нод появится в следующей версии")
}

@Composable
private fun StubScreen(icon: ImageVector, title: String, subtitle: String) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(icon, null, Modifier.size(72.dp), tint = MaterialTheme.colorScheme.primary.copy(alpha = .5f))
        Spacer(Modifier.height(16.dp))
        Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(6.dp))
        Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

// ── Settings tab ───────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsTab(
    state: MeshUiState,
    onDisconnect: () -> Unit,
    onClearDebugLog: () -> Unit,
    onShowDebugLog: () -> Unit,
    onMonetChanged: (Boolean) -> Unit,
    onLanguageChanged: (String) -> Unit,
    onSetNodeName: (String) -> Unit,
    onSendSelfAdvert: (Boolean) -> Unit,
    onSetRadioSettings: (Int, Int, Int, Int, Int) -> Unit,
    onSetTextCompression: (TextCompressionMode) -> Unit,
    onOpenFirmwareFlasher: () -> Unit,
) {
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    Column(Modifier.fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection)) {
        TopAppBar(
            title = { Text(uiText("Настройки", "Settings"), fontWeight = FontWeight.Bold) },
            scrollBehavior = scrollBehavior,
        )
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "device") {
                SettingsGroup(uiText("Устройство", "Device"), Icons.Rounded.Router, initiallyExpanded = true) {
                    NodeInfoCard(state.node, onSetNodeName, onSendSelfAdvert, onSetRadioSettings)
                    ConnectionCard(state, onDisconnect)
                }
            }
            item(key = "app") {
                SettingsGroup(uiText("Приложение", "App"), Icons.Rounded.Tune, initiallyExpanded = true) {
                    ThemeCard(state.theme.useMonet, state.theme.languageTag, onMonetChanged, onLanguageChanged)
                    ClientSpecificCard(state.clientSpecific.textCompression, onSetTextCompression)
                }
            }
            item {
                SettingsGroup(uiText("Обслуживание", "Maintenance"), Icons.Rounded.Build) {
                    Card(
                        onClick = onOpenFirmwareFlasher,
                        shape = MaterialTheme.shapes.medium,
                    ) {
                        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                Modifier.size(44.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
                                contentAlignment = Alignment.Center,
                            ) { Icon(Icons.Rounded.Memory, null, tint = MaterialTheme.colorScheme.onPrimaryContainer) }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(uiText("Прошивка ноды", "Node firmware"), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                Text(uiText("ESP32 и nRF52 по USB", "ESP32 and nRF52 over USB"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    DebugCard(state.debugLog.size, onShowDebugLog, onClearDebugLog)
                }
            }
            item {
                SettingsGroup(uiText("О приложении", "About"), Icons.Rounded.Info) { AboutCard() }
            }
            item { Spacer(Modifier.height(32.dp)) }
        }
    }
}

@Composable
private fun SettingsGroup(
    title: String,
    icon: ImageVector,
    initiallyExpanded: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) {
    var expanded by rememberSaveable { mutableStateOf(initiallyExpanded) }
    val motion = MaterialTheme.motionScheme
    val bottom by animateDpAsState(if (expanded) 8.dp else 28.dp, motion.defaultSpatialSpec())
    val rotation by animateFloatAsState(if (expanded) 180f else 0f, motion.defaultSpatialSpec())
    val fill by animateColorAsState(
        if (expanded) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer,
        motion.defaultEffectsSpec(),
    )
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Surface(
            onClick = { expanded = !expanded },
            shape = RoundedCornerShape(28.dp, 28.dp, bottom, bottom),
            color = fill,
            contentColor = if (expanded) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface,
        ) {
            Row(
                Modifier.fillMaxWidth().padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(icon, null)
                Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                Icon(
                    Icons.Rounded.ExpandMore, modifier = Modifier.graphicsLayer { rotationZ = rotation },
                    contentDescription = if (expanded) uiText("Свернуть", "Collapse") else uiText("Развернуть", "Expand"),
                )
            }
        }
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(motion.defaultSpatialSpec()) + fadeIn(motion.defaultEffectsSpec()),
            exit = shrinkVertically(motion.defaultSpatialSpec()) + fadeOut(motion.fastEffectsSpec()),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp), content = content)
        }
    }
}

@Composable
private fun ThemeCard(
    useMonet: Boolean,
    languageTag: String,
    onMonetChanged: (Boolean) -> Unit,
    onLanguageChanged: (String) -> Unit,
) {
    Card(shape = MaterialTheme.shapes.medium) {
        Column(Modifier.fillMaxWidth().padding(8.dp)) {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                ThemeSwitchRow(
                    Icons.Rounded.Palette,
                    uiText("Цвета обоев", "Wallpaper colors"),
                    useMonet,
                    onMonetChanged,
                )
                HorizontalDivider(Modifier.padding(horizontal = 12.dp))
            }
            LanguageRow(languageTag, onLanguageChanged)
        }
    }
}

@Composable
private fun ClientSpecificCard(mode: TextCompressionMode, onModeChanged: (TextCompressionMode) -> Unit) {
    val rowColors = ListItemDefaults.colors(containerColor = Color.Transparent)
    Card(shape = MaterialTheme.shapes.medium) {
        Column(Modifier.fillMaxWidth().padding(vertical = 8.dp).selectableGroup()) {
            ListItem(
                colors = rowColors,
                headlineContent = { Text(uiText("Сжатие исходящих сообщений", "Outgoing message compression"), fontWeight = FontWeight.SemiBold) },
                supportingContent = {
                    Text(
                        uiText(
                            "Заменяет похожие кириллические буквы латинскими и уменьшает размер пакета.",
                            "Replaces look-alike Cyrillic characters with Latin ones to reduce packet size.",
                        ),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
                leadingContent = { Icon(Icons.Rounded.DataObject, null) },
            )
            HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
            TextCompressionMode.entries.forEach { option ->
                val title = when (option) {
                    TextCompressionMode.Off -> uiText("Выключено", "Off")
                    TextCompressionMode.SimilarLatin -> uiText("Meshify: похожие буквы", "Meshify: look-alike letters")
                    TextCompressionMode.MeshCoreOpen -> uiText("MCOA: Cyr2Lat", "MCOA: Cyr2Lat")
                }
                val subtitle = when (option) {
                    TextCompressionMode.Off -> uiText("Отправлять исходный текст", "Send original text")
                    TextCompressionMode.SimilarLatin -> uiText("Совместимая замена базового набора букв", "Compatible replacement using the base character set")
                    TextCompressionMode.MeshCoreOpen -> uiText("Использовать карту Cyr2Lat MCOA", "Use the MCOA Cyr2Lat map")
                }
                ListItem(
                    colors = rowColors,
                    headlineContent = { Text(title) },
                    supportingContent = { Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant) },
                    leadingContent = {
                        RadioButton(selected = mode == option, onClick = null)
                    },
                    modifier = Modifier.selectable(
                        selected = mode == option,
                        role = Role.RadioButton,
                        onClick = { onModeChanged(option) },
                    ),
                )
            }
        }
    }
}

@Composable
private fun LanguageRow(languageTag: String, onLanguageChanged: (String) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Language, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(12.dp))
            Column {
                Text(uiText("Язык", "Language"), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            }
        }
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            SegmentedButton(selected = languageTag == "ru", onClick = { onLanguageChanged("ru") }, shape = SegmentedButtonDefaults.itemShape(0, 2)) { Text("Русский") }
            SegmentedButton(selected = languageTag == "en", onClick = { onLanguageChanged("en") }, shape = SegmentedButtonDefaults.itemShape(1, 2)) { Text("English") }
        }
    }
}

@Composable
private fun ThemeSwitchRow(icon: ImageVector, title: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun SectionHeader(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 4.dp),
    )
}

@Composable
private fun NodeInfoCard(
    node: NodeInfo,
    onSetNodeName: (String) -> Unit,
    onSendSelfAdvert: (Boolean) -> Unit,
    onSetRadioSettings: (Int, Int, Int, Int, Int) -> Unit,
) {
    val clipboard = LocalClipboardManager.current
    var showRenameDialog by remember { mutableStateOf(false) }
    var showRadioDialog by remember { mutableStateOf(false) }
    Card(shape = MaterialTheme.shapes.medium) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Имя", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(node.name ?: "Неизвестно", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                }
                FilledTonalIconButton(onClick = { showRenameDialog = true }) {
                    Icon(Icons.Rounded.Edit, "Переименовать ноду")
                }
            }
            SettingsRow("Модель", node.model ?: "Неизвестно")
            SettingsRow("Прошивка", node.firmware ?: "Неизвестно")
            node.batteryMv?.let { mv ->
                val volts = "%.2f V".format(mv / 1000.0)
                val pct = estimateBatteryPercent(mv)
                SettingsRow("Батарея", "$volts ($pct%)")
            }
            node.frequencyHz?.let { frequency ->
                SettingsRow("Радио", "${"%.3f".format(frequency / 1_000_000.0)} МГц")
            }
            node.txPowerDbm?.let { power ->
                SettingsRow("Мощность TX", "$power дБм${node.maxTxPowerDbm?.let { " / $it" }.orEmpty()}")
            }
            node.publicKey?.let { key ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Публичный ключ", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            "${key.take(16)}…${key.takeLast(8)}",
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        )
                    }
                    IconButton(onClick = { clipboard.setText(AnnotatedString(key)) }) {
                        Icon(Icons.Rounded.ContentCopy, "Скопировать ключ", modifier = Modifier.size(16.dp))
                    }
                }
            }
            HorizontalDivider(Modifier.padding(top = 2.dp), color = MaterialTheme.colorScheme.outlineVariant)
            OutlinedButton(onClick = { showRadioDialog = true }, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Rounded.SettingsInputAntenna, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                Text("Настройки радио")
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(
                    onClick = { onSendSelfAdvert(false) },
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Rounded.NearMe, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Рядом")
                }
                Button(
                    onClick = { onSendSelfAdvert(true) },
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(Icons.Rounded.CellTower, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Flood")
                }
            }
        }
    }
    if (showRenameDialog) {
        RenameNodeDialog(
            initialName = node.name.orEmpty(),
            onDismiss = { showRenameDialog = false },
            onConfirm = {
                onSetNodeName(it)
                showRenameDialog = false
            },
        )
    }
    if (showRadioDialog) {
        RadioSettingsDialog(
            node = node,
            onDismiss = { showRadioDialog = false },
            onConfirm = { frequencyHz, bandwidthHz, spreadingFactor, codingRate, txPowerDbm ->
                onSetRadioSettings(frequencyHz, bandwidthHz, spreadingFactor, codingRate, txPowerDbm)
                showRadioDialog = false
            },
        )
    }
}

@Composable
private fun RenameNodeDialog(initialName: String, onDismiss: () -> Unit, onConfirm: (String) -> Unit) {
    var name by remember(initialName) { mutableStateOf(initialName) }
    val nameBytes = name.trim().encodeToByteArray().size
    val validName = nameBytes in 1..31
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.Edit, null) },
        title = { Text("Переименовать ноду") },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("Имя ноды") },
                supportingText = { Text("$nameBytes / 31 байт") },
                isError = name.isNotBlank() && !validName,
            )
        },
        confirmButton = {
            Button(onClick = { onConfirm(name.trim()) }, enabled = validName) { Text("Сохранить") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Отмена") }
        },
    )
}

@Composable
private fun RadioSettingsDialog(
    node: NodeInfo,
    onDismiss: () -> Unit,
    onConfirm: (Int, Int, Int, Int, Int) -> Unit,
) {
    var frequencyMHz by remember(node.frequencyHz) { mutableStateOf(node.frequencyHz?.let { "%.3f".format(it / 1_000_000.0) } ?: "915.000") }
    var txPower by remember(node.txPowerDbm) { mutableStateOf((node.txPowerDbm ?: 20).toString()) }
    var bandwidthHz by remember(node.bandwidthHz) { mutableIntStateOf(node.bandwidthHz?.takeIf { it in loraBandwidthsHz } ?: 125_000) }
    var spreadingFactor by remember(node.spreadingFactor) { mutableIntStateOf(node.spreadingFactor?.takeIf { it in 5..12 } ?: 7) }
    val initialCodingRate = node.codingRate?.let { if (it <= 4) it + 4 else it }
    var codingRate by remember(initialCodingRate) { mutableIntStateOf(initialCodingRate?.takeIf { it in 5..8 } ?: 5) }
    val frequencyHz = frequencyMHz.replace(',', '.').toDoubleOrNull()
        ?.takeIf { it.isFinite() }
        ?.let { kotlin.math.round(it * 1_000).toInt() }
        ?.takeIf { it in MeshProtocol.radioFrequencyKHz }
        ?.times(1_000)
    val power = txPower.toIntOrNull()
    val maxTxPower = node.maxTxPowerDbm ?: 22
    val validFrequency = frequencyHz != null
    val validPower = power?.let { it in 0..maxTxPower } == true
    val valid = validFrequency && validPower

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Rounded.SettingsInputAntenna, null) },
        title = { Text("Настройки радио") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = frequencyMHz,
                    onValueChange = { frequencyMHz = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Частота (МГц)") },
                    singleLine = true,
                    isError = frequencyMHz.isNotBlank() && !validFrequency,
                    supportingText = { Text("150.000–2147.483 МГц") },
                )
                RadioChoiceRow("Полоса", loraBandwidthsHz, bandwidthHz, { "${it / 1_000.0} кГц" }) { bandwidthHz = it }
                RadioChoiceRow("Коэффициент расширения", (5..12).toList(), spreadingFactor, { "SF$it" }) { spreadingFactor = it }
                RadioChoiceRow("Скорость кодирования", (5..8).toList(), codingRate, { "4/$it" }) { codingRate = it }
                OutlinedTextField(
                    value = txPower,
                    onValueChange = { txPower = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Мощность TX (дБм)") },
                    singleLine = true,
                    isError = txPower.isNotBlank() && !validPower,
                    supportingText = { Text("0-$maxTxPower дБм") },
                )
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(frequencyHz!!, bandwidthHz, spreadingFactor, codingRate, power!!) }, enabled = valid) { Text("Сохранить") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена") } },
    )
}

@Composable
internal fun RadioChoiceRow(label: String, values: List<Int>, selected: Int, labelFor: (Int) -> String, onSelected: (Int) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) {
            Text(label, modifier = Modifier.weight(1f))
            Text(labelFor(selected), color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(6.dp))
            Icon(Icons.Rounded.ArrowDropDown, null)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            values.forEach { value ->
                DropdownMenuItem(
                    text = { Text(labelFor(value)) },
                    onClick = { onSelected(value); expanded = false },
                )
            }
        }
    }
}

internal val loraBandwidthsHz = listOf(7_800, 10_400, 15_600, 20_800, 31_250, 41_700, 62_500, 125_000, 250_000, 500_000)

@Composable
private fun ConnectionCard(state: MeshUiState, onDisconnect: () -> Unit) {
    Card(shape = MaterialTheme.shapes.medium) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val connName = (state.connection as? com.polymatic.meshify.mesh.BleState.Connected)?.name ?: "—"
            SettingsRow("Подключено к", connName)
            state.connectedAddress?.let { SettingsRow("MAC-адрес", it) }
            SettingsRow("Синхронизировано контактов", "${state.contacts.size}")
            Spacer(Modifier.height(4.dp))
            Button(
                onClick = onDisconnect,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Rounded.LinkOff, null)
                Spacer(Modifier.width(8.dp))
                Text("Отключиться")
            }
        }
    }
}

@Composable
private fun DebugCard(logSize: Int, onShow: () -> Unit, onClear: () -> Unit) {
    Card(shape = MaterialTheme.shapes.medium) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SettingsRow("Записей журнала", "$logSize")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onShow, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Rounded.BugReport, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Открыть журнал")
                }
                OutlinedButton(onClick = onClear, modifier = Modifier.weight(1f)) {
                    Icon(Icons.Rounded.DeleteOutline, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Очистить")
                }
            }
        }
    }
}

@Composable
private fun AboutCard() {
    Card(shape = MaterialTheme.shapes.medium) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SettingsRow("Приложение", "Meshify")
            SettingsRow("Версия", "1.0")
            SettingsRow("Протокол", "MeshCore BLE (NUS)")
        }
    }
}

@Composable
private fun SettingsRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
    }
}

/** Simple LiPo/NMC estimate: 3000mV=0%, 4200mV=100%. */
private fun estimateBatteryPercent(mv: Int): Int =
    ((mv - 3000).coerceIn(0, 1200) * 100 / 1200)
