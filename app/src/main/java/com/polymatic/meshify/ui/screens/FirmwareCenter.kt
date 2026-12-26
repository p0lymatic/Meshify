package com.polymatic.meshify.ui.screens

import android.net.Uri
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.ui.Alignment
import com.polymatic.meshify.firmware.FirmwareRole
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.polymatic.meshify.firmware.FirmwareCatalog
import com.polymatic.meshify.firmware.FirmwareCatalogRepository
import com.polymatic.meshify.firmware.FirmwareImage
import com.polymatic.meshify.firmware.FirmwareRelease
import com.polymatic.meshify.firmware.NrfUf2Flasher
import com.polymatic.meshify.firmware.MAX_UF2_BYTES
import com.polymatic.meshify.mesh.NodeInfo
import com.polymatic.meshify.ui.emphasizedHeadline
import com.polymatic.meshify.ui.uiText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun FirmwareCenter(node: NodeInfo, onCompanionFlashed: () -> Unit, onDismiss: () -> Unit) {
    var platform by rememberSaveable { mutableStateOf<String?>(null) }
    when (platform) {
        "esp" -> FirmwareFlasherSheet(node, onCompanionFlashed, onDismiss)
        "nrf" -> NrfFirmwareSheet(onCompanionFlashed, onDismiss)
        else -> ModalBottomSheet(onDismissRequest = onDismiss) {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(uiText("Прошивка ноды", "Node firmware"), style = emphasizedHeadline)
                Text(uiText("Выберите платформу вашей платы.", "Choose your board’s platform."))
                FirmwarePlatformCard("ESP32", uiText("Обновление или полная прошивка по USB", "Update or reflash over USB")) { platform = "esp" }
                FirmwarePlatformCard("nRF52", uiText("Обновление через USB-загрузчик UF2", "Update through the UF2 USB bootloader")) { platform = "nrf" }
            }
        }
    }
}

@Composable
private fun FirmwarePlatformCard(title: String, description: String, onClick: () -> Unit) {
    Surface(onClick = onClick, color = if (title == "ESP32") MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.tertiaryContainer, shape = MaterialTheme.shapes.extraLarge) {
        Row(Modifier.fillMaxWidth().padding(20.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Icon(if (title == "ESP32") Icons.Rounded.Memory else Icons.Rounded.Usb, null, Modifier.size(32.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.titleLarge)
                Text(description, style = MaterialTheme.typography.bodyMedium)
            }
            Icon(Icons.Rounded.ChevronRight, null)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun NrfFirmwareSheet(onCompanionFlashed: () -> Unit, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repository = remember { FirmwareCatalogRepository() }
    var releases by remember { mutableStateOf<List<FirmwareRelease>>(emptyList()) }
    var query by rememberSaveable { mutableStateOf("") }
    var selectedUrl by rememberSaveable { mutableStateOf<String?>(null) }
    var local by rememberSaveable { mutableStateOf<Uri?>(null) }
    var loading by remember { mutableStateOf(true) }
    var catalogError by remember { mutableStateOf(false) }
    var retry by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var writing by remember { mutableStateOf(false) }
    var fraction by remember { mutableStateOf<Float?>(null) }
    var success by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var role by rememberSaveable { mutableStateOf<FirmwareRole?>(null) }
    var confirm by remember { mutableStateOf(false) }
    val images = remember(releases, query, role) { FirmwareCatalog.uf2Images(releases, role, query) }
    val selected: FirmwareImage? = images.firstOrNull { it.file.absoluteUrl == selectedUrl }
    val localPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            local = uri
            selectedUrl = null
            success = false
            error = null
        }
    }
    val drivePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { tree ->
        val source = local
        if (tree != null && (selected != null || source != null)) {
            busy = true
            success = false
            error = null
            fraction = null
            writing = false
            scope.launch {
                var temporary: File? = null
                try {
                    val image = if (selected != null) {
                        repository.download(selected.file, context.cacheDir) { done, total ->
                            fraction = if (total > 0) done.toFloat() / total else null
                        }
                    } else withContext(Dispatchers.IO) {
                        val target = File.createTempFile("meshify-", ".uf2", context.cacheDir)
                        temporary = target
                        checkNotNull(context.contentResolver.openInputStream(checkNotNull(source))).use { input ->
                            target.outputStream().use { output ->
                                val data = ByteArray(DEFAULT_BUFFER_SIZE)
                                var total = 0
                                while (true) {
                                    val read = input.read(data)
                                    if (read < 0) break
                                    total += read
                                    require(total <= MAX_UF2_BYTES) { "UF2 exceeds 4 MiB" }
                                    output.write(data, 0, read)
                                }
                            }
                        }
                        target
                    }
                    val size = image.length()
                    writing = true
                    fraction = null
                    NrfUf2Flasher.flash(context.contentResolver, tree, image) { done ->
                        fraction = done.toFloat() / size
                    }
                    success = true
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (failure: Exception) {
                    error = failure.localizedMessage ?: failure.javaClass.simpleName
                } finally {
                    temporary?.delete()
                    busy = false
                }
            }
        }
    }
    LaunchedEffect(retry) {
        loading = true
        catalogError = false
        try {
            releases = repository.load()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            catalogError = true
        } finally {
            loading = false
        }
    }

    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text(uiText("Проверьте модель платы", "Check the board model")) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(selected?.file?.name ?: local?.lastPathSegment.orEmpty(), style = MaterialTheme.typography.titleMedium)
                    Text(uiText("Убедитесь, что образ подходит вашей плате. После выбора диска UF2 сразу начнётся запись.",
                        "Make sure the image matches your board. Writing starts as soon as you select the UF2 drive."))
                }
            },
            confirmButton = {
                Button(onClick = { confirm = false; drivePicker.launch(null) }) {
                    Text(uiText("Выбрать диск", "Select drive"))
                }
            },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text(uiText("Отмена", "Cancel")) } },
        )
    }
    ModalBottomSheet(sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), onDismissRequest = { if (!busy) onDismiss() }, sheetGesturesEnabled = !busy) {
        Column(Modifier.fillMaxHeight(.94f).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("nRF52 · UF2", style = emphasizedHeadline)
            LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                item {
                    Surface(color = MaterialTheme.colorScheme.secondaryContainer, shape = MaterialTheme.shapes.large) {
                        Text(
                            uiText(
                                "Выберите образ для вашей платы. Переведите ноду в режим UF2, подключите через USB-OTG и выберите корень диска загрузчика.",
                                "Select an image for your exact board. Enter UF2 mode, connect over USB OTG and choose the root of the bootloader drive.",
                            ),
                            Modifier.padding(16.dp),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    OutlinedTextField(
                        query, { query = it; selectedUrl = null; success = false }, Modifier.fillMaxWidth(), enabled = !busy, singleLine = true,
                        label = { Text(uiText("Плата, роль или версия", "Board, role or version")) },
                    )
                    FilterChip(
                        selected = local != null,
                        onClick = { localPicker.launch(arrayOf("*/*")) },
                        enabled = !busy,
                        label = { Text(local?.lastPathSegment ?: uiText("Выбрать свой файл UF2", "Choose a local UF2 file"), maxLines = 2) },
                    )
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        (listOf(null) + FirmwareRole.entries).forEach { entry ->
                            FilterChip(
                                selected = role == entry, enabled = !busy,
                                onClick = { role = entry; selectedUrl = null; success = false },
                                label = { Text(entry?.let { uiText(it.russianLabel, it.englishLabel) } ?: uiText("Все", "All")) },
                            )
                        }
                    }
                }
                if (loading) item { LoadingIndicator() }
                if (catalogError) item {
                    TextButton(onClick = { retry++ }) { Text(uiText("Повторить загрузку каталога", "Retry catalogue download")) }
                }
                if (!loading && !catalogError && images.isEmpty()) item {
                    Text(uiText("Образы UF2 не найдены", "No UF2 images found"))
                }
                items(images, key = { it.file.absoluteUrl }) { image ->
                    val active = image == selected
                    Surface(
                        selected = active,
                        onClick = { selectedUrl = image.file.absoluteUrl; local = null; success = false; error = null },
                        enabled = !busy,
                        shape = MaterialTheme.shapes.medium,
                        color = if (active) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
                    ) {
                        Column(Modifier.fillMaxWidth().padding(12.dp)) {
                            Text(image.board, style = MaterialTheme.typography.titleMedium)
                            val variant = when {
                                "_radio_ble" in image.file.name.lowercase() -> " · Bluetooth"
                                "_radio_usb" in image.file.name.lowercase() -> " · USB"
                                else -> ""
                            }
                            Text(
                                "${uiText(image.release.role.russianLabel, image.release.role.englishLabel)} · ${image.release.version}$variant",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            }
            if (busy) {
                Text(if (writing) uiText("Запись UF2…", "Writing UF2…") else uiText("Подготовка образа…", "Preparing image…"))
                val progress = fraction
                if (progress == null) LinearWavyProgressIndicator(Modifier.fillMaxWidth())
                else LinearWavyProgressIndicator({ progress.coerceIn(0f, 1f) }, Modifier.fillMaxWidth())
            }
            if (success) Text(uiText("Файл записан. Дождитесь перезапуска ноды.", "File written. Wait for the node to restart."))
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            if (success && selected?.release?.role == FirmwareRole.CompanionFirmware &&
                selected.file.name.contains("_radio_ble", ignoreCase = true)) {
                Button(onClick = onCompanionFlashed, modifier = Modifier.fillMaxWidth()) {
                    Text(uiText("Настроить по Bluetooth", "Set up over Bluetooth"))
                }
            } else Button(
                onClick = { confirm = true },
                enabled = !busy && (selected != null || local != null),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Rounded.Usb, null)
                Spacer(Modifier.width(8.dp))
                Text(uiText("Проверить образ", "Review image"))
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}
