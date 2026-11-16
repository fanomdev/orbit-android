package com.orbit.app

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Faint radial blooms behind the app, in the accent color; glass reads on top of them. */
@Composable
private fun AmbientWash(isDark: Boolean) {
    val accent = MaterialTheme.colorScheme.primary
    Box(
        Modifier.fillMaxSize().drawBehind {
            if (isDark) {
                drawCircle(
                    brush = Brush.radialGradient(listOf(accent.copy(alpha = 0.10f), Color.Transparent), radius = size.minDimension * 0.62f),
                    center = androidx.compose.ui.geometry.Offset(size.width * 0.18f, size.height * 0.12f),
                    radius = size.minDimension * 0.62f,
                )
                drawCircle(
                    brush = Brush.radialGradient(listOf(accent.copy(alpha = 0.07f), Color.Transparent), radius = size.minDimension * 0.7f),
                    center = androidx.compose.ui.geometry.Offset(size.width * 0.95f, size.height * 0.78f),
                    radius = size.minDimension * 0.7f,
                )
            } else {
                drawCircle(
                    brush = Brush.radialGradient(listOf(accent.copy(alpha = 0.14f), Color.Transparent), radius = size.minDimension * 0.62f),
                    center = androidx.compose.ui.geometry.Offset(size.width * 0.18f, size.height * 0.12f),
                    radius = size.minDimension * 0.62f,
                )
            }
        }
    )
}

@Composable
fun OrbitCard(
    modifier: Modifier = Modifier,
    isDark: Boolean = isDarkTheme(Orbit.settings.value.theme),
    content: @Composable () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val fill = if (isDark) Color(0xB31A1A1D) else Color(0xE6FFFFFF)
    val edge = if (isDark) Color.White.copy(alpha = 0.09f) else Color.Black.copy(alpha = 0.06f)
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = fill,
        tonalElevation = 0.dp,
        shadowElevation = 10.dp,
    ) {
        Box(Modifier.border(1.dp, edge, RoundedCornerShape(18.dp))) {
            content()
        }
    }
}

@Composable
fun ScreenScroll(content: @Composable (Modifier) -> Unit) {
    val isDark = isDarkTheme(Orbit.settings.value.theme)
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground,
    ) {
        Box(Modifier.fillMaxSize()) {
            AmbientWash(isDark)
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(top = 10.dp, bottom = 32.dp),
            ) { content(Modifier.fillMaxWidth()) }
        }
    }
}

/** Progress ring: 0..1 track arc in the accent color. */
@Composable
fun RingProgress(progress: Float, modifier: Modifier = Modifier, strokeWidth: Dp = 10.dp) {
    val accent = MaterialTheme.colorScheme.primary
    val trackColor = MaterialTheme.colorScheme.outline
    Box(modifier.requiredSize(116.dp), contentAlignment = Alignment.Center) {
        androidx.compose.foundation.Canvas(Modifier.requiredSize(116.dp)) {
            val stroke = strokeWidth.toPx()
            drawArc(
                color = trackColor,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                style = Stroke(width = stroke),
            )
            drawArc(
                color = accent,
                startAngle = -90f,
                sweepAngle = 360f * progress.coerceIn(0f, 1f),
                useCenter = false,
                style = Stroke(width = stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round),
            )
        }
        androidx.compose.material3.Text(
            text = "${(progress * 100).toInt()}%",
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground,
        )
    }
}
