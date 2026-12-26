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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.polymatic.meshify.mesh.Contact
import com.polymatic.meshify.mesh.Message
import com.polymatic.meshify.mesh.MessageStatus
import com.polymatic.meshify.mesh.MeshProtocol
import com.polymatic.meshify.mesh.TextCompressionMode
import com.polymatic.meshify.mesh.OutgoingText
import com.polymatic.meshify.media.BuiltInStickers
import com.polymatic.meshify.ui.uiText
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    contact: Contact,
    messages: List<Message>,
    onSendMessage: (String) -> Unit,
    onRetryMessage: (String) -> Unit,
    onBack: () -> Unit,
    compressionMode: TextCompressionMode = TextCompressionMode.Off,
) {
    var inputText by rememberSaveable(contact.publicKey) { mutableStateOf("") }
    val listState = rememberLazyListState()
    val density = LocalDensity.current
    val imeVisible = WindowInsets.ime.getBottom(density) > 0
    val keyboardController = LocalSoftwareKeyboardController.current
    val composerFocus = remember { FocusRequester() }
    val motion = MaterialTheme.motionScheme
    BackHandler {
        if (imeVisible) keyboardController?.hide() else onBack()
    }

    LaunchedEffect(messages.size) {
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
                        Text(contact.name, fontWeight = FontWeight.Bold)
                        Text(
                            contactRouteLabel(contact.hops),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Назад") }
                },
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
                            icon = Icons.Rounded.ChatBubbleOutline,
                            title = uiText("Написать: ${contact.name}", "Message ${contact.name}"),
                            onCompose = { composerFocus.requestFocus(); keyboardController?.show() },
                        )
                    } else {
                        LazyColumn(
                            state = listState,
                            reverseLayout = true,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            val newestFirst = messages.asReversed()
                            itemsIndexed(newestFirst, key = { _, message -> message.messageId }) { index, message ->
                                Column(Modifier.animateItem()) {
                                    val older = newestFirst.getOrNull(index + 1)
                                    ConversationDayDivider(message.timestamp, older?.timestamp)
                                    MessageBubble(message, onRetry = { onRetryMessage(message.messageId) })
                                }
                            }
                        }
                    }
                }
                MessageComposer(
                    modifier = Modifier.imePadding().navigationBarsPadding(),
                    focusRequester = composerFocus,
                    value = inputText,
                    placeholder = uiText("Сообщение для ${contact.name}", "Message ${contact.name}"),
                    maxBytes = MeshProtocol.maxDirectMessageBytes,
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

private fun contactRouteLabel(hops: Int) = when {
    hops < 0 -> "Flood-маршрут"
    hops == 0 -> "Прямой маршрут"
    else -> "Реле: $hops"
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun ConversationStart(icon: ImageVector, title: String, onCompose: () -> Unit) {
    Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
        Surface(
            modifier = Modifier.widthIn(max = 360.dp).fillMaxWidth(),
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Column(
                Modifier.padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                ) {
                    Box(Modifier.size(56.dp), contentAlignment = Alignment.Center) {
                        Icon(icon, null)
                    }
                }
                Text(title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
                Button(onClick = onCompose, shapes = ButtonDefaults.shapes()) {
                    Icon(Icons.Rounded.Edit, null)
                    Spacer(Modifier.width(8.dp))
                    Text(uiText("Первое сообщение", "Write a message"))
                }
            }
        }
    }
}

@Composable
internal fun ConversationDayDivider(timestamp: Long, olderTimestamp: Long?) {
    val zone = ZoneId.systemDefault()
    val day = Instant.ofEpochMilli(timestamp).atZone(zone).toLocalDate()
    if (olderTimestamp != null && day == Instant.ofEpochMilli(olderTimestamp).atZone(zone).toLocalDate()) return

    val locale = Locale.forLanguageTag(uiText("ru", "en"))
    val label = day.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale))
    Box(Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
        Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Text(label, Modifier.padding(horizontal = 12.dp, vertical = 4.dp), style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun MessageBubble(message: Message, onRetry: () -> Unit) {
    var expanded by remember(message.messageId) { mutableStateOf(false) }
    val motion = MaterialTheme.motionScheme
    val outgoing = message.isOutgoing
    val stickerOnly = isStandaloneBuiltInSticker(message.text)
    val background = if (outgoing) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer
    val foreground = if (outgoing) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface

    Column(Modifier.fillMaxWidth(), horizontalAlignment = if (outgoing) Alignment.End else Alignment.Start) {
        Surface(
            color = background,
            shape = messageBubbleShape(outgoing),
            modifier = Modifier.widthIn(min = if (stickerOnly) 0.dp else 76.dp, max = 328.dp)
                .clickable { expanded = !expanded },
        ) {
            Column(Modifier.padding(if (stickerOnly) 4.dp else 0.dp).padding(start = if (stickerOnly) 0.dp else 13.dp, end = if (stickerOnly) 0.dp else 11.dp, top = if (stickerOnly) 0.dp else 9.dp, bottom = if (stickerOnly) 0.dp else 7.dp)) {
                MediaMessageContent(message.text, foreground)
                if (!stickerOnly) {
                Spacer(Modifier.height(5.dp))
                RoutePathSummary(
                    pathLength = message.pathLength,
                    pathBytes = message.pathBytes,
                    hashWidth = null,
                    tint = foreground,
                    modifier = Modifier.align(Alignment.End),
                )
                Row(Modifier.align(Alignment.End), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(formatTimestamp(message.timestamp), style = MaterialTheme.typography.labelSmall, color = foreground.copy(alpha = .68f))
                    if (outgoing) {
                        MessageStatusIcon(message.status, foreground.copy(alpha = .75f))
                        if (message.status == MessageStatus.Failed) {
                            IconButton(onClick = onRetry, modifier = Modifier.size(24.dp)) {
                                Icon(Icons.Rounded.Refresh, "Повторить", Modifier.size(16.dp), tint = MaterialTheme.colorScheme.error)
                            }
                        }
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
                        hashWidth = null,
                        repeats = 0,
                        snr = message.snr,
                        tripTimeMs = message.tripTimeMs,
                        estimatedTimeoutMs = message.estimatedTimeoutMs,
                        ackHash = message.ackHash,
                        status = message.status,
                        timestamp = message.timestamp,
                        direction = if (outgoing) "Исходящее" else "Входящее",
                        messageKind = "Личное сообщение",
                        relayNames = message.relayNames,
                        tint = foreground,
                    )
                }
                }
            }
        }
        if (stickerOnly) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(formatTimestamp(message.timestamp), style = MaterialTheme.typography.labelSmall, color = if (outgoing) foreground else MaterialTheme.colorScheme.onSurfaceVariant)
                if (outgoing) MessageStatusIcon(message.status, foreground)
                if (outgoing && message.status == MessageStatus.Failed) IconButton(onClick = onRetry, modifier = Modifier.size(24.dp)) {
                    Icon(Icons.Rounded.Refresh, "Повторить", Modifier.size(16.dp), tint = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun MessageComposer(
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester,
    value: String,
    placeholder: String,
    maxBytes: Int = MeshProtocol.maxChannelMessageBytes,
    compressionMode: TextCompressionMode = TextCompressionMode.Off,
    onValueChange: (String) -> Unit,
    onSend: () -> Unit,
) {
    var showStickerPicker by rememberSaveable { mutableStateOf(false) }
    val encodedValue = remember(value, compressionMode) { OutgoingText.prepare(value.trim(), compressionMode) }
    val usedBytes = encodedValue.encodeToByteArray().size
    val availableBytes = maxBytes - usedBytes
    val counterColor = when {
        availableBytes < 0 -> MaterialTheme.colorScheme.error
        availableBytes < 16 -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        modifier = modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(32.dp),
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp), verticalAlignment = Alignment.Bottom) {
            FilledTonalIconButton(
                onClick = { showStickerPicker = true },
                modifier = Modifier.size(48.dp),
                shape = CircleShape,
            ) {
                Icon(Icons.Rounded.StickyNote2, uiText("Выбрать стикер", "Choose sticker"), Modifier.size(22.dp))
            }
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    uiText("$usedBytes / $maxBytes байт", "$usedBytes / $maxBytes bytes"),
                    style = MaterialTheme.typography.labelMedium,
                    color = counterColor,
                    modifier = Modifier.align(Alignment.End).padding(end = 8.dp, bottom = 4.dp),
                )
                OutlinedTextField(
                    value = value,
                    onValueChange = onValueChange,
                    modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
                    placeholder = { Text(placeholder) },
                    shape = RoundedCornerShape(20.dp),
                    isError = availableBytes < 0,
                    maxLines = 4,
                )
            }
            Spacer(Modifier.width(8.dp))
            FilledIconButton(
                onClick = onSend,
                enabled = value.isNotBlank() && availableBytes >= 0,
                modifier = Modifier.size(56.dp),
                shapes = IconButtonDefaults.shapes(
                    shape = CircleShape,
                    pressedShape = MaterialTheme.shapes.medium,
                ),
                colors = IconButtonDefaults.filledIconButtonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                    disabledContainerColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                ),
            ) {
                Icon(Icons.AutoMirrored.Rounded.Send, uiText("Отправить", "Send"), Modifier.size(24.dp))
            }
        }
    }
    if (showStickerPicker) {
        StickerPickerSheet(
            onDismiss = { showStickerPicker = false },
            onStickerSelected = { wireText -> onValueChange(value + wireText); showStickerPicker = false },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StickerPickerSheet(onDismiss: () -> Unit, onStickerSelected: (String) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val stickers = remember(query) {
        val needle = query.trim().lowercase()
        BuiltInStickers.items.filter { sticker -> needle.isEmpty() || listOf(BuiltInStickers.packName, BuiltInStickers.packId, sticker.name, sticker.id, *sticker.keywords.toTypedArray()).any { it.lowercase().contains(needle) } }
    }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().heightIn(max = 520.dp).padding(horizontal = 20.dp)) {
            Text(uiText("Стикеры", "Stickers"), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(value = query, onValueChange = { query = it }, modifier = Modifier.fillMaxWidth(), singleLine = true, leadingIcon = { Icon(Icons.Rounded.Search, null) }, placeholder = { Text(uiText("Поиск по наборам и стикерам", "Search packs and stickers")) })
            Spacer(Modifier.height(10.dp))
            Text(BuiltInStickers.packName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            LazyColumn(
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(vertical = 10.dp),
            ) {
                items(stickers, key = { it.id }) { sticker ->
                    ListItem(
                        headlineContent = { Text(sticker.name) },
                        supportingContent = { Text(sticker.wireText) },
                        leadingContent = { BuiltInStickerImage(sticker, Modifier.size(46.dp)) },
                        modifier = Modifier.clickable { onStickerSelected(sticker.wireText) },
                    )
                }
            }
        }
    }
}

@Composable
internal fun RouteDetails(
    pathLength: Int?,
    pathBytes: ByteArray,
    hashWidth: Int?,
    repeats: Int,
    snr: Float?,
    tripTimeMs: Long?,
    estimatedTimeoutMs: Long? = null,
    ackHash: Long? = null,
    status: MessageStatus? = null,
    timestamp: Long? = null,
    direction: String? = null,
    messageKind: String? = null,
    relayNames: List<String>,
    tint: Color,
) {
    HorizontalDivider(Modifier.padding(top = 8.dp, bottom = 7.dp), color = tint.copy(alpha = .16f))
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(uiText("Информация о сообщении", "Message information"), style = MaterialTheme.typography.labelLarge, color = tint.copy(alpha = .9f))
        messageKind?.let { MessageInfoRow(uiText("Тип", "Type"), it, tint) }
        direction?.let { MessageInfoRow(uiText("Направление", "Direction"), it, tint) }
        MessageInfoRow(
            uiText("Маршрут", "Route"),
            when {
                pathLength == null -> uiText("нет данных", "unavailable")
                pathLength < 0 -> uiText("flood-маршрут", "flood route")
                pathLength == 0 -> uiText("прямое радио-соединение", "direct radio path")
                else -> uiText("$pathLength ${russianHopLabel(pathLength)}", "$pathLength relay hops")
            },
            tint,
        )
        if (pathLength != null && pathLength > 0) {
            val routeBytes = pathBytes.size
            val hashSize = hashWidth ?: if (routeBytes > 0) routeBytes / pathLength else 0
            MessageInfoRow(
                uiText("Данные маршрута", "Route data"),
                if (hashSize > 0) uiText("$routeBytes байт, хеш реле $hashSize байт", "$routeBytes bytes, $hashSize-byte relay hash") else uiText("$routeBytes байт", "$routeBytes bytes"),
                tint,
            )
        }
        routePathIdentifiers(pathLength, pathBytes, hashWidth).takeIf { it.isNotEmpty() }?.let {
            MessageInfoRow(
                uiText("Идентификаторы маршрута", "Route identifiers"),
                it.joinToString(", "),
                tint,
            )
        }
        if (repeats > 0) MessageInfoRow(
            uiText("Услышано реле", "Heard relays"),
            uiText("$repeats ${russianHopLabel(repeats)}", if (repeats == 1) "1 relay" else "$repeats relays"),
            tint,
        )
        relayNames.filterNot(::isRawRelayIdentifier).takeIf { it.isNotEmpty() }?.let {
            MessageInfoRow(uiText("Реле (${it.size})", "Relays (${it.size})"), it.joinToString("  ->  "), tint)
        }
        if (pathLength != null && pathLength > 0 && relayNames.filterNot(::isRawRelayIdentifier).isEmpty()) {
            MessageInfoRow(uiText("Реле", "Relays"), uiText("не удалось сопоставить с контактами", "could not match contacts"), tint)
        }
        snr?.let { MessageInfoRow(uiText("Качество сигнала", "Signal quality"), "${"%.1f".format(Locale.US, it)} dB SNR", tint) }
        tripTimeMs?.let { MessageInfoRow(uiText("Подтверждение", "Acknowledgement"), uiText("получено за $it мс", "received in $it ms"), tint) }
        estimatedTimeoutMs?.takeIf { tripTimeMs == null }?.let { MessageInfoRow(uiText("Подтверждение", "Acknowledgement"), uiText("ожидание до ${it / 1_000} с", "waiting up to ${it / 1_000}s"), tint) }
        status?.let { MessageInfoRow(uiText("Статус", "Status"), messageStatusLabel(it), tint) }
        timestamp?.let { MessageInfoRow(uiText("Время", "Time"), SimpleDateFormat("d MMMM, HH:mm:ss", if (uiText("ru", "en") == "ru") Locale("ru") else Locale.US).format(Date(it)), tint) }
        ackHash?.let { MessageInfoRow(uiText("ID пакета", "Packet ID"), it.toString(16).uppercase(Locale.US), tint) }
    }
}

@Composable
private fun MessageInfoRow(label: String, value: String, tint: Color) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = tint.copy(alpha = .64f))
        Spacer(Modifier.width(16.dp))
        Text(value, modifier = Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = tint.copy(alpha = .82f))
    }
}

private fun russianHopLabel(@Suppress("UNUSED_PARAMETER") count: Int): String = "реле"

@Composable
internal fun messageStatusLabel(status: MessageStatus): String = when (status) {
    MessageStatus.Pending -> uiText("отправляется", "sending")
    MessageStatus.Sent -> uiText("отправлено в сеть", "sent to network")
    MessageStatus.Delivered -> uiText("доставлено", "delivered")
    MessageStatus.Failed -> uiText("не доставлено", "not delivered")
}

private fun isRawRelayIdentifier(value: String): Boolean =
    value.startsWith("Relay ") || value.matches(Regex("[0-9A-F]{2,}", RegexOption.IGNORE_CASE))

/** Splits the packed route into the short hexadecimal relay identifiers shown by MeshCore. */
internal fun routePathIdentifiers(pathLength: Int?, pathBytes: ByteArray, hashWidth: Int?): List<String> {
    if (pathLength == null || pathLength <= 0 || pathBytes.isEmpty()) return emptyList()
    val width = (hashWidth ?: (pathBytes.size / pathLength).takeIf { it > 0 } ?: 1).coerceIn(1, 4)
    val count = minOf(pathLength, pathBytes.size / width)
    return (0 until count).map { index ->
        pathBytes.copyOfRange(index * width, (index + 1) * width)
            .joinToString("") { byte -> "%02X".format(Locale.US, byte.toInt() and 0xFF) }
    }
}

@Composable
internal fun RoutePathSummary(
    pathLength: Int?,
    pathBytes: ByteArray,
    hashWidth: Int?,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    if (pathLength == null) return
    val identifiers = routePathIdentifiers(pathLength, pathBytes, hashWidth)
    when {
        pathLength < 0 -> Text(
            uiText("flood-маршрут", "flood route"),
            modifier = modifier,
            style = MaterialTheme.typography.labelSmall,
            color = tint.copy(alpha = .68f),
        )
        pathLength == 0 -> Text(
            uiText("Прямой маршрут", "Direct route"),
            modifier = modifier,
            style = MaterialTheme.typography.labelSmall,
            color = tint.copy(alpha = .68f),
        )
        else -> Column(modifier = modifier, horizontalAlignment = Alignment.End) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(Icons.Rounded.Route, null, Modifier.size(13.dp), tint = tint.copy(alpha = .62f))
                Text(
                    uiText("$pathLength ${hopWord(pathLength)}", "$pathLength ${if (pathLength == 1) "hop" else "hops"}"),
                    style = MaterialTheme.typography.labelSmall,
                    color = tint.copy(alpha = .68f),
                )
            }
            if (identifiers.isNotEmpty()) {
                Text(
                    uiText("через ${identifiers.joinToString(",")}", "via ${identifiers.joinToString(",")}"),
                    style = MaterialTheme.typography.labelSmall,
                    color = tint.copy(alpha = .62f),
                    maxLines = 1,
                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                )
            }
        }
    }
}

private fun hopWord(count: Int): String = when {
    count % 100 in 11..14 -> "хопов"
    count % 10 == 1 -> "хоп"
    count % 10 in 2..4 -> "хопа"
    else -> "хопов"
}

internal fun messageBubbleShape(outgoing: Boolean) = RoundedCornerShape(
    topStart = if (outgoing) 20.dp else 12.dp,
    topEnd = if (outgoing) 12.dp else 20.dp,
    bottomStart = if (outgoing) 20.dp else 4.dp,
    bottomEnd = if (outgoing) 4.dp else 20.dp,
)

@Composable
private fun MessageStatusIcon(status: MessageStatus, tint: Color) {
    val (icon, description) = when (status) {
        MessageStatus.Pending -> Icons.Rounded.Schedule to "Отправляется"
        MessageStatus.Sent -> Icons.Rounded.Done to "Отправлено"
        MessageStatus.Delivered -> Icons.Rounded.DoneAll to "Доставлено"
        MessageStatus.Failed -> Icons.Rounded.ErrorOutline to "Не доставлено"
    }
    Icon(icon, description, Modifier.size(14.dp), tint = if (status == MessageStatus.Failed) MaterialTheme.colorScheme.error else tint)
}

internal fun routeCountLabel(pathLength: Int): String = when {
    pathLength < 0 -> "flood"
    pathLength == 0 -> "напрямую"
    else -> "$pathLength реле"
}

internal fun formatTimestamp(timestamp: Long): String {
    val diff = System.currentTimeMillis() - timestamp
    return when {
        diff in 0..<60_000 -> "Сейчас"
        diff in 60_000..<3_600_000 -> "${diff / 60_000} мин"
        diff in 0..<86_400_000 -> SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(timestamp))
        else -> SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(Date(timestamp))
    }
}
