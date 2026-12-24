package dev.lunaspede.musicmedia.ui.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem as ExoMediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Transformer
import androidx.media3.ui.PlayerView
import dev.lunaspede.musicmedia.data.MediaItem
import dev.lunaspede.musicmedia.data.MediaType
import dev.lunaspede.musicmedia.media.MediaSaver
import dev.lunaspede.musicmedia.ui.components.GlassSurface
import dev.lunaspede.musicmedia.ui.theme.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Locale

private enum class EditTool { NONE, CROP, ADJUST, FILTERS }
private enum class CropRatio(val label: String, val value: Float?) { ORIGINAL("Original", null), SQUARE("1:1", 1f), FOUR_THREE("4:3", 4f/3f), SIXTEEN_NINE("16:9", 16f/9f), THREE_TWO("3:2", 3f/2f) }

private data class Adjustments(
    val brightness: Float = 0f, // -100..100
    val contrast: Float = 0f,
    val saturation: Float = 0f,
    val warmth: Float = 0f,
    val vignette: Boolean = false
) {
    fun isNeutral() = brightness == 0f && contrast == 0f && saturation == 0f && warmth == 0f && !vignette
}

private val filterPresets = linkedMapOf(
    "Original" to Adjustments(),
    "Vivid" to Adjustments(contrast = 18f, saturation = 35f),
    "Mono" to Adjustments(saturation = -100f, contrast = 12f),
    "Sepia" to Adjustments(warmth = 55f, saturation = -25f, contrast = 8f),
    "Cool" to Adjustments(warmth = -40f, contrast = 8f),
    "Warm" to Adjustments(warmth = 45f, saturation = 12f),
    "Dramatic" to Adjustments(contrast = 35f, saturation = -15f, vignette = true),
    "Noir" to Adjustments(saturation = -100f, contrast = 40f, vignette = true)
)

@Composable
fun MediaEditor(
    item: MediaItem,
    onClose: () -> Unit
) {
    BackHandler { onClose() }
    if (item.type == MediaType.IMAGE) {
        PhotoEditor(item = item, onClose = onClose)
    } else {
        VideoEditor(item = item, onClose = onClose)
    }
}

@Composable
private fun PhotoEditor(item: MediaItem, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var source by remember { mutableStateOf<Bitmap?>(null) }
    var decodeFailed by remember { mutableStateOf(false) }
    var rotation by remember { mutableIntStateOf(0) }
    var flipH by remember { mutableStateOf(false) }
    var cropRatio by remember { mutableStateOf(CropRatio.ORIGINAL) }
    var adjustments by remember { mutableStateOf(Adjustments()) }
    var activeTool by remember { mutableStateOf(EditTool.NONE) }
    var saving by remember { mutableStateOf(false) }
    var preview by remember { mutableStateOf<Bitmap?>(null) }

    LaunchedEffect(item.uri) {
        source = withContext(Dispatchers.IO) { decodeBitmap(context, item.uri) }
        decodeFailed = source == null
    }

    LaunchedEffect(source, rotation, flipH, cropRatio, adjustments) {
        val src = source ?: return@LaunchedEffect
        preview = withContext(Dispatchers.Default) {
            renderEdited(src, rotation, flipH, cropRatio.value, adjustments)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF070B10), Color(0xFF0D151E))))
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = TextPrimary)
                }
                Text("Edit photo", color = TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                TextButton(onClick = {
                    rotation = 0; flipH = false; cropRatio = CropRatio.ORIGINAL; adjustments = Adjustments(); activeTool = EditTool.NONE
                }) { Text("Reset", color = Accent) }
                Button(
                    onClick = {
                        val bmp = preview ?: return@Button
                        saving = true
                        scope.launch {
                            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(java.util.Date())
                            val uri = withContext(Dispatchers.IO) {
                                MediaSaver.saveBitmap(context, bmp, "Edited_${stamp}.jpg")
                            }
                            saving = false
                            if (uri != null) {
                                Toast.makeText(context, "Saved as new copy", Toast.LENGTH_SHORT).show()
                                onClose()
                            } else {
                                Toast.makeText(context, "Could not save image", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    enabled = !saving && preview != null,
                    colors = ButtonDefaults.buttonColors(containerColor = Accent.copy(alpha = 0.25f), contentColor = Accent)
                ) { Text(if (saving) "Saving…" else "Save copy") }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                val bmp = preview
                if (bmp != null) {
                    androidx.compose.foundation.Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Edited preview",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(RoundedCornerShape(16.dp))
                    )
                } else if (decodeFailed) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Rounded.BrokenImage, contentDescription = null, tint = TextTertiary, modifier = Modifier.size(48.dp))
                        Spacer(Modifier.height(10.dp))
                        Text("Could not open this image", color = TextSecondary, fontSize = 14.sp)
                    }
                } else {
                    CircularProgressIndicator(color = Accent)
                }
            }

            // Tool buttons
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                ToolButton(Icons.Rounded.RotateRight, "Rotate", active = false) { rotation = (rotation + 90) % 360 }
                ToolButton(Icons.Rounded.Flip, "Flip", active = false) { flipH = !flipH }
                ToolButton(Icons.Rounded.Crop, "Crop", active = activeTool == EditTool.CROP) {
                    activeTool = if (activeTool == EditTool.CROP) EditTool.NONE else EditTool.CROP
                }
                ToolButton(Icons.Rounded.Tune, "Adjust", active = activeTool == EditTool.ADJUST) {
                    activeTool = if (activeTool == EditTool.ADJUST) EditTool.NONE else EditTool.ADJUST
                }
                ToolButton(Icons.Rounded.AutoAwesome, "Filters", active = activeTool == EditTool.FILTERS) {
                    activeTool = if (activeTool == EditTool.FILTERS) EditTool.NONE else EditTool.FILTERS
                }
            }

            // Tool panel
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                when (activeTool) {
                    EditTool.CROP -> {
                        Text("Crop ratio", color = TextSecondary, fontSize = 13.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            CropRatio.values().forEach { r ->
                                FilterChip(
                                    selected = cropRatio == r,
                                    onClick = { cropRatio = r },
                                    label = { Text(r.label, fontSize = 12.sp) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = Accent.copy(alpha = 0.25f),
                                        selectedLabelColor = Accent
                                    )
                                )
                            }
                        }
                    }
                    EditTool.ADJUST -> {
                        AdjustSlider("Brightness", adjustments.brightness, -100f..100f) { adjustments = adjustments.copy(brightness = it) }
                        AdjustSlider("Contrast", adjustments.contrast, -100f..100f) { adjustments = adjustments.copy(contrast = it) }
                        AdjustSlider("Saturation", adjustments.saturation, -100f..100f) { adjustments = adjustments.copy(saturation = it) }
                        AdjustSlider("Warmth", adjustments.warmth, -100f..100f) { adjustments = adjustments.copy(warmth = it) }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Vignette", color = TextPrimary, fontSize = 13.sp, modifier = Modifier.weight(1f))
                            Switch(checked = adjustments.vignette, onCheckedChange = { adjustments = adjustments.copy(vignette = it) })
                        }
                    }
                    EditTool.FILTERS -> {
                        Text("Filters", color = TextSecondary, fontSize = 13.sp)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                            filterPresets.forEach { (name, preset) ->
                                FilterChip(
                                    selected = adjustments == preset,
                                    onClick = { adjustments = preset },
                                    label = { Text(name, fontSize = 12.sp) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = Accent2.copy(alpha = 0.25f),
                                        selectedLabelColor = Accent2
                                    )
                                )
                            }
                        }
                    }
                    EditTool.NONE -> { }
                }
            }
        }
    }
}

@Composable
private fun ToolButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, active: Boolean, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.clip(RoundedCornerShape(12.dp)).clickable { onClick() }.padding(8.dp)) {
        Icon(icon, contentDescription = label, tint = if (active) Accent else TextSecondary)
        Spacer(Modifier.height(3.dp))
        Text(label, color = if (active) Accent else TextSecondary, fontSize = 11.sp)
    }
}

@Composable
private fun AdjustSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    Text("$label  ${value.toInt()}", color = TextSecondary, fontSize = 12.sp)
    Slider(
        value = value,
        onValueChange = onChange,
        valueRange = range,
        colors = SliderDefaults.colors(thumbColor = Accent, activeTrackColor = Accent, inactiveTrackColor = Color(0x33FFFFFF)),
        modifier = Modifier.fillMaxWidth()
    )
}

private fun decodeBitmap(context: Context, uri: Uri): Bitmap? {
    return try {
        context.contentResolver.openInputStream(uri)?.use { input ->
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeStream(input, null, bounds)
            val max = 1600
            val scale = maxOf(1, kotlin.math.ceil(maxOf(bounds.outWidth, bounds.outHeight) / max.toFloat()).toInt())
            context.contentResolver.openInputStream(uri)?.use { input2 ->
                BitmapFactory.decodeStream(input2, null, BitmapFactory.Options().apply { inSampleSize = scale })
            }
        }
    } catch (_: Throwable) { null }
}

private fun renderEdited(
    src: Bitmap,
    rotation: Int,
    flipH: Boolean,
    cropRatio: Float?,
    adj: Adjustments
): Bitmap {
    // 1) color matrix
    val cm = ColorMatrix()
    val c = (adj.contrast + 100f) / 100f
    cm.set(
        floatArrayOf(
            c, 0f, 0f, 0f, adj.brightness * 1.5f,
            0f, c, 0f, 0f, adj.brightness * 1.5f,
            0f, 0f, c, 0f, adj.brightness * 1.5f,
            0f, 0f, 0f, 1f, 0f
        )
    )
    val sat = (adj.saturation + 100f) / 100f
    cm.postConcat(ColorMatrix().apply { setSaturation(sat) })
    if (adj.warmth != 0f) {
        val w = adj.warmth / 100f
        cm.postConcat(
            ColorMatrix(
                floatArrayOf(
                    1f + 0.20f * w, 0f, 0f, 0f, 12f * w,
                    0f, 1f + 0.03f * w, 0f, 0f, 0f,
                    0f, 0f, 1f - 0.20f * w, 0f, -14f * w,
                    0f, 0f, 0f, 1f, 0f
                )
            )
        )
    }

    val colored = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(colored)
    canvas.drawBitmap(src, 0f, 0f, Paint().apply { colorFilter = ColorMatrixColorFilter(cm) })

    // 2) rotation + flip
    val m = Matrix()
    val cx = colored.width / 2f
    val cy = colored.height / 2f
    m.postRotate(rotation.toFloat(), cx, cy)
    if (flipH) m.postScale(-1f, 1f, cx, cy)
    val transformed = Bitmap.createBitmap(colored, 0, 0, colored.width, colored.height, m, true)

    // 3) crop to ratio (center crop)
    val out = if (cropRatio != null) {
        val target = cropRatio
        val w = transformed.width
        val h = transformed.height
        val current = w.toFloat() / h.toFloat()
        val (cw, ch) = if (current > target) (h * target).toInt() to h else w to (w / target).toInt()
        val left = (w - cw) / 2
        val top = (h - ch) / 2
        Bitmap.createBitmap(transformed, left, top, cw, ch)
    } else transformed

    // 4) vignette
    if (adj.vignette) {
        val canvas2 = Canvas(out)
        val w = out.width
        val h = out.height
        val radial = android.graphics.RadialGradient(
            w / 2f, h / 2f, minOf(w, h) * 0.75f,
            intArrayOf(0x00000000, 0x88000000.toInt()),
            floatArrayOf(0.45f, 1f),
            android.graphics.Shader.TileMode.CLAMP
        )
        canvas2.drawRect(0f, 0f, w.toFloat(), h.toFloat(), Paint().apply { shader = radial })
    }

    if (out != src) {
        if (transformed != colored && transformed != out) transformed.recycle()
        if (colored != out) colored.recycle()
    }
    return out
}

@Composable
private fun VideoEditor(item: MediaItem, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var durationMs by remember { mutableLongStateOf(item.durationMs) }
    var startMs by remember { mutableLongStateOf(0L) }
    var endMs by remember { mutableLongStateOf(item.durationMs) }
    var removeAudio by remember { mutableStateOf(false) }
    var processing by remember { mutableStateOf(false) }

    val exoPlayer = remember(item.uri) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(ExoMediaItem.fromUri(item.uri))
            prepare()
            playWhenReady = false
        }
    }
    DisposableEffect(item.uri) { onDispose { exoPlayer.release() } }

    LaunchedEffect(item.uri) {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(context, item.uri)
            val d = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: item.durationMs
            durationMs = d.coerceAtLeast(1000L)
            endMs = durationMs
        } catch (_: Exception) { }
        retriever.release()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF070B10), Color(0xFF0D151E))))
    ) {
        Column(modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back", tint = TextPrimary) }
                Text("Edit video", color = TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Button(
                    onClick = {
                        processing = true
                        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(java.util.Date())
                        val name = "Edited_${stamp}.mp4"
                        val path = java.io.File(context.cacheDir, name).absolutePath
                        val clipped = ExoMediaItem.Builder()
                            .setUri(item.uri)
                            .setClippingConfiguration(
                                ExoMediaItem.ClippingConfiguration.Builder()
                                    .setStartPositionMs(startMs)
                                    .setEndPositionMs(endMs)
                                    .build()
                            )
                            .build()
                        val edited = EditedMediaItem.Builder(clipped).setRemoveAudio(removeAudio).build()
                        val transformer = Transformer.Builder(context).build()
                        transformer.addListener(object : Transformer.Listener {
                            override fun onTransformationCompleted(inputMediaItem: ExoMediaItem, result: androidx.media3.transformer.TransformationResult) {
                                scope.launch(Dispatchers.IO) {
                                    val ok = MediaSaver.saveVideoFile(context, java.io.File(path), name)
                                    java.io.File(path).delete()
                                    withContext(Dispatchers.Main) {
                                        processing = false
                                        if (ok) {
                                            Toast.makeText(context, "Saved as new copy", Toast.LENGTH_SHORT).show()
                                            onClose()
                                        } else {
                                            Toast.makeText(context, "Could not save video", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                }
                            }
                            override fun onTransformationError(inputMediaItem: ExoMediaItem, exception: java.lang.Exception) {
                                java.io.File(path).delete()
                                processing = false
                                Toast.makeText(context, "Export failed: ${exception.message}", Toast.LENGTH_SHORT).show()
                            }
                        })
                        transformer.start(edited, path)
                    },
                    enabled = !processing && endMs > startMs + 500,
                    colors = ButtonDefaults.buttonColors(containerColor = Accent.copy(alpha = 0.25f), contentColor = Accent)
                ) { Text(if (processing) "Exporting…" else "Save copy") }
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(16.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.Black),
                contentAlignment = Alignment.Center
            ) {
                AndroidView(
                    factory = { ctx -> PlayerView(ctx).apply { player = exoPlayer; useController = false; setBackgroundColor(android.graphics.Color.BLACK) } },
                    modifier = Modifier.fillMaxSize()
                )
                if (processing) CircularProgressIndicator(color = Accent)
            }

            Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)) {
                Text("Trim", color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Text("Start: ${formatDuration(startMs)}", color = TextSecondary, fontSize = 12.sp)
                Slider(
                    value = startMs.toFloat(),
                    onValueChange = {
                        startMs = it.coerceAtMost(endMs - 1000f).toLong()
                        exoPlayer.seekTo(startMs)
                    },
                    valueRange = 0f..durationMs.toFloat(),
                    colors = SliderDefaults.colors(thumbColor = Accent, activeTrackColor = Accent)
                )
                Text("End: ${formatDuration(endMs)}", color = TextSecondary, fontSize = 12.sp)
                Slider(
                    value = endMs.toFloat(),
                    onValueChange = {
                        endMs = it.coerceAtLeast(startMs + 1000f).toLong()
                        exoPlayer.seekTo(endMs)
                    },
                    valueRange = 0f..durationMs.toFloat(),
                    colors = SliderDefaults.colors(thumbColor = Accent2, activeTrackColor = Accent2)
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Remove audio", color = TextPrimary, fontSize = 14.sp, modifier = Modifier.weight(1f))
                    Switch(checked = removeAudio, onCheckedChange = { removeAudio = it })
                }
            }
        }
    }
}
