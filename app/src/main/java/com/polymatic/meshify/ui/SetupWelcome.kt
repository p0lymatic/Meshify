package com.polymatic.meshify.ui

import androidx.compose.animation.core.*
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.graphics.Brush
import kotlin.math.*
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

    val motion = MaterialTheme.motionScheme
    val pulse = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        entered = true
        pulse.animateTo(1f, motion.slowEffectsSpec())
        pulse.snapTo(0f)
        pulse.animateTo(1f, motion.slowEffectsSpec())
    }
    val spread by animateFloatAsState(if (entered) 1f else .35f, motion.slowSpatialSpec(), label = "Mesh expansion")
    val reveal by animateFloatAsState(if (entered) 1f else 0f, motion.slowEffectsSpec(), label = "Mesh reveal")
    val colors = MaterialTheme.colorScheme

    Column(
        Modifier.widthIn(max = 480.dp).fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically),
    ) {
        Surface(
            modifier = Modifier.fillMaxWidth().aspectRatio(1.08f),
            shape = RoundedCornerShape(48.dp),
            color = colors.primaryContainer,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Canvas(Modifier.fillMaxSize()) {
                    drawRect(Brush.linearGradient(listOf(colors.tertiaryContainer, colors.primaryContainer, colors.secondaryContainer)))
                    val radius = size.minDimension * .37f * spread
                    val points = List(7) { i ->
                        val angle = 2 * PI * i / 7 - PI / 2 + (1 - spread) * .85
                        center + Offset(cos(angle).toFloat(), sin(angle).toFloat()) * radius
                    }
                    val link = colors.onPrimaryContainer.copy(alpha = .24f * reveal)
                    points.forEachIndexed { i, node ->
                        drawLine(link, node, points[(i + 1) % points.size], 1.dp.toPx())
                        drawLine(link, center, node, 2.dp.toPx())
                        val signal = center + (node - center) * pulse.value
                        drawCircle(colors.primary.copy(alpha = reveal), 4.dp.toPx(), signal)
                    }
                    drawCircle(colors.primary.copy(alpha = .5f * (1 - pulse.value)), radius * pulse.value, style = Stroke(2.dp.toPx()))
                    points.forEachIndexed { i, node ->
                        val ink = when (i % 3) { 0 -> colors.tertiary; 1 -> colors.primary; else -> colors.secondary }
                        val r = radius * (if (i % 2 == 0) .13f else .09f)
                        drawCircle(colors.surface, r + 3.dp.toPx(), node)
                        drawCircle(ink, r, node)
                        drawCircle(colors.surface, r * .34f, node)
                    }
                    repeat(10) { i ->
                        val angle = PI * i / 5 + spread
                        drawCircle(colors.primary, radius * .21f,
                            center + Offset(cos(angle).toFloat(), sin(angle).toFloat()) * (radius * .32f))
                    }
                }
                Surface(
                    modifier = Modifier.size(72.dp).graphicsLayer { rotationZ = (spread - 1) * 90; scaleX = spread; scaleY = spread; alpha = reveal },
                    color = colors.primary,
                    shape = RoundedCornerShape(28.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Rounded.SettingsInputAntenna, null, Modifier.size(36.dp))
                    }
                }
            }
        }
        Text("Meshify", style = MaterialTheme.typography.displayMedium, fontWeight = FontWeight.Bold,
            modifier = Modifier.graphicsLayer { alpha = reveal; translationY = (1 - spread) * size.height })
        Text(
            uiText("Подключите ноду MeshCore по Bluetooth, чтобы общаться по радио.", "Connect a MeshCore node over Bluetooth to start messaging over radio."),
            style = MaterialTheme.typography.bodyLarge,
            color = colors.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Button(onClick = onStart, modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp),
            shapes = ButtonDefaults.shapes(pressedShape = MaterialTheme.shapes.large)) {
            Text(uiText("Начать настройку", "Start setup"), style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.width(12.dp))
            Icon(Icons.AutoMirrored.Rounded.ArrowForward, null)
        }
    }
}

@Composable
internal fun SetupProgress(step: Int) {
    val motion = MaterialTheme.motionScheme
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(uiText("Шаг $step из 4", "Step $step of 4"), style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary)
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            for (index in 1..4) {
                val weight by animateFloatAsState(if (step == index) 2f else 1f, motion.defaultSpatialSpec())
                val tone by androidx.compose.animation.animateColorAsState(when {
                    index < step -> MaterialTheme.colorScheme.secondary
                    index == step -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.surfaceContainerHighest
                }, motion.defaultEffectsSpec())
                Surface(Modifier.weight(weight).height(8.dp), color = tone, shape = RoundedCornerShape(4.dp)) {}
            }
        }
    }
}
