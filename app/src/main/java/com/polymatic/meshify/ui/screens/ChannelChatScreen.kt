package com.polymatic.meshify.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.polymatic.meshify.mesh.Channel
import com.polymatic.meshify.mesh.ChannelMessage
import com.polymatic.meshify.mesh.MessageStatus
import com.polymatic.meshify.mesh.MeshProtocol
import com.polymatic.meshify.mesh.TextCompressionMode
import com.polymatic.meshify.ui.uiText

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChannelChatScreen(
    channel: Channel,
    messages: List<ChannelMessage>,
    onSendMessage: (String) -> Unit,
    onBack: () -> Unit,
    compressionMode: TextCompressionMode = TextCompressionMode.Off,
) {
    var inputText by rememberSaveable(channel.index) { mutableStateOf("") }
    val listState = rememberLazyListState()
    val density = LocalDensity.current
    val imeVisible = WindowInsets.ime.getBottom(density) > 0
    val keyboardController = LocalSoftwareKeyboardController.current
    val composerFocus = remember { FocusRequester() }
    val motion = MaterialTheme.motionScheme
    BackHandler {
        if (imeVisible) keyboardController?.hide() else onBack()
    }

    LaunchedEffect(messages.size, messages.lastOrNull()?.repeatCount) {
        if (messages.isNotEmpty()) listState.animateScrollToItem(0)
    }
    LaunchedEffect(imeVisible) {
        if (imeVisible && messages.isNotEmpty()) listState.scrollToItem(0)
    }

    Scaffold(
        contentWindowInsets = ScaffoldDefaults.contentWindowInsets.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Top),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("#${channel.name}", fontWeight = FontWeight.Bold)
                        Text("Канал ${channel.index}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Назад") } },
            )
        },
    ) { padding ->
        Box(
            Modifier.padding(padding).consumeWindowInsets(padding).fillMaxSize(),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(Modifier.widthIn(max = 720.dp).fillMaxSize()) {
                AnimatedContent(
                    targetState = messages.isEmpty(),
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    transitionSpec = {
                        (scaleIn(motion.defaultSpatialSpec(), initialScale = 0.96f) +
                            fadeIn(motion.defaultEffectsSpec())) togetherWith fadeOut(motion.fastEffectsSpec())
                    },
                    label = "conversation content",
                ) { empty ->
                    if (empty) {
                        ConversationStart(
                            icon = Icons.Rounded.Tag,
                            title = uiText("Начать обсуждение в #${channel.name}", "Start the discussion in #${channel.name}"),
                            onCompose = { composerFocus.requestFocus(); keyboardController?.show() },
                        )
                    } else {
                        LazyColumn(
                            state = listState,
                            reverseLayout = true,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            val newestFirst = messages.asReversed()
                            itemsIndexed(newestFirst, key = { _, message -> message.messageId }) { index, message ->
                                Column(Modifier.animateItem()) {
                                    val older = newestFirst.getOrNull(index + 1)
                                    ConversationDayDivider(message.timestamp, older?.timestamp)
                                    val sameSender = older != null && !older.isOutgoing && older.senderName == message.senderName &&
                                        message.timestamp - older.timestamp in 0L..120_000L &&
                                        !isStandaloneBuiltInSticker(older.text)
                                    ChannelMessageBubble(message, showSender = !sameSender)
                                }
                            }
                        }
                    }
                }
                MessageComposer(
                    modifier = Modifier.imePadding().navigationBarsPadding(),
                    focusRequester = composerFocus,
                    value = inputText,
                    placeholder = "Сообщение в #${channel.name}",
                    maxBytes = MeshProtocol.maxChannelMessageBytes,
                    compressionMode = compressionMode,
                    onValueChange = { inputText = it },
                    onSend = {
                        val text = inputText.trim()
                        if (text.isNotEmpty()) {
                            onSendMessage(text)
                            inputText = ""
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun ChannelMessageBubble(message: ChannelMessage, showSender: Boolean) {
    var expanded by remember(message.messageId) { mutableStateOf(false) }
    val motion = MaterialTheme.motionScheme
    val outgoing = message.isOutgoing
    val stickerOnly = isStandaloneBuiltInSticker(message.text)
    val background = when {
        stickerOnly -> MaterialTheme.colorScheme.tertiaryContainer
        outgoing -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val foreground = when {
        stickerOnly -> MaterialTheme.colorScheme.onTertiaryContainer
        outgoing -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.onSurface
    }

    Column(Modifier.fillMaxWidth(), horizontalAlignment = if (outgoing) Alignment.End else Alignment.Start) {
        Surface(
            color = background,
            shape = messageBubbleShape(outgoing),
            modifier = Modifier.widthIn(min = if (stickerOnly) 0.dp else 88.dp, max = 328.dp)
                .clickable { expanded = !expanded },
        ) {
            Column(Modifier.padding(start = if (stickerOnly) 4.dp else 13.dp, end = if (stickerOnly) 4.dp else 11.dp, top = if (stickerOnly) 4.dp else 8.dp, bottom = if (stickerOnly) 4.dp else 7.dp)) {
                if (!stickerOnly && !outgoing && showSender && message.senderName.isNotBlank()) {
                    Text(message.senderName, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.height(2.dp))
                }
                MediaMessageContent(message.text, foreground)
                if (!stickerOnly) {
                    Spacer(Modifier.height(3.dp))
                    Row(Modifier.align(Alignment.End), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (message.repeatCount > 0) {
                            Icon(Icons.Rounded.CellTower, null, Modifier.size(13.dp), tint = foreground.copy(alpha = .62f))
                            Text(
                                heardRelaysLabel(message.repeatCount),
                                style = MaterialTheme.typography.labelSmall,
                                color = foreground.copy(alpha = .68f),
                            )
                        }
                        CompactRoute(message.pathLength, foreground)
                        Text(formatTimestamp(message.timestamp), style = MaterialTheme.typography.labelSmall, color = foreground.copy(alpha = .68f))
                        if (outgoing) ChannelStatusIcon(message.status, foreground)
                    }
                }
                AnimatedVisibility(
                    visible = expanded,
                    enter = expandVertically(animationSpec = motion.defaultSpatialSpec(), expandFrom = Alignment.Top) + fadeIn(motion.defaultEffectsSpec()),
                    exit = shrinkVertically(animationSpec = motion.defaultSpatialSpec(), shrinkTowards = Alignment.Top) + fadeOut(motion.fastEffectsSpec()),
                ) {
                    RouteDetails(
                        pathLength = message.pathLength,
                        pathBytes = message.pathBytes,
                        hashWidth = message.pathHashWidth,
                        repeats = message.repeatCount,
                        snr = message.snr,
                        tripTimeMs = null,
                        status = message.status,
                        timestamp = message.timestamp,
                        direction = if (outgoing) "Исходящее" else "Входящее",
                        messageKind = "Сообщение канала #${message.channelIndex}",
                        relayNames = message.relayNames,
                        tint = foreground,
                    )
                }
            }
        }
        if (stickerOnly) {
            if (!outgoing && message.senderName.isNotBlank()) Text(message.senderName, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (message.repeatCount > 0) {
                    Icon(Icons.Rounded.CellTower, null, Modifier.size(13.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(heardRelaysLabel(message.repeatCount), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(formatTimestamp(message.timestamp), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (outgoing) ChannelStatusIcon(message.status, MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun heardRelaysLabel(count: Int): String = uiText(
    "Услышано реле: $count",
    if (count == 1) "Heard 1 relay" else "Heard $count relays",
)

@Composable
private fun ChannelStatusIcon(status: MessageStatus, tint: Color) {
    val (icon, description) = when (status) {
        MessageStatus.Pending -> Icons.Rounded.Schedule to "Отправляется"
        MessageStatus.Sent -> Icons.Rounded.Done to "Отправлено"
        MessageStatus.Delivered -> Icons.Rounded.DoneAll to "Доставлено"
        MessageStatus.Failed -> Icons.Rounded.ErrorOutline to "Не доставлено"
    }
    Icon(icon, description, Modifier.size(14.dp), tint = if (status == MessageStatus.Failed) MaterialTheme.colorScheme.error else tint.copy(alpha = .75f))
}
