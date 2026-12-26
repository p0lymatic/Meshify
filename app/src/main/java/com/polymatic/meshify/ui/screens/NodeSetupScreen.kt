package com.polymatic.meshify.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.SettingsInputAntenna
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.polymatic.meshify.mesh.MeshProtocol
import com.polymatic.meshify.mesh.NodeInfo
import com.polymatic.meshify.ui.NodeSetupSettings
import com.polymatic.meshify.ui.NodeSetupStatus
import com.polymatic.meshify.ui.uiText
import java.util.Locale
import kotlin.math.roundToInt

private enum class RadioPreset(
    val ru: String,
    val en: String,
    val frequencyHz: Int,
    val bandwidthHz: Int,
    val spreadingFactor: Int,
    val codingRate: Int,
) {
    Russia("Россия · Москва", "Russia · Moscow", 868_731_000, 62_500, 7, 7),
    Usa("США", "USA", 910_525_000, 62_500, 7, 5),
    Europe("Европа", "Europe", 869_618_000, 62_500, 8, 8),
    Krasnodar("Краснодар", "Krasnodar", 868_900_000, 62_500, 8, 6),
}

private fun frequencyText(hz: Int): String =
    String.format(Locale.ROOT, "%.3f", hz / 1_000_000.0)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)
@Composable
internal fun NodeSetupScreen(
    node: NodeInfo,
    address: String,
    status: NodeSetupStatus,
    readTimedOut: Boolean,
    onReconnect: () -> Unit,
    onRetryRead: () -> Unit,
    onPostpone: () -> Unit,
    onApply: (NodeSetupSettings) -> Unit,
) {
    val ready = node.publicKey != null
    val applying = status == NodeSetupStatus.Applying
    var step by rememberSaveable(address) { mutableIntStateOf(2) }
    var name by rememberSaveable(address, ready) { mutableStateOf(node.name.orEmpty()) }
    var frequency by rememberSaveable(address, ready) {
        mutableStateOf(node.frequencyHz?.let(::frequencyText).orEmpty())
    }
    var bandwidth by rememberSaveable(address, ready) {
        mutableIntStateOf(node.bandwidthHz?.takeIf { it in loraBandwidthsHz } ?: 62_500)
    }
    var sf by rememberSaveable(address, ready) {
        mutableIntStateOf(node.spreadingFactor?.takeIf { it in 5..12 } ?: 7)
    }
    var cr by rememberSaveable(address, ready) {
        val rate = node.codingRate?.let { if (it in 1..4) it + 4 else it }
        mutableIntStateOf(rate?.takeIf { it in 5..8 } ?: 5)
    }
    val maxPower = node.maxTxPowerDbm ?: 22
    var power by rememberSaveable(address, ready) {
        mutableStateOf((node.txPowerDbm?.takeIf { it in 0..maxPower } ?: 0).toString())
    }

    val trimmedName = name.trim()
    val nameValid = trimmedName.isNotEmpty() && '\u0000' !in trimmedName &&
        trimmedName.encodeToByteArray().size <= MeshProtocol.maxNodeNameBytes
    val hz = frequency.replace(',', '.').toDoubleOrNull()
        ?.takeIf { it.isFinite() }
        ?.let { (it * 1_000).roundToInt() }
        ?.takeIf { it in MeshProtocol.radioFrequencyKHz }
        ?.times(1_000)
    val tx = power.toIntOrNull()?.takeIf { it in 0..maxPower }
    val settings = if (nameValid && hz != null && tx != null) {
        NodeSetupSettings(trimmedName, hz, bandwidth, sf, cr, tx)
    } else null
    val canContinue = ready && !applying && if (step == 2) nameValid else settings != null
    val back: () -> Unit = {
        if (step > 2) step -= 1 else onReconnect()
    }
    BackHandler { if (!applying) back() }
    val motion = MaterialTheme.motionScheme

    Scaffold(
        modifier = Modifier.imePadding(),
        topBar = {
            TopAppBar(
                title = { Text(uiText("Настройка ноды", "Node setup")) },
                navigationIcon = {
                    IconButton(onClick = back, enabled = !applying) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, uiText("Назад", "Back"))
                    }
                },
                actions = {
                    TextButton(onClick = onPostpone, enabled = !applying) {
                        Text(uiText("Позже", "Later"))
                    }
                },
            )
        },
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
                Box(Modifier.fillMaxWidth().navigationBarsPadding(), contentAlignment = Alignment.Center) {
                    Row(
                        Modifier.widthIn(max = 600.dp).fillMaxWidth().padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Button(
                            modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                            enabled = canContinue,
                            onClick = {
                                if (step < 4) step++ else settings?.let(onApply)
                            },
                        ) {
                            Text(when {
                                applying -> uiText("Проверяем…", "Verifying…")
                                step == 4 -> uiText("Применить настройки", "Apply settings")
                                else -> uiText("Продолжить", "Continue")
                            })
                        }
                    }
                }
            }
        },
    ) { padding ->
        Box(
            Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                Modifier.widthIn(max = 600.dp).fillMaxWidth().padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    uiText("Шаг $step из 4", "Step $step of 4"),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                LinearWavyProgressIndicator(progress = { step / 4f }, modifier = Modifier.fillMaxWidth())
                AnimatedContent(
                    targetState = step,
                    modifier = Modifier.weight(1f, fill = false),
                    transitionSpec = {
                        val advance = targetState > initialState
                        val enter = fadeIn(motion.defaultEffectsSpec()) +
                            slideInVertically(motion.defaultSpatialSpec()) { if (advance) it / 12 else -it / 12 }
                        enter togetherWith fadeOut(motion.fastEffectsSpec())
                    },
                    label = "Node setup step",
                ) { currentStep ->
                    Column(
                        Modifier.verticalScroll(rememberScrollState()).padding(vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        val (title, description, icon) = when (currentStep) {
                            2 -> Triple(
                                uiText("Имя ноды", "Name your node"),
                                uiText("Под этим именем вас увидят в MeshCore.", "This name identifies you in MeshCore."),
                                Icons.Rounded.Edit,
                            )
                            3 -> Triple(
                                uiText("Параметры радио", "Radio settings"),
                                uiText("Выберите профиль вашей сети или задайте параметры вручную.",
                                    "Choose your network’s preset or enter the parameters manually."),
                                Icons.Rounded.SettingsInputAntenna,
                            )
                            else -> Triple(
                                uiText("Проверьте настройки", "Review settings"),
                                uiText("Подтвердите параметры, чтобы записать их на ноду.", "Confirm to write these settings to the node."),
                                Icons.Rounded.Check,
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(28.dp),
                            color = MaterialTheme.colorScheme.primaryContainer,
                        ) {
                            Column(
                                Modifier.fillMaxWidth().padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = MaterialTheme.colorScheme.primary,
                                ) {
                                    Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                                        Icon(icon, contentDescription = null)
                                    }
                                }
                                Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
                                Text(description, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                        if (!ready && readTimedOut) {
                            Text(
                                uiText("Нода не ответила на запрос параметров.", "The node did not respond to the settings request."),
                                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                                color = MaterialTheme.colorScheme.error,
                            )
                            OutlinedButton(onClick = onRetryRead) {
                                Text(uiText("Повторить чтение", "Retry reading"))
                            }
                        } else if (!ready) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                LoadingIndicator()
                                Text(
                                    uiText("Читаем параметры ноды по Bluetooth…", "Reading node settings over Bluetooth…"),
                                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                                )
                            }
                        } else when (currentStep) {
                            2 -> {
                                Text(node.model?.let { "$it · $address" } ?: address, style = MaterialTheme.typography.bodyMedium)
                                OutlinedTextField(
                                    value = name,
                                    onValueChange = { name = it },
                                    modifier = Modifier.fillMaxWidth(),
                                    label = { Text(uiText("Имя ноды", "Node name")) },
                                    supportingText = {
                                        Text(uiText("До ${MeshProtocol.maxNodeNameBytes} байт UTF-8",
                                            "Up to ${MeshProtocol.maxNodeNameBytes} UTF-8 bytes"))
                                    },
                                    isError = name.isNotEmpty() && !nameValid,
                                    singleLine = true,
                                )
                            }
                            3 -> {
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    RadioPreset.entries.forEach { preset ->
                                        FilterChip(
                                            selected = hz == preset.frequencyHz && bandwidth == preset.bandwidthHz &&
                                                sf == preset.spreadingFactor && cr == preset.codingRate,
                                            onClick = {
                                                frequency = frequencyText(preset.frequencyHz)
                                                bandwidth = preset.bandwidthHz
                                                sf = preset.spreadingFactor
                                                cr = preset.codingRate
                                            },
                                            label = { Text(uiText(preset.ru, preset.en)) },
                                        )
                                    }
                                }
                                OutlinedTextField(
                                    value = frequency,
                                    onValueChange = { frequency = it },
                                    modifier = Modifier.fillMaxWidth(),
                                    label = { Text(uiText("Частота (МГц)", "Frequency (MHz)")) },
                                    isError = frequency.isNotBlank() && hz == null,
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                )
                                val bandwidthUnit = uiText("кГц", "kHz")
                                RadioChoiceRow(uiText("Полоса", "Bandwidth"), loraBandwidthsHz, bandwidth, {
                                    "${it / 1000.0} $bandwidthUnit"
                                }) { bandwidth = it }
                                RadioChoiceRow(uiText("Расширение спектра", "Spreading factor"), (5..12).toList(), sf, { "SF$it" }) { sf = it }
                                RadioChoiceRow(uiText("Кодирование", "Coding rate"), (5..8).toList(), cr, { "4/$it" }) { cr = it }
                                OutlinedTextField(
                                    value = power,
                                    onValueChange = { power = it },
                                    modifier = Modifier.fillMaxWidth(),
                                    label = { Text(uiText("Мощность TX (дБм)", "TX power (dBm)")) },
                                    supportingText = { Text(uiText("0–$maxPower дБм", "0–$maxPower dBm")) },
                                    isError = power.isNotBlank() && tx == null,
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                )
                            }
                            4 -> {
                                val preset = RadioPreset.entries.firstOrNull {
                                    hz == it.frequencyHz && bandwidth == it.bandwidthHz &&
                                        sf == it.spreadingFactor && cr == it.codingRate
                                }
                                Surface(
                                    shape = MaterialTheme.shapes.large,
                                    color = MaterialTheme.colorScheme.surfaceContainer,
                                ) {
                                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        SetupSummaryRow(uiText("Имя", "Name"), trimmedName)
                                        SetupSummaryRow(uiText("Радиопрофиль", "Radio preset"),
                                            preset?.let { uiText(it.ru, it.en) } ?: uiText("Ручной", "Custom"))
                                        SetupSummaryRow(uiText("Частота", "Frequency"), uiText("${hz?.let(::frequencyText)} МГц", "${hz?.let(::frequencyText)} MHz"))
                                        SetupSummaryRow(uiText("Полоса", "Bandwidth"), uiText("${bandwidth / 1000.0} кГц", "${bandwidth / 1000.0} kHz"))
                                        SetupSummaryRow(uiText("Расширение спектра", "Spreading factor"), "SF$sf")
                                        SetupSummaryRow(uiText("Кодирование", "Coding rate"), "4/$cr")
                                        SetupSummaryRow(uiText("Мощность TX", "TX power"), uiText("$power дБм", "$power dBm"))
                                    }
                                }
                                if (applying) LoadingIndicator(Modifier.align(Alignment.CenterHorizontally))
                                if (status == NodeSetupStatus.Unconfirmed) {
                                    Text(
                                        uiText("Нода не подтвердила все параметры. Проверьте значения и повторите запись.",
                                            "The node did not confirm all settings. Check the values and try applying them again."),
                                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                                        color = MaterialTheme.colorScheme.error,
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
private fun SetupSummaryRow(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyLarge)
    }
}
