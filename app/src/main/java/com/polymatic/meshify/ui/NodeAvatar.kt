package com.polymatic.meshify.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@Composable
internal fun NodeAvatar(name: String, key: String, channel: Boolean = false) {
    val seed = key.hashCode().ushr(1)
    val colors = MaterialTheme.colorScheme
    val tone = when (seed % 3) {
        0 -> colors.primaryContainer
        1 -> colors.secondaryContainer
        else -> colors.tertiaryContainer
    }
    val corner = if (channel) 12.dp else 20.dp
    Surface(color = tone, shape = RoundedCornerShape(corner, 12.dp, corner, 12.dp)) {
        Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
            val ink = LocalContentColor.current
            Canvas(Modifier.matchParentSize()) {
                val r = size.width
                drawCircle(ink.copy(alpha = .09f), r * .64f, Offset(r * .85f, r))
                drawCircle(ink.copy(alpha = .12f), r * .21f, Offset(r * .12f, r * .1f))
            }
            val label = name.trim().ifBlank { "?" }
            Text(if (channel) "#" else label.substring(0, label.offsetByCodePoints(0, 1)).uppercase(),
                style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 1)
        }
    }
}
