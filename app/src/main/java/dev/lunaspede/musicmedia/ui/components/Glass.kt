package dev.lunaspede.musicmedia.ui.components

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.lunaspede.musicmedia.ui.theme.GlassBorder
import dev.lunaspede.musicmedia.ui.theme.GlassBorderSoft

@Composable
fun GlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    strong: Boolean = false,
    content: @Composable BoxScope.() -> Unit
) {
    val top = if (strong) Color(0x42FFFFFF) else Color(0x2BFFFFFF)
    val bottom = if (strong) Color(0x14FFFFFF) else Color(0x0AFFFFFF)
    val border = Brush.linearGradient(
        colors = listOf(GlassBorder, GlassBorderSoft, Color(0x22FFFFFF)),
        start = Offset.Zero,
        end = Offset.Infinite
    )
    Box(
        modifier = modifier
            .clip(shape)
            .background(Brush.verticalGradient(listOf(top, bottom)))
            .border(1.dp, border, shape)
            .drawBehind {
                // subtle top highlight
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(Color(0x22FFFFFF), Color.Transparent),
                        startY = 0f,
                        endY = size.height * 0.45f
                    )
                )
            }
    ) {
        content()
    }
}

@Composable
fun LiquidBackground(modifier: Modifier = Modifier, accentA: Color, accentB: Color) {
    Box(
        modifier = modifier
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF070B10), Color(0xFF0C131B), Color(0xFF0A1017))
                )
            )
            .drawBehind {
                // big soft blobs to sell the "liquid" depth
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(accentA.copy(alpha = 0.55f), Color.Transparent),
                        center = Offset(size.width * 0.2f, size.height * 0.18f),
                        radius = size.minDimension * 0.7f
                    ),
                    radius = size.minDimension * 0.7f,
                    center = Offset(size.width * 0.2f, size.height * 0.18f)
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(accentB.copy(alpha = 0.45f), Color.Transparent),
                        center = Offset(size.width * 0.85f, size.height * 0.35f),
                        radius = size.minDimension * 0.65f
                    ),
                    radius = size.minDimension * 0.65f,
                    center = Offset(size.width * 0.85f, size.height * 0.35f)
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0xFF7FF0D6).copy(alpha = 0.18f), Color.Transparent),
                        center = Offset(size.width * 0.5f, size.height * 0.9f),
                        radius = size.minDimension * 0.8f
                    ),
                    radius = size.minDimension * 0.8f,
                    center = Offset(size.width * 0.5f, size.height * 0.9f)
                )
            }
    )
}

fun Modifier.glassBlur(radius: Dp = 30.dp): Modifier {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) this.blur(radius) else this
}
