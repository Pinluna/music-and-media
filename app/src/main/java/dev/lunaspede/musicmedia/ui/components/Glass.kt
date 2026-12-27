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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.lunaspede.musicmedia.ui.theme.GlassBorder
import dev.lunaspede.musicmedia.ui.theme.GlassBorderSoft

@Composable
fun GlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    strong: Boolean = false,
    tint: Color = Color.White,
    content: @Composable BoxScope.() -> Unit
) {
    val top = if (strong) tint.copy(alpha = 0.20f) else tint.copy(alpha = 0.12f)
    val mid = if (strong) tint.copy(alpha = 0.08f) else tint.copy(alpha = 0.05f)
    val bottom = if (strong) Color(0x14FFFFFF) else Color(0x08FFFFFF)
    val border = Brush.linearGradient(
        colors = listOf(
            Color.White.copy(alpha = 0.55f),
            GlassBorderSoft,
            Color.White.copy(alpha = 0.10f),
            Color.White.copy(alpha = 0.35f)
        ),
        start = Offset.Zero,
        end = Offset.Infinite
    )
    Box(
        modifier = modifier
            .shadow(
                elevation = if (strong) 18.dp else 10.dp,
                shape = shape,
                ambientColor = Color(0x55000000),
                spotColor = Color(0x66000000)
            )
            .clip(shape)
            .background(
                Brush.verticalGradient(
                    listOf(top, mid, bottom)
                )
            )
            .border(1.dp, border, shape)
            .drawBehind {
                // top specular sheen
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(Color.White.copy(alpha = 0.28f), Color.Transparent),
                        startY = 0f,
                        endY = size.height * 0.35f
                    ),
                    cornerRadius = CornerRadius(24.dp.toPx(), 24.dp.toPx())
                )
                // diagonal reflection streak
                drawRoundRect(
                    brush = Brush.linearGradient(
                        colors = listOf(
                            Color.Transparent,
                            Color.White.copy(alpha = 0.10f),
                            Color.Transparent
                        ),
                        start = Offset(size.width * 0.05f, 0f),
                        end = Offset(size.width * 0.45f, size.height * 0.7f)
                    ),
                    cornerRadius = CornerRadius(24.dp.toPx(), 24.dp.toPx())
                )
                // inner bottom depth shadow
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.20f)),
                        startY = size.height * 0.65f,
                        endY = size.height
                    ),
                    cornerRadius = CornerRadius(24.dp.toPx(), 24.dp.toPx())
                )
                // subtle inner edge
                drawRoundRect(
                    brush = Brush.verticalGradient(
                        listOf(Color.White.copy(alpha = 0.10f), Color.Transparent)
                    ),
                    topLeft = Offset(1.dp.toPx(), 1.dp.toPx()),
                    size = Size((size.width - 2.dp.toPx()).coerceAtLeast(0f), (size.height - 2.dp.toPx()).coerceAtLeast(0f)),
                    cornerRadius = CornerRadius(23.dp.toPx(), 23.dp.toPx()),
                    style = Stroke(width = 1.dp.toPx())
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
                    listOf(Color(0xFF04070C), Color(0xFF0A121B), Color(0xFF081019))
                )
            )
            .drawBehind {
                // deep ambient blobs
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(accentA.copy(alpha = 0.55f), Color.Transparent),
                        center = Offset(size.width * 0.18f, size.height * 0.16f),
                        radius = size.minDimension * 0.75f
                    ),
                    radius = size.minDimension * 0.75f,
                    center = Offset(size.width * 0.18f, size.height * 0.16f)
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(accentB.copy(alpha = 0.42f), Color.Transparent),
                        center = Offset(size.width * 0.86f, size.height * 0.34f),
                        radius = size.minDimension * 0.68f
                    ),
                    radius = size.minDimension * 0.68f,
                    center = Offset(size.width * 0.86f, size.height * 0.34f)
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0xFF7FF0D6).copy(alpha = 0.14f), Color.Transparent),
                        center = Offset(size.width * 0.52f, size.height * 0.88f),
                        radius = size.minDimension * 0.85f
                    ),
                    radius = size.minDimension * 0.85f,
                    center = Offset(size.width * 0.52f, size.height * 0.88f)
                )
                // glassy depth highlight
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color.White.copy(alpha = 0.08f), Color.Transparent),
                        center = Offset(size.width * 0.25f, size.height * 0.28f),
                        radius = size.minDimension * 0.28f
                    ),
                    radius = size.minDimension * 0.28f,
                    center = Offset(size.width * 0.25f, size.height * 0.28f)
                )
                // vignette
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.35f)),
                        center = Offset(size.width * 0.5f, size.height * 0.45f),
                        radius = size.maxDimension * 0.85f
                    )
                )
            }
    )
}

@Composable
fun VoidBackground(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .background(Color(0xFF020308))
            .drawBehind {
                // infinite void layers
                drawRect(
                    Brush.radialGradient(
                        colors = listOf(Color(0xFF0A1020), Color(0xFF020308), Color.Black),
                        center = Offset(size.width * 0.5f, size.height * 0.45f),
                        radius = size.maxDimension * 0.9f
                    )
                )
                // distant nebulae
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0xFF3A1A5A).copy(alpha = 0.35f), Color.Transparent),
                        center = Offset(size.width * 0.2f, size.height * 0.25f),
                        radius = size.minDimension * 0.55f
                    ), radius = size.minDimension * 0.55f,
                    center = Offset(size.width * 0.2f, size.height * 0.25f)
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0xFF0E3A5A).copy(alpha = 0.30f), Color.Transparent),
                        center = Offset(size.width * 0.8f, size.height * 0.7f),
                        radius = size.minDimension * 0.6f
                    ), radius = size.minDimension * 0.6f,
                    center = Offset(size.width * 0.8f, size.height * 0.7f)
                )
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color(0xFF7C4DFF).copy(alpha = 0.10f), Color.Transparent),
                        center = Offset(size.width * 0.55f, size.height * 0.45f),
                        radius = size.minDimension * 0.4f
                    ), radius = size.minDimension * 0.4f,
                    center = Offset(size.width * 0.55f, size.height * 0.45f)
                )
                // subtle stars
                val rnd = java.util.Random(7)
                for (i in 0 until 90) {
                    val x = rnd.nextFloat() * size.width
                    val y = rnd.nextFloat() * size.height
                    val r = (rnd.nextFloat() * 1.8f + 0.3f) * density
                    val a = rnd.nextFloat() * 0.35f + 0.05f
                    drawCircle(Color.White.copy(alpha = a), radius = r, center = Offset(x, y))
                }
                // depth rings
                for (i in 1..4) {
                    val rad = size.minDimension * (0.18f * i)
                    drawCircle(
                        color = Color.White.copy(alpha = 0.03f),
                        radius = rad,
                        center = Offset(size.width * 0.5f, size.height * 0.5f),
                        style = Stroke(width = 1.dp.toPx())
                    )
                }
                // vignette
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.65f)),
                        center = Offset(size.width * 0.5f, size.height * 0.5f),
                        radius = size.maxDimension * 0.8f
                    )
                )
            }
    )
}

fun Modifier.glassBlur(radius: Dp = 30.dp): Modifier {
    return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) this.blur(radius) else this
}
