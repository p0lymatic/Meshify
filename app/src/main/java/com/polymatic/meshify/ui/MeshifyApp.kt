package com.polymatic.meshify.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.polymatic.meshify.mesh.*
import com.polymatic.meshify.ui.screens.*

private enum class Tab(
    val russianLabel: String,
    val englishLabel: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
) {
    Contacts("Контакты", "Contacts", Icons.Rounded.People, Icons.Outlined.People),
    Channels("Каналы", "Channels", Icons.Rounded.Forum, Icons.Outlined.Forum),
    Messages("Чаты", "Chats", Icons.Rounded.ChatBubble, Icons.Outlined.ChatBubbleOutline),
    Map("Карта", "Map", Icons.Rounded.Map, Icons.Outlined.Map),
    Settings("Настройки", "Settings", Icons.Rounded.Settings, Icons.Outlined.Settings),
}

@Composable fun MeshifyApp(
    state: MeshUiState,
    onRequestPermissions: () -> Unit,
    onToggleScan: () -> Unit,
    onConnect: (BleDevice) -> Unit,
    onConnectByAddress: (String) -> Unit,
    onDisconnect: () -> Unit,
    onRemoveRecentMac: (String) -> Unit,
    onClearDebugLog: () -> Unit,
    onOpenChat: (Contact) -> Unit,
    onCloseChat: () -> Unit,
    onSendMessage: (String, String) -> Unit,
    onRetryMessage: (String, String) -> Unit,
    onOpenChannel: (Channel) -> Unit,
    onCloseChannel: () -> Unit,
    onSendChannelMessage: (Int, String) -> Unit,
    onAddChannel: (Int, String, String) -> Unit,
    onDeleteChannel: (Int) -> Unit,
    onToggleChannelPinned: (Int) -> Unit,
    onMoveChannel: (Int, Int) -> Unit,
    onSetChannelSort: (ChannelSort) -> Unit,
    onSetTextCompression: (TextCompressionMode) -> Unit,
    onMonetChanged: (Boolean) -> Unit,
    onLanguageChanged: (String) -> Unit,
    onSetNodeName: (String) -> Unit,
    onSendSelfAdvert: (Boolean) -> Unit,
    onSetRadioSettings: (Int, Int, Int, Int, Int) -> Unit,
    onRequestLocation: (() -> Unit) -> Unit,
    onSetContactSort: (ContactSort) -> Unit,
    onSetChatSort: (ChatSort) -> Unit,
    onRetryNodeRead: () -> Unit,
    onPostponeNodeSetup: () -> Unit,
    onApplyNodeSetup: (NodeSetupSettings) -> Unit,
    onSetupAfterCompanionFlash: () -> Unit,
) {
    var showDebugLog by remember { mutableStateOf(false) }
    var showFirmwareFlasher by rememberSaveable { mutableStateOf(false) }
    val homeState = rememberSaveableStateHolder()
    CompositionLocalProvider(LocalLanguageTag provides state.theme.languageTag) {
        MeshifyTheme(state.theme.useMonet) {
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
                val destination = when {
                    state.activeChannel != null -> AppDestination.Channel(state.activeChannel)
                    state.activeContact != null -> AppDestination.Chat(state.activeContact)
                    state.connection is BleState.Connected && state.setupRequired && state.connectedAddress != null ->
                        AppDestination.Setup(state.connectedAddress)
                    state.connection is BleState.Connected -> AppDestination.Home
                    else -> AppDestination.Scanner
                }
                val motion = MaterialTheme.motionScheme
                val detailOffset = with(LocalDensity.current) { 24.dp.roundToPx() }
                AnimatedContent(
                    targetState = destination,
                    contentKey = {
                        when (it) {
                            is AppDestination.Channel -> it.channel.index
                            is AppDestination.Chat -> it.contact.publicKey
                            else -> it
                        }
                    },
                    transitionSpec = {
                        val enter = fadeIn(motion.slowEffectsSpec())
                        val exit = fadeOut(motion.defaultEffectsSpec())
                        when {
                            targetState is AppDestination.Chat || targetState is AppDestination.Channel ->
                                (enter + slideInVertically(motion.slowSpatialSpec()) { detailOffset })
                                    .togetherWith(exit)
                            initialState is AppDestination.Chat || initialState is AppDestination.Channel ->
                                enter.togetherWith(exit + slideOutVertically(motion.slowSpatialSpec()) { detailOffset })
                            else -> enter togetherWith exit
                        }
                    },
                    label = "primary destination",
                ) { current ->
                    when (current) {
                        is AppDestination.Channel -> ChannelChatScreen(
                            channel = current.channel,
                            messages = state.channelMessages[current.channel.index] ?: emptyList(),
                            onSendMessage = { text -> onSendChannelMessage(current.channel.index, text) },
                            onBack = onCloseChannel,
                            compressionMode = state.clientSpecific.textCompression,
                        )
                        is AppDestination.Chat -> ChatScreen(
                            contact = current.contact,
                            messages = state.messages[current.contact.publicKey] ?: emptyList(),
                            onSendMessage = { text -> onSendMessage(current.contact.publicKey, text) },
                            onRetryMessage = { messageId -> onRetryMessage(current.contact.publicKey, messageId) },
                            onBack = onCloseChat,
                            compressionMode = state.clientSpecific.textCompression,
                        )
                        is AppDestination.Setup -> NodeSetupScreen(
                            state.node, current.address, state.setupStatus, state.nodeReadTimedOut,
                            onDisconnect, onRetryNodeRead, onPostponeNodeSetup, onApplyNodeSetup,
                        )
                        AppDestination.Home -> homeState.SaveableStateProvider("home") {
                            ConnectedShell(
                                state, onDisconnect, onClearDebugLog, { showDebugLog = true },
                                onOpenChat, onOpenChannel, onAddChannel, onDeleteChannel,
                                onToggleChannelPinned, onMoveChannel, onSetChannelSort,
                                onSetTextCompression, onMonetChanged,
                                onLanguageChanged, onSetNodeName, onSendSelfAdvert,
                                onSetRadioSettings, onRequestLocation, onSetContactSort, onSetChatSort,
                                { showFirmwareFlasher = true },
                            )
                        }
                        AppDestination.Scanner -> ScannerScreen(
                            state, onRequestPermissions, onToggleScan, onConnect,
                            onConnectByAddress, onRemoveRecentMac, { showDebugLog = true },
                            { showFirmwareFlasher = true },
                        )
                    }
                }
            }
            if (showDebugLog) DebugLogDialog(state.debugLog) { showDebugLog = false }
            if (showFirmwareFlasher) {
                FirmwareCenter(
                    node = state.node,
                    onCompanionFlashed = {
                        showFirmwareFlasher = false
                        onSetupAfterCompanionFlash()
                    },
                    onDismiss = { showFirmwareFlasher = false },
                )
            }
        }
    }
}

private sealed interface AppDestination {
    data object Scanner : AppDestination
    data object Home : AppDestination
    data class Setup(val address: String) : AppDestination
    data class Chat(val contact: Contact) : AppDestination
    data class Channel(val channel: com.polymatic.meshify.mesh.Channel) : AppDestination
}

// ── Connected shell with tabs ──────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ConnectedShell(
    state: MeshUiState,
    onDisconnect: () -> Unit,
    onClearDebugLog: () -> Unit,
    onShowDebug: () -> Unit,
    onOpenChat: (Contact) -> Unit,
    onOpenChannel: (Channel) -> Unit,
    onAddChannel: (Int, String, String) -> Unit,
    onDeleteChannel: (Int) -> Unit,
    onToggleChannelPinned: (Int) -> Unit,
    onMoveChannel: (Int, Int) -> Unit,
    onSetChannelSort: (ChannelSort) -> Unit,
    onSetTextCompression: (TextCompressionMode) -> Unit,
    onMonetChanged: (Boolean) -> Unit,
    onLanguageChanged: (String) -> Unit,
    onSetNodeName: (String) -> Unit,
    onSendSelfAdvert: (Boolean) -> Unit,
    onSetRadioSettings: (Int, Int, Int, Int, Int) -> Unit,
    onRequestLocation: (() -> Unit) -> Unit,
    onSetContactSort: (ContactSort) -> Unit,
    onSetChatSort: (ChatSort) -> Unit,
    onOpenFirmwareFlasher: () -> Unit,
) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val tabState = rememberSaveableStateHolder()
    val motion = MaterialTheme.motionScheme
    val tabOffset = with(LocalDensity.current) { 24.dp.roundToPx() }
    val startToEnd = if (LocalLayoutDirection.current == LayoutDirection.Ltr) 1 else -1
    BackHandler(enabled = tab != 0) { tab = 0 }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 840.dp
        val useHorizontalItems = maxWidth >= 600.dp
        Scaffold(
            bottomBar = {
                if (!useRail) {
                    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
                        ShortNavigationBar(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            containerColor = MaterialTheme.colorScheme.surfaceContainer,
                            arrangement = if (useHorizontalItems) {
                                ShortNavigationBarArrangement.Centered
                            } else {
                                ShortNavigationBarArrangement.EqualWeight
                            },
                        ) {
                            Tab.entries.forEachIndexed { index, destination ->
                                val selected = tab == index
                                ShortNavigationBarItem(
                                    selected = selected,
                                    onClick = { tab = index },
                                    icon = { DestinationIcon(destination, selected, state) },
                                    label = { DestinationLabel(destination, selected) },
                                    iconPosition = if (useHorizontalItems) {
                                        NavigationItemIconPosition.Start
                                    } else {
                                        NavigationItemIconPosition.Top
                                    },
                                )
                            }
                        }
                    }
                }
            },
        ) { padding ->
            Row(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding)) {
                if (useRail) {
                    NavigationRail(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                        Column(
                            modifier = Modifier.verticalScroll(rememberScrollState()),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Tab.entries.forEachIndexed { index, destination ->
                                val selected = tab == index
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { tab = index },
                                    icon = { DestinationIcon(destination, selected, state) },
                                    label = { DestinationLabel(destination, selected) },
                                )
                            }
                        }
                    }
                }
                AnimatedContent(
                    targetState = tab,
                    modifier = Modifier.weight(1f).fillMaxHeight().clipToBounds(),
                    transitionSpec = {
                        val direction = if (targetState > initialState) startToEnd else -startToEnd
                        val offset = tabOffset * direction
                        val enter = fadeIn(motion.defaultEffectsSpec()) +
                            slideInHorizontally(motion.defaultSpatialSpec()) { offset }
                        val exit = fadeOut(motion.fastEffectsSpec()) +
                            slideOutHorizontally(motion.defaultSpatialSpec()) { -offset / 2 }
                        enter togetherWith exit
                    },
                    label = "tab content",
                ) { selectedTab ->
                    tabState.SaveableStateProvider(Tab.entries[selectedTab].name) {
                        when (Tab.entries[selectedTab]) {
                            Tab.Contacts -> ContactsTab(state, onOpenChat, onSetContactSort)
                            Tab.Channels -> ChannelsTab(state, onOpenChannel, onAddChannel, onDeleteChannel, onToggleChannelPinned, onMoveChannel, onSetChannelSort)
                            Tab.Messages -> MessagesTab(state, onOpenChat, onSetChatSort, onOpenChannel) {
                                tab = Tab.Channels.ordinal
                            }
                            Tab.Map -> NodeMapScreen(state, onOpenChat, onRequestLocation)
                            Tab.Settings -> SettingsTab(state, onDisconnect, onClearDebugLog, onShowDebug, onMonetChanged, onLanguageChanged, onSetNodeName, onSendSelfAdvert, onSetRadioSettings, onSetTextCompression, onOpenFirmwareFlasher)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DestinationIcon(destination: Tab, selected: Boolean, state: MeshUiState) {
    val unread = when (destination) {
        Tab.Channels -> state.channelUnread.values.sum()
        Tab.Messages -> state.contactUnread.values.sum()
        else -> 0
    }
    BadgedBox(badge = { if (unread > 0) Badge { Text(unreadBadgeText(unread)) } }) {
        val scale by animateFloatAsState(if (selected) 1.12f else 1f, MaterialTheme.motionScheme.fastSpatialSpec())
        Icon(if (selected) destination.selectedIcon else destination.unselectedIcon, null,
            Modifier.graphicsLayer { scaleX = scale; scaleY = scale })
    }
}

@Composable
private fun DestinationLabel(destination: Tab, selected: Boolean) {
    Text(
        uiText(destination.russianLabel, destination.englishLabel),
        style = MaterialTheme.typography.labelMedium,
        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

private fun unreadBadgeText(count: Int) = if (count > 99) "99+" else count.toString()

// ── Contacts tab ───────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun ContactsTab(state: MeshUiState, onOpenChat: (Contact) -> Unit, onSetContactSort: (ContactSort) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var selectedContact by remember { mutableStateOf<Contact?>(null) }
    var showSortMenu by remember { mutableStateOf(false) }
    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    Column(Modifier.fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection)) {
        TopAppBar(
            scrollBehavior = scrollBehavior,
            title = { Text(uiText("Контакты", "Contacts"), fontWeight = FontWeight.Bold) },
            actions = {
                Box {
                    IconButton(onClick = { showSortMenu = true }) { Icon(Icons.Rounded.Sort, "Сортировка контактов") }
                    DropdownMenu(expanded = showSortMenu, onDismissRequest = { showSortMenu = false }) {
                        ContactSort.entries.forEach { sort ->
                            DropdownMenuItem(
                                text = { Text(contactSortLabel(sort)) },
                                onClick = { onSetContactSort(sort); showSortMenu = false },
                                trailingIcon = { if (state.contactSort == sort) Icon(Icons.Rounded.Check, null) },
                            )
                        }
                    }
                }
            },
        )
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item { NodeSummary(state.node, state.contacts.size, state.isSyncingContacts) }
            if (!state.isSyncingContacts && state.contacts.isEmpty()) item { EmptyMsg(uiText("Контактов пока нет", "No contacts yet")) }
            if (state.contacts.isNotEmpty()) item {
                OutlinedTextField(
                    value = query, onValueChange = { query = it }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(), shape = CircleShape,
                    leadingIcon = { Icon(Icons.Rounded.Search, null) },
                    placeholder = { Text(uiText("Имя или ключ ноды", "Node name or key")) },
                    trailingIcon = {
                        if (query.isNotEmpty()) IconButton(onClick = { query = "" }) {
                            Icon(Icons.Rounded.Close, uiText("Очистить", "Clear"))
                        }
                    },
                )
            }
            val matches = state.contacts.filter { it.name.contains(query.trim(), true) || it.publicKey.contains(query.trim(), true) }
            if (query.isNotBlank() && matches.isEmpty()) item { EmptyMsg(uiText("Ноды не найдены", "No nodes found")) }
            items(matches, key = { it.publicKey }) { ContactCard(it, onOpenChat) { selectedContact = it } }
        }
    }
    selectedContact?.let { contact ->
        ContactDetailsSheet(
            contact = contact,
            onDismiss = { selectedContact = null },
            onOpenChat = { selectedContact = null; onOpenChat(contact) },
            onRunLos = null,
            los = null,
            checkingLos = false,
        )
    }
}

@Composable
private fun NodeSummary(node: NodeInfo, count: Int, syncing: Boolean) {
    val colors = MaterialTheme.colorScheme
    Surface(color = colors.surfaceContainer, shape = RoundedCornerShape(28.dp)) {
        Column(
            Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(shape = CircleShape, color = colors.tertiaryContainer) {
                    Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.Hub, null)
                    }
                }
                Column(Modifier.weight(1f)) {
                    Text(node.name ?: "MeshCore", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    node.firmware?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant) }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    uiText("Известных нод: $count", "Known nodes: $count"),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.weight(1f),
                )
                node.batteryMv?.let { voltage ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.BatteryFull, uiText("Батарея", "Battery"), Modifier.size(18.dp))
                        Text("${voltage / 1000.0} V", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
            if (syncing) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        uiText("Синхронизация контактов…", "Syncing contacts…"),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    LinearWavyProgressIndicator(
                        modifier = Modifier.fillMaxWidth(),
                        color = colors.primary,
                        trackColor = colors.surfaceContainerHighest,
                    )
                }
            }
        }
    }
}

@Composable private fun ContactCard(c: Contact, onOpenChat: (Contact) -> Unit, onShowInfo: (Contact) -> Unit) {
    val colors = MaterialTheme.colorScheme
    val isChat = c.type == ContactType.Chat
    val avatarColor = if (isChat) colors.primaryContainer else colors.secondaryContainer
    val avatarContent = if (isChat) colors.onPrimaryContainer else colors.onSecondaryContainer
    val icon = when (c.type) { ContactType.Chat -> Icons.Rounded.Person; ContactType.Repeater -> Icons.Rounded.CellTower; ContactType.Room -> Icons.Rounded.Forum; ContactType.Sensor -> Icons.Rounded.Sensors }
    Card(onClick = { if (isChat) onOpenChat(c) else onShowInfo(c) }) { Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        if (isChat) NodeAvatar(c.name, c.publicKey)
        else Box(Modifier.size(44.dp).clip(CircleShape).background(avatarColor), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = avatarContent)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) { Text(c.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis); if (c.favorite) { Spacer(Modifier.width(5.dp)); Icon(Icons.Rounded.Star, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(17.dp)) } }
            Text("${c.type.label} · ${contactRouteLabel(c.hops)}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("${c.publicKey.take(8)}…${c.publicKey.takeLast(6)}  ·  ${relativeTime(c.lastSeenEpoch)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        IconButton(onClick = { onShowInfo(c) }) { Icon(Icons.Rounded.Info, "Информация о контакте", tint = MaterialTheme.colorScheme.onSurfaceVariant) }
    } }
}

@Composable
private fun contactSortLabel(sort: ContactSort): String = when (sort) {
    ContactSort.RecentMessages -> uiText("Недавние сообщения", "Recent messages")
    ContactSort.LastSeen -> uiText("Последняя активность", "Last seen")
    ContactSort.Name -> uiText("По имени", "Name")
}

private fun contactRouteLabel(hops: Int) = when {
    hops < 0 -> "Flood-маршрут"
    hops == 0 -> "Напрямую"
    else -> "Реле: $hops"
}

// ── Scanner screen ─────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun ScannerScreen(state: MeshUiState, onPerms: () -> Unit, onToggle: () -> Unit, onConnect: (BleDevice) -> Unit, onConnectAddr: (String) -> Unit, onRemoveRecent: (String) -> Unit, showDebug: () -> Unit, onOpenFirmwareFlasher: () -> Unit) {
    val isScanning = state.connection is BleState.Scanning
    val meshDevices = state.devices.filter { it.isMeshCore }
    val otherDevices = state.devices.filterNot { it.isMeshCore }
    val showSetup = state.setupAfterFlash || state.setupRequired || state.recentMacs.isEmpty()
    val context = androidx.compose.ui.platform.LocalContext.current
    val preferences = remember(context) { context.getSharedPreferences("onboarding", 0) }
    var welcomeSeen by rememberSaveable { mutableStateOf(preferences.getBoolean("started", false)) }
    val showWelcome = !welcomeSeen && state.recentMacs.isEmpty() && !state.setupAfterFlash
    Scaffold(
        topBar = {
            if (!showWelcome) TopAppBar(
                title = { Text(if (showSetup) uiText("Настройка ноды", "Node setup") else "Meshify") },
                actions = {
                    IconButton(onClick = onOpenFirmwareFlasher) {
                        Icon(Icons.Rounded.Memory, uiText("Прошивка ноды", "Node firmware"))
                    }
                    IconButton(onClick = showDebug) {
                        Icon(Icons.Rounded.BugReport, uiText("Журнал BLE", "BLE log"))
                    }
                },
            )
        },
    ) { padding ->
        Box(Modifier.padding(padding).consumeWindowInsets(padding).fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            val motion = MaterialTheme.motionScheme
            AnimatedContent(
                targetState = showWelcome,
                transitionSpec = { fadeIn(motion.defaultEffectsSpec()) togetherWith fadeOut(motion.fastEffectsSpec()) },
                label = "Welcome to Meshify",
            ) { welcome ->
                if (welcome) {
                    Box(Modifier.systemBarsPadding(), contentAlignment = Alignment.Center) { SetupWelcome {
                        preferences.edit().putBoolean("started", true).apply()
                        welcomeSeen = true
                    } }
                } else LazyColumn(
                    Modifier.widthIn(max = 720.dp).fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (showSetup) item(key = "setup") {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            SetupProgress(1)
                            Text(uiText("Подключите ноду", "Connect your node"), style = MaterialTheme.typography.headlineSmall)
                            if (state.setupAfterFlash) {
                                Text(
                                    uiText("Прошивка завершена. Найдите прошитую ноду по Bluetooth.",
                                        "Flash complete. Find the flashed node over Bluetooth."),
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                        }
                    }
                    item(key = "status") { StatusCard(state.connection, if (isScanning) onToggle else onPerms) }
                    item(key = "manual") { ManualConnectCard(state.recentMacs, onConnectAddr, onRemoveRecent) }
                    if (meshDevices.isNotEmpty()) {
                        item(key = "mesh") { ScanSectionTitle(uiText("Ноды MeshCore", "MeshCore nodes")) }
                        items(meshDevices, key = { it.address }) { DeviceCard(it, onConnect, Modifier.animateItem()) }
                    }
                    if (otherDevices.isNotEmpty()) {
                        item(key = "other") { ScanSectionTitle(uiText("Другие Bluetooth-устройства", "Other Bluetooth devices")) }
                        items(otherDevices, key = { it.address }) { DeviceCard(it, onConnect, Modifier.animateItem()) }
                    }
                }
            }
        }
    }
}

@Composable
private fun ScanSectionTitle(title: String) {
    Text(
        title,
        modifier = Modifier.padding(start = 4.dp, top = 12.dp),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun StatusCard(state: BleState, onScan: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val scanning = state is BleState.Scanning
    val connecting = state is BleState.Connecting
    val failed = state is BleState.Failed
    val status = when (state) {
        BleState.Scanning -> uiText("Ищем устройства поблизости", "Looking for nearby devices")
        is BleState.Connecting -> uiText("Подключаемся к ${state.name}…", "Connecting to ${state.name}…")
        is BleState.Failed -> state.reason
        else -> null
    }
    Surface(
        color = if (failed) colors.errorContainer else colors.primaryContainer,
        shape = RoundedCornerShape(28.dp),
    ) {
        Column(
            Modifier.fillMaxWidth().padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                Surface(
                    shape = CircleShape,
                    color = if (failed) colors.error else colors.primary,
                ) {
                    Box(Modifier.size(56.dp), contentAlignment = Alignment.Center) {
                        Icon(if (failed) Icons.Rounded.ErrorOutline else Icons.Rounded.Bluetooth, null)
                    }
                }
                Text(
                    uiText("Подключить ноду", "Connect a node"),
                    style = emphasizedHeadline,
                    modifier = Modifier.weight(1f),
                )
            }
            AnimatedVisibility(
                visible = status != null,
                enter = expandVertically(motion.defaultSpatialSpec()) + fadeIn(motion.defaultEffectsSpec()),
                exit = shrinkVertically(motion.defaultSpatialSpec()) + fadeOut(motion.fastEffectsSpec()),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    status?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                    if (scanning || connecting) {
                        LinearWavyProgressIndicator(
                            modifier = Modifier.fillMaxWidth(),
                            color = colors.onPrimaryContainer,
                            trackColor = colors.onPrimaryContainer.copy(alpha = 0.18f),
                        )
                    }
                }
            }
            Button(
                onClick = onScan,
                enabled = !connecting,
                modifier = Modifier.fillMaxWidth(),
                shapes = ButtonDefaults.shapes(),
            ) {
                Icon(if (scanning) Icons.Rounded.Stop else Icons.Rounded.BluetoothSearching, null)
                Spacer(Modifier.width(8.dp))
                Text(if (scanning) uiText("Остановить поиск", "Stop scan") else uiText("Найти устройства", "Scan for devices"))
            }
        }
    }
}

@Composable
private fun ManualConnectCard(recentMacs: List<RecentMac>, onConnect: (String) -> Unit, onRemove: (String) -> Unit) {
    var address by rememberSaveable { mutableStateOf("") }
    val completeAddress = remember(address) {
        address.length == 17 && address.split(':').let { parts ->
            parts.size == 6 && parts.all { it.length == 2 }
        }
    }
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Column(
            Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = address,
                onValueChange = { address = it.uppercase().filter { char -> char in "0123456789ABCDEF:" }.take(17) },
                modifier = Modifier.fillMaxWidth(),
                placeholder = { Text("AA:BB:CC:DD:EE:FF", fontFamily = FontFamily.Monospace) },
                label = { Text(uiText("MAC-адрес", "MAC address")) },
                textStyle = MaterialTheme.typography.bodyLarge.copy(fontFamily = FontFamily.Monospace),
                singleLine = true,
            )
            FilledTonalButton(
                onClick = { onConnect(address) },
                enabled = completeAddress,
                modifier = Modifier.align(Alignment.End),
            ) {
                Text(uiText("Подключиться по адресу", "Connect by address"))
            }
            if (recentMacs.isNotEmpty()) {
                Text(uiText("Недавние", "Recent"), style = MaterialTheme.typography.labelMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(recentMacs, key = { it.address }) { mac ->
                        InputChip(
                            selected = false,
                            onClick = { onConnect(mac.address) },
                            label = { Text(mac.name.ifBlank { mac.address }, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            trailingIcon = {
                                Icon(
                                    Icons.Rounded.Close,
                                    uiText("Удалить", "Remove"),
                                    Modifier.size(16.dp).clickable { onRemove(mac.address) },
                                )
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DeviceCard(device: BleDevice, connect: (BleDevice) -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    ListItem(
        modifier = modifier.clip(MaterialTheme.shapes.medium).clickable { connect(device) },
        colors = ListItemDefaults.colors(containerColor = colors.surfaceContainerLow),
        headlineContent = {
            Text(device.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
        },
        supportingContent = { Text(device.address, fontFamily = FontFamily.Monospace) },
        leadingContent = {
            Icon(
                if (device.isMeshCore) Icons.Rounded.Router else Icons.Rounded.Bluetooth,
                contentDescription = null,
                tint = colors.onSurfaceVariant,
            )
        },
        trailingContent = {
            Text("${device.rssi} dBm", style = MaterialTheme.typography.labelMedium, fontFamily = FontFamily.Monospace)
        },
    )
}

@Composable
private fun EmptyMsg(title: String) {
    Text(
        title,
        modifier = Modifier.padding(vertical = 24.dp),
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

private fun relativeTime(epoch: Long): String { if (epoch <= 0) return "Unknown"; val s = (System.currentTimeMillis() / 1000 - epoch).coerceAtLeast(0); return when { s < 60 -> "Now"; s < 3600 -> "${s / 60} min"; s < 86400 -> "${s / 3600} h"; else -> "${s / 86400} d" } }

@Composable private fun DebugLogDialog(entries: List<com.polymatic.meshify.debug.DebugEntry>, dismiss: () -> Unit) {
    AlertDialog(onDismissRequest = dismiss, title = { Text("Журнал BLE") }, text = { SelectionContainer { LazyColumn(Modifier.heightIn(max = 440.dp)) { if (entries.isEmpty()) item { Text("Событий BLE пока нет.") }; items(entries) { e -> Text("${e.timestamp}  ${e.message}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 4.dp)) } } } }, confirmButton = { TextButton(onClick = dismiss) { Text("Закрыть") } })
}
