package com.geostep.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp

/**
 * 克制的苹果极简磨砂玻璃外观。
 * 保持高可读性与低过度绘制功耗，深色主题下呈现细腻石墨玻璃质感。
 */
private fun glassTint(isDark: Boolean, strength: Float): Brush {
    val top = Color.White.copy(alpha = if (isDark) 0.08f * strength else 0.46f * strength)
    val bottom = Color.White.copy(alpha = if (isDark) 0.02f * strength else 0.14f * strength)
    return Brush.verticalGradient(listOf(top, bottom))
}

private fun glassStroke(isDark: Boolean, strength: Float): Brush {
    val bright = if (isDark) Color.White.copy(alpha = 0.22f * strength) else Color.White.copy(alpha = 0.90f * strength)
    val dim = if (isDark) Color.White.copy(alpha = 0.06f * strength) else Color(0xFFCBD5E1).copy(alpha = 0.45f * strength)
    return Brush.linearGradient(
        colors = listOf(bright, dim, dim, bright),
        start = Offset.Zero,
        end = Offset.Infinite,
    )
}

internal fun Modifier.liquidGlass(
    shape: Shape = RoundedCornerShape(24.dp),
    strength: Float = 0.35f,
    shadowElevation: Float = 12f,
    veilAlpha: Float = 0.93f,
): Modifier = composed {
    val dark = MaterialTheme.colorScheme.background.luminanceIsDark()
    val tint = glassTint(dark, strength)
    val stroke = glassStroke(dark, strength)
    val veil = MaterialTheme.colorScheme.surface.copy(alpha = if (dark) 0.90f else veilAlpha)
    this
        .shadow(
            elevation = shadowElevation.dp,
            shape = shape,
            clip = false,
            ambientColor = Color.Black.copy(alpha = if (dark) 0.45f else 0.10f),
            spotColor = Color.Black.copy(alpha = if (dark) 0.45f else 0.10f),
        )
        .clip(shape)
        .background(veil)
        .background(tint)
        .border(width = 0.9.dp, brush = stroke, shape = shape)
        .drawWithContent {
            drawContent()
            val highlight = Color.White.copy(alpha = if (dark) 0.12f else 0.60f)
            drawLine(
                color = highlight,
                start = Offset(size.width * 0.14f, 1f),
                end = Offset(size.width * 0.86f, 1f),
                strokeWidth = 1.2f,
            )
        }
}

internal fun Modifier.liquidGlassChip(
    shape: Shape = RoundedCornerShape(50),
    strength: Float = 0.30f,
    veilAlpha: Float = 0.90f,
): Modifier = composed {
    val dark = MaterialTheme.colorScheme.background.luminanceIsDark()
    this
        .shadow(
            elevation = 4.dp,
            shape = shape,
            clip = false,
            ambientColor = Color.Black.copy(alpha = if (dark) 0.30f else 0.06f),
            spotColor = Color.Black.copy(alpha = if (dark) 0.30f else 0.06f),
        )
        .clip(shape)
        .background(MaterialTheme.colorScheme.surface.copy(alpha = if (dark) 0.88f else veilAlpha))
        .background(glassTint(dark, strength))
        .border(0.8.dp, glassStroke(dark, strength), shape)
}

@Composable
internal fun GlassPanel(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    strength: Float = 0.35f,
    shadowElevation: Float = 12f,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(modifier.liquidGlass(shape, strength, shadowElevation), content = content)
}

private fun Color.luminanceIsDark(): Boolean {
    val l = 0.2126f * red + 0.7152f * green + 0.0722f * blue
    return l < 0.5f
}
