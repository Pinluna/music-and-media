package dev.lunaspede.musicmedia.ui.media

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import dev.lunaspede.musicmedia.data.MediaItem
import dev.lunaspede.musicmedia.data.MediaType
import dev.lunaspede.musicmedia.media.MediaSaver
import dev.lunaspede.musicmedia.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class CollageLayout(val label: String, val cells: Int) {
    TWO_VERTICAL("2 vertical", 2),
    TWO_HORIZONTAL("2 side by side", 2),
    THREE("3 in a row", 3),
    FOUR("2 × 2 grid", 4)
}

@Composable
fun CollageMaker(
    items: List<MediaItem>,
    onClose: () -> Unit
) {
    BackHandler { onClose() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val photos = remember(items) { items.filter { it.type == MediaType.IMAGE } }

    var selected by remember { mutableStateOf<List<MediaItem>>(emptyList()) }
    var layout by remember { mutableStateOf(CollageLayout.FOUR) }
    var saving by remember { mutableStateOf(false) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF070B10), Color(0xFF0D151E))))
    ) {
        Column(modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = onClose) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = TextPrimary)
                }
                Column(Modifier.weight(1f)) {
                    Text("Create collage", color = TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                    Text("Pick 2–4 photos", color = TextSecondary, fontSize = 12.sp)
                }
                Button(
                    onClick = {
                        if (selected.size < 2) {
                            Toast.makeText(context, "Select at least 2 photos", Toast.LENGTH_SHORT).show()
                            return@Button
                        }
                        saving = true
                        scope.launch {
                            val chosen = selected.take(layout.cells)
                            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
                            val uri = withContext(Dispatchers.IO) {
                                val bitmap = renderCollage(context, chosen, layout)
                                if (bitmap != null) MediaSaver.saveBitmap(context, bitmap, "Collage_${stamp}.jpg")
                                else null
                            }
                            saving = false
                            if (uri != null) {
                                Toast.makeText(context, "Collage saved to gallery", Toast.LENGTH_SHORT).show()
                                onClose()
                            } else {
                                Toast.makeText(context, "Could not create collage", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    enabled = !saving && selected.size >= 2,
                    colors = ButtonDefaults.buttonColors(containerColor = Accent.copy(alpha = 0.25f), contentColor = Accent)
                ) { Text(if (saving) "Saving…" else "Save (${selected.size})") }
            }

            Text("Layout", color = TextSecondary, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp))
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScrollWithFade(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CollageLayout.values().forEach { l ->
                    FilterChip(
                        selected = layout == l,
                        onClick = { layout = l },
                        label = { Text(l.label, fontSize = 12.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Accent2.copy(alpha = 0.25f),
                            selectedLabelColor = Accent2
                        )
                    )
                }
            }
            Spacer(Modifier.height(8.dp))

            if (photos.isEmpty()) {
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Text("No photos found on this device", color = TextSecondary, fontSize = 14.sp)
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(3),
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(2.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    items(photos, key = { it.id }) { item ->
                        val order = selected.indexOfFirst { it.id == item.id }
                        val chosen = order >= 0
                        Box(
                            modifier = Modifier
                                .aspectRatio(1f)
                                .background(Color(0xFF141C24))
                                .clickable {
                                    selected = if (chosen) selected.filter { it.id != item.id }
                                    else (selected + item).take(4)
                                }
                        ) {
                            AsyncImage(
                                model = ImageRequest.Builder(context).data(item.uri).size(320).crossfade(true).build(),
                                contentDescription = item.displayName,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                            if (chosen) {
                                Box(Modifier.fillMaxSize().background(Accent2.copy(alpha = 0.20f)).border(2.dp, Accent2))
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(6.dp)
                                        .size(26.dp)
                                        .clip(RoundedCornerShape(50))
                                        .background(Accent2),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("${order + 1}", color = Color.Black, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                    item { Spacer(Modifier.height(80.dp)) }
                }
            }
        }
    }
}

@Composable
private fun Modifier.horizontalScrollWithFade(): Modifier =
    this.then(Modifier.fillMaxWidth().horizontalScroll(androidx.compose.foundation.rememberScrollState()))

private fun renderCollage(context: android.content.Context, photos: List<MediaItem>, layout: CollageLayout): Bitmap? {
    if (photos.isEmpty()) return null
    val size = 1600
    val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(out)
    canvas.drawColor(android.graphics.Color.BLACK)
    val gap = 12

    val rects = when (layout) {
        CollageLayout.TWO_VERTICAL -> listOf(
            android.graphics.Rect(0, 0, size, (size - gap) / 2),
            android.graphics.Rect(0, (size + gap) / 2, size, size)
        )
        CollageLayout.TWO_HORIZONTAL -> listOf(
            android.graphics.Rect(0, 0, (size - gap) / 2, size),
            android.graphics.Rect((size + gap) / 2, 0, size, size)
        )
        CollageLayout.THREE -> (0 until 3).map { i ->
            val w = (size - 2 * gap) / 3
            android.graphics.Rect(i * (w + gap), 0, i * (w + gap) + w, size)
        }
        CollageLayout.FOUR -> {
            val half = (size - gap) / 2
            listOf(
                android.graphics.Rect(0, 0, half, half),
                android.graphics.Rect(half + gap, 0, size, half),
                android.graphics.Rect(0, half + gap, half, size),
                android.graphics.Rect(half + gap, half + gap, size, size)
            )
        }
    }

    photos.take(rects.size).forEachIndexed { index, item ->
        val bmp = decodeCropped(context, item.uri, rects[index].width(), rects[index].height()) ?: return@forEachIndexed
        canvas.drawBitmap(bmp, null, rects[index], Paint(Paint.FILTER_BITMAP_FLAG))
        bmp.recycle()
    }
    return out
}

private fun decodeCropped(context: android.content.Context, uri: Uri, targetW: Int, targetH: Int): Bitmap? {
    return try {
        context.contentResolver.openInputStream(uri)?.use { input ->
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeStream(input, null, bounds)
            val scale = maxOf(1, kotlin.math.ceil(maxOf(bounds.outWidth, bounds.outHeight) / maxOf(targetW, targetH).toFloat()).toInt())
            context.contentResolver.openInputStream(uri)?.use { input2 ->
                val decoded = BitmapFactory.decodeStream(input2, null, BitmapFactory.Options().apply { inSampleSize = scale })
                    ?: return null
                val srcRatio = decoded.width.toFloat() / decoded.height
                val dstRatio = targetW.toFloat() / targetH
                val (cw, ch) = if (srcRatio > dstRatio) (decoded.height * dstRatio).toInt() to decoded.height
                else decoded.width to (decoded.width / dstRatio).toInt()
                val left = (decoded.width - cw) / 2
                val top = (decoded.height - ch) / 2
                val cropped = Bitmap.createBitmap(decoded, left, top, cw, ch)
                val scaled = Bitmap.createScaledBitmap(cropped, targetW, targetH, true)
                if (cropped != decoded) cropped.recycle()
                decoded.recycle()
                scaled
            }
        }
    } catch (_: Throwable) { null }
}
