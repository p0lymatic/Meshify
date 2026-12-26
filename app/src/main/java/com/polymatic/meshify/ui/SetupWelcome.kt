package com.polymatic.meshify.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.SettingsInputAntenna
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

@Composable
internal fun SetupWelcome(onStart: () -> Unit) {
    var entered by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { entered = true }
    val motion = MaterialTheme.motionScheme
    val spread by animateFloatAsState(if (entered) 1f else .35f, motion.slowSpatialSpec(), label = "Mesh expansion")
    val reveal by animateFloatAsState(if (entered) 1f else 0f, motion.slowEffectsSpec(), label = "Mesh reveal")
    val colors = MaterialTheme.colorScheme

    Column(
        Modifier.widthIn(max = 480.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth().aspectRatio(1.35f),
            shape = RoundedCornerShape(48.dp),
            color = colors.primaryContainer,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    val radius = size.minDimension * .34f * spread
                    val points = listOf(Offset(-1f, -.22f), Offset(-.46f, .85f), Offset(.58f, .72f), Offset(.95f, -.4f), Offset(.12f, -.94f))
                    drawCircle(colors.onPrimaryContainer.copy(alpha = .17f * reveal), radius, style = Stroke(1.dp.toPx()))
                    points.forEachIndexed { index, point ->
                        val node = center + point * radius
                        drawLine(colors.onPrimaryContainer.copy(alpha = .28f * reveal), center, node, 2.dp.toPx())
                        drawCircle((if (index % 2 == 0) colors.primary else colors.tertiary).copy(alpha = reveal), 7.dp.toPx(), node)
                    }
                }
                Surface(
                    modifier = Modifier.size(72.dp).graphicsLayer { scaleX = spread; scaleY = spread; alpha = reveal },
                    color = colors.primary,
                    shape = RoundedCornerShape(28.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.SettingsInputAntenna, null, Modifier.size(36.dp))
                    }
                }
            }
        }
        Text(uiText("Добро пожаловать в Meshify", "Welcome to Meshify"), style = emphasizedHeadline, textAlign = TextAlign.Center)
        Text(
            uiText("Подключите ноду MeshCore по Bluetooth, чтобы общаться по радио.", "Connect a MeshCore node over Bluetooth to start messaging over radio."),
            style = MaterialTheme.typography.bodyLarge,
            color = colors.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Button(onClick = onStart, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
            Text(uiText("Начать настройку", "Start setup"))
        }
    }
}
