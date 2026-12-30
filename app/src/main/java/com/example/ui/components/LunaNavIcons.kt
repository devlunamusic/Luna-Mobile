package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer

@Composable
internal fun LunaNavHomeIcon(
    selected: Boolean,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(
        modifier = modifier.graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen),
    ) {
        val s = size.minDimension / 24f
        val housePath = Path().apply {
            // Rounded house silhouette with smooth roof peak and rounded base corners
            moveTo(10.7f * s, 3.35f * s)
            quadraticTo(12.0f * s, 2.35f * s, 13.3f * s, 3.35f * s)
            lineTo(19.6f * s, 8.35f * s)
            quadraticTo(20.6f * s, 9.15f * s, 20.6f * s, 10.45f * s)
            lineTo(20.6f * s, 17.9f * s)
            quadraticTo(20.6f * s, 20.6f * s, 17.9f * s, 20.6f * s)
            lineTo(6.1f * s, 20.6f * s)
            quadraticTo(3.4f * s, 20.6f * s, 3.4f * s, 17.9f * s)
            lineTo(3.4f * s, 10.45f * s)
            quadraticTo(3.4f * s, 9.15f * s, 4.4f * s, 8.35f * s)
            close()
        }
        val smilePath = Path().apply {
            moveTo(9.35f * s, 14.3f * s)
            quadraticTo(12.0f * s, 16.45f * s, 14.65f * s, 14.3f * s)
        }

        if (selected) {
            drawPath(path = housePath, color = tint, style = Fill)
            drawPath(
                path = smilePath,
                color = Color.Transparent,
                style = Stroke(width = 2.0f * s, cap = StrokeCap.Round),
                blendMode = BlendMode.Clear,
            )
        } else {
            drawPath(
                path = housePath,
                color = tint,
                style = Stroke(width = 1.85f * s, cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
            drawPath(
                path = smilePath,
                color = tint,
                style = Stroke(width = 1.85f * s, cap = StrokeCap.Round),
            )
        }
    }
}

@Composable
internal fun LunaNavSearchIcon(
    selected: Boolean,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val s = size.minDimension / 24f
        val stroke = (if (selected) 2.35f else 1.85f) * s
        drawCircle(
            color = tint,
            radius = 6.6f * s,
            center = Offset(10.6f * s, 10.6f * s),
            style = Stroke(width = stroke),
        )
        drawLine(
            color = tint,
            start = Offset(15.45f * s, 15.45f * s),
            end = Offset(20.3f * s, 20.3f * s),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
    }
}

@Composable
internal fun LunaNavLibraryIcon(
    selected: Boolean,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(
        modifier = modifier.graphicsLayer(compositingStrategy = CompositingStrategy.Offscreen),
    ) {
        val s = size.minDimension / 24f
        val stroke = 1.85f * s

        // Top stepped stack bar
        drawLine(
            color = tint,
            start = Offset(8.2f * s, 3.6f * s),
            end = Offset(15.8f * s, 3.6f * s),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )

        // Middle stepped layer
        val midPath = Path().apply {
            moveTo(5.8f * s, 7.6f * s)
            lineTo(5.8f * s, 7.2f * s)
            quadraticTo(5.8f * s, 6.2f * s, 6.9f * s, 6.2f * s)
            lineTo(17.1f * s, 6.2f * s)
            quadraticTo(18.2f * s, 6.2f * s, 18.2f * s, 7.2f * s)
            lineTo(18.2f * s, 7.6f * s)
        }
        drawPath(
            path = midPath,
            color = tint,
            style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round),
        )

        // Front rounded album card
        val frontTopLeft = Offset(3.8f * s, 8.9f * s)
        val frontSize = Size(16.4f * s, 11.7f * s)
        val frontRadius = CornerRadius(3.1f * s, 3.1f * s)
        val dashStart = Offset(9.8f * s, 16.5f * s)
        val dashEnd = Offset(14.2f * s, 16.5f * s)

        if (selected) {
            drawRoundRect(
                color = tint,
                topLeft = frontTopLeft,
                size = frontSize,
                cornerRadius = frontRadius,
                style = Fill,
            )
            drawLine(
                color = Color.Transparent,
                start = dashStart,
                end = dashEnd,
                strokeWidth = 1.95f * s,
                cap = StrokeCap.Round,
                blendMode = BlendMode.Clear,
            )
        } else {
            drawRoundRect(
                color = tint,
                topLeft = frontTopLeft,
                size = frontSize,
                cornerRadius = frontRadius,
                style = Stroke(width = stroke),
            )
            drawLine(
                color = tint,
                start = dashStart,
                end = dashEnd,
                strokeWidth = stroke,
                cap = StrokeCap.Round,
            )
        }
    }
}
