package dev.lunaspede.musicmedia.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

private val RgbColors = listOf(
    Color(0xFFFF4D8D),
    Color(0xFFFF8A5B),
    Color(0xFFFFE66D),
    Color(0xFF7CFFB2),
    Color(0xFF4DD7FF),
    Color(0xFF8B7CFF),
    Color(0xFFFF4D8D)
)

@Composable
fun RgbProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    height: Dp = 5.dp,
    trackColor: Color = Color(0x22FFFFFF),
    showIndicator: Boolean = false,
    interactive: Boolean = false,
    onSeek: ((Float) -> Unit)? = null,
    onSeekFinished: ((Float) -> Unit)? = null,
) {
    val clamped = progress.coerceIn(0f, 1f)
    val transition = rememberInfiniteTransition(label = "rgb")
    val shift by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2200, easing = LinearEasing), RepeatMode.Restart),
        label = "shift"
    )
    val bubbleShift by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2600, easing = LinearEasing), RepeatMode.Restart),
        label = "bubbles"
    )
    var widthPx by remember { mutableFloatStateOf(1f) }
    var dragProgress by remember { mutableFloatStateOf(clamped) }
    var dragging by remember { mutableStateOf(false) }
    val shown = if (dragging) dragProgress else clamped

    val density = LocalDensity.current
    val indicatorSize = 24.dp
    val touchHeight = if (interactive) 34.dp else height + 8.dp
    // Never report exactly 1.0 so a tap/drag at the right edge cannot land on track end.
    fun fractionOf(x: Float): Float = (x / widthPx).coerceIn(0f, 0.99f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(touchHeight)
            .onSizeChanged { widthPx = it.width.toFloat().coerceAtLeast(1f) }
            .then(
                if (interactive) {
                    Modifier.pointerInput(widthPx) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            down.consume()
                            var pos = down.position
                            dragging = true
                            dragProgress = fractionOf(pos.x)
                            onSeek?.invoke(dragProgress)
                            do {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                val change = event.changes.firstOrNull() ?: break
                                pos = change.position
                                change.positionChange()
                                dragProgress = fractionOf(pos.x)
                                onSeek?.invoke(dragProgress)
                                change.consume()
                            } while (event.changes.any { it.pressed })
                            dragging = false
                            val final = fractionOf(pos.x)
                            // Single gesture -> single seek; handles both tap and drag without double-firing.
                            onSeekFinished?.invoke(final)
                        }
                    }
                } else Modifier
            ),
        contentAlignment = Alignment.CenterStart
    ) {
        // Track
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(height)
                .clip(RoundedCornerShape(100))
                .background(trackColor)
        ) {
            // Active RGB strip
            Box(
                modifier = Modifier
                    .fillMaxWidth(shown.coerceAtLeast(0.001f))
                    .height(height)
                    .clip(RoundedCornerShape(100))
                    .background(animatedRgbBrush(shift))
            ) {
                // Bubbles inside active area
                Canvas(modifier = Modifier.matchParentSize()) {
                    val w = size.width
                    val h = size.height
                    if (w <= 4f) return@Canvas
                    val bubbles = listOf(0.0f, 0.23f, 0.47f, 0.71f)
                    bubbles.forEachIndexed { i, seed ->
                        val x = ((bubbleShift + seed) % 1f) * w
                        val y = h / 2f + sin((bubbleShift + seed) * PI * 2).toFloat() * (h * 0.12f)
                        val r = h * (0.22f + (i % 2) * 0.08f)
                        drawCircle(
                            color = Color.White.copy(alpha = 0.28f),
                            radius = r,
                            center = Offset(x, y)
                        )
                        drawCircle(
                            color = Color.White.copy(alpha = 0.12f),
                            radius = r * 1.8f,
                            center = Offset(x, y)
                        )
                    }
                }
            }
        }

        // Slim glowing minimal music symbol indicator (music now playing)
        if (showIndicator) {
            val x = (widthPx * shown).coerceIn(0f, widthPx)
            Box(
                modifier = Modifier
                    .offset { IntOffset((x - with(density) { indicatorSize.toPx() } / 2f).roundToInt(), 0) }
                    .size(indicatorSize)
            ) {
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(18.dp)
                        .background(Color(0x66A7F0FF), CircleShape)
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.Center)
                        .size(14.dp)
                        .background(Color(0xFF101A22), CircleShape)
                )
                Icon(
                    Icons.Rounded.MusicNote,
                    contentDescription = null,
                    tint = Color(0xFFA7F0FF),
                    modifier = Modifier.align(Alignment.Center).size(10.dp)
                )
            }
        }
    }
}

@Composable
private fun animatedRgbBrush(shift: Float): Brush {
    val width = 1200f
    val offset = shift * width
    return Brush.linearGradient(
        colors = RgbColors,
        start = Offset(-offset, 0f),
        end = Offset(width - offset, 0f)
    )
}
