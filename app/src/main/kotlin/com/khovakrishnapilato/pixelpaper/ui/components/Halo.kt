package com.khovakrishnapilato.pixelpaper.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/**
 * Rings that spread from the main action and fade. They are drawn, not composed, and rest between one breath and the
 * next, so that a still screen goes back to costing nothing. With animations off in the system there are none.
 */
@Composable
fun Halo(color: Color, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val breath = remember { Animatable(0f) }
    LaunchedEffect(breath) {
        while (true) {
            delay(REST_MILLIS)
            breath.snapTo(0f)
            breath.animateTo(1f, tween(BREATH_MILLIS, easing = LinearOutSlowInEasing))
        }
    }
    Box(
        modifier.drawBehind {
            val now = breath.value
            if (now == 0f || now == 1f) return@drawBehind
            for (ring in 0 until RINGS) {
                val progress = ((now - ring * LAG) / (1f - LAG * (RINGS - 1))).coerceIn(0f, 1f)
                if (progress == 0f || progress == 1f) continue
                val grown = REACH.toPx() * progress
                drawRoundRect(
                    color = color,
                    topLeft = Offset(-grown, -grown),
                    size = Size(size.width + 2 * grown, size.height + 2 * grown),
                    cornerRadius = CornerRadius(CORNER.toPx() + grown),
                    alpha = (1f - progress) * GLOW,
                )
            }
        },
    ) { content() }
}

private const val REST_MILLIS = 1_400L
private const val BREATH_MILLIS = 1_800
private const val RINGS = 2
private const val LAG = 0.28f
private const val GLOW = 0.34f
private val REACH = 22.dp
private val CORNER = 20.dp
