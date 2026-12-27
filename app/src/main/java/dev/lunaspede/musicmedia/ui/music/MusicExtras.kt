package dev.lunaspede.musicmedia.ui.music

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.lunaspede.musicmedia.data.MusicPrefs
import dev.lunaspede.musicmedia.player.PlayerController
import dev.lunaspede.musicmedia.ui.theme.*

private val eqPresets = linkedMapOf(
    "Flat" to listOf(0, 0, 0, 0, 0),
    "Bass boost" to listOf(65, 35, 0, -10, -15),
    "Treble boost" to listOf(-15, -10, 0, 35, 65),
    "Vocal" to listOf(-20, -5, 35, 25, -10),
    "Electronic" to listOf(50, 20, -10, 25, 45),
    "Acoustic" to listOf(25, 15, 10, 20, 30),
    "Rock" to listOf(35, 10, -15, 20, 45)
)
private val bandLabels = listOf("60 Hz", "230 Hz", "910 Hz", "3.6 kHz", "14 kHz")

@Composable
fun EqualizerDialog(player: PlayerController, onDismiss: () -> Unit) {
    var enabled by remember { mutableStateOf(player.equalizerOn) }
    var bands by remember { mutableStateOf(player.eqBands) }
    var preset by remember { mutableStateOf(player.eqPreset) }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done", color = Accent) } },
        title = { Text("Equalizer", color = TextPrimary) },
        text = {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Enable equalizer", color = TextPrimary, modifier = Modifier.weight(1f))
                    Switch(checked = enabled, onCheckedChange = {
                        enabled = it
                        player.setEqEnabled(it)
                    })
                }
                Spacer(Modifier.height(10.dp))
                Text("Presets", color = TextSecondary, fontSize = 13.sp)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    eqPresets.forEach { (name, values) ->
                        FilterChip(
                            selected = preset == name,
                            onClick = {
                                preset = name
                                bands = values
                                player.setEqPreset(name, values)
                            },
                            label = { Text(name, fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Accent.copy(alpha = 0.22f),
                                selectedLabelColor = Accent
                            )
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                bands.forEachIndexed { i, value ->
                    Text("${bandLabels.getOrNull(i) ?: "Band ${i + 1}"}   ${if (value > 0) "+" else ""}$value", color = TextSecondary, fontSize = 12.sp)
                    Slider(
                        value = value.toFloat(),
                        onValueChange = {
                            val v = it.toInt()
                            val next = bands.toMutableList().also { it[i] = v }
                            bands = next
                            preset = "Custom"
                            player.setEqBand(i, v)
                        },
                        valueRange = -100f..100f,
                        colors = SliderDefaults.colors(thumbColor = Accent, activeTrackColor = Accent, inactiveTrackColor = Color(0x33FFFFFF))
                    )
                }
            }
        }
    )
}

@Composable
fun SleepTimerDialog(player: PlayerController, onDismiss: () -> Unit) {
    val remainingMin = if (player.sleepEndMs > System.currentTimeMillis())
        ((player.sleepEndMs - System.currentTimeMillis()) / 60_000L) + 1 else 0L
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close", color = Accent) } },
        title = { Text("Sleep timer", color = TextPrimary) },
        text = {
            Column {
                if (remainingMin > 0) {
                    Text("Pauses in about $remainingMin min", color = Accent2, fontSize = 14.sp)
                    TextButton(onClick = { player.setSleepTimer(null) }) {
                        Text("Cancel timer", color = Color(0xFFFF6B6B))
                    }
                }
                listOf(5, 10, 15, 30, 45, 60).forEach { min ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { player.setSleepTimer(min); onDismiss() }
                            .padding(vertical = 11.dp, horizontal = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("$min minutes", color = TextPrimary, fontSize = 15.sp)
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { player.setSleepTimer(null); onDismiss() }
                        .padding(vertical = 11.dp, horizontal = 6.dp)
                ) { Text("Off", color = TextSecondary, fontSize = 15.sp) }
            }
        }
    )
}

@Composable
fun PlaybackSpeedDialog(player: PlayerController, onDismiss: () -> Unit) {
    var speed by remember { mutableFloatStateOf(player.currentSpeed) }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done", color = Accent) } },
        title = { Text("Playback speed", color = TextPrimary) },
        text = {
            Column {
                Text("${"%.2f".format(speed)}×", color = Accent, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                Slider(
                    value = speed,
                    onValueChange = { speed = it; player.setSpeed(it) },
                    valueRange = 0.5f..2.0f,
                    steps = 14,
                    colors = SliderDefaults.colors(thumbColor = Accent, activeTrackColor = Accent, inactiveTrackColor = Color(0x33FFFFFF))
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0.75f, 1f, 1.25f, 1.5f, 2f).forEach { v ->
                        FilterChip(
                            selected = speed == v,
                            onClick = { speed = v; player.setSpeed(v) },
                            label = { Text("${v}×", fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Accent.copy(alpha = 0.22f),
                                selectedLabelColor = Accent
                            )
                        )
                    }
                }
            }
        }
    )
}

@Composable
fun PlaylistPickerDialog(
    prefs: MusicPrefs,
    trackId: Long,
    onDismiss: () -> Unit
) {
    var playlists by remember { mutableStateOf(prefs.playlists()) }
    var newName by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done", color = Accent) } },
        title = { Text("Add to playlist", color = TextPrimary) },
        text = {
            Column {
                message?.let {
                    Text(it, color = Accent2, fontSize = 13.sp)
                    Spacer(Modifier.height(6.dp))
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        label = { Text("New playlist", fontSize = 12.sp) },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary,
                            focusedBorderColor = Accent,
                            unfocusedBorderColor = Color(0x44FFFFFF),
                            focusedLabelColor = Accent,
                            unfocusedLabelColor = TextSecondary
                        )
                    )
                    Spacer(Modifier.width(8.dp))
                    TextButton(onClick = {
                        val name = newName.trim()
                        if (name.isNotEmpty() && prefs.addToPlaylist(name, trackId)) {
                            playlists = prefs.playlists()
                            newName = ""
                            message = "Added to $name"
                        } else if (name.isNotEmpty()) {
                            message = "Already in $name"
                        }
                    }) { Text("Create", color = Accent) }
                }
                Spacer(Modifier.height(10.dp))
                if (playlists.isEmpty()) {
                    Text("No playlists yet. Create one above.", color = TextSecondary, fontSize = 13.sp)
                } else {
                    playlists.keys.forEach { name ->
                        val contains = playlists[name]?.contains(trackId) == true
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    if (contains) prefs.removeFromPlaylist(name, trackId)
                                    else prefs.addToPlaylist(name, trackId)
                                    playlists = prefs.playlists()
                                    message = if (contains) "Removed from $name" else "Added to $name"
                                }
                                .padding(vertical = 10.dp, horizontal = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(name, color = TextPrimary, fontSize = 14.sp, modifier = Modifier.weight(1f))
                            Text("${playlists[name]?.size ?: 0} songs", color = TextTertiary, fontSize = 12.sp)
                            if (contains) {
                                Spacer(Modifier.width(8.dp))
                                Icon(Icons.Rounded.Check, contentDescription = "In playlist", tint = Accent, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    )
}

@Composable
fun LyricsDialog(
    player: PlayerController,
    track: dev.lunaspede.musicmedia.data.Track,
    onDismiss: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var lines by remember(track.id) { mutableStateOf<List<dev.lunaspede.musicmedia.data.LyricLine>>(emptyList()) }
    var loading by remember(track.id) { mutableStateOf(true) }
    LaunchedEffect(track.id) {
        lines = dev.lunaspede.musicmedia.data.LyricsReader.load(context, track)
        loading = false
    }
    val activeIndex = remember(lines, player.progressMs) {
        var idx = -1
        for (i in lines.indices) {
            if (lines[i].timeMs <= player.progressMs) idx = i else break
        }
        idx
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close", color = Accent) } },
        title = { Text("Lyrics", color = TextPrimary); Text(track.title, color = TextSecondary, fontSize = 12.sp, maxLines = 1) },
        text = {
            Box(modifier = Modifier.heightIn(max = 420.dp).fillMaxWidth()) {
                when {
                    loading -> Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = Accent, modifier = Modifier.size(28.dp))
                    }
                    lines.isEmpty() -> Column {
                        Text("No lyrics found for this song.", color = TextPrimary, fontSize = 14.sp)
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Tip: place a matching .lrc file next to the audio file, or add embedded lyrics to the song tag.",
                            color = TextSecondary, fontSize = 12.sp
                        )
                    }
                    else -> Column(modifier = Modifier.verticalScroll(androidx.compose.foundation.rememberScrollState())) {
                        lines.forEachIndexed { i, line ->
                            val active = i == activeIndex
                            Text(
                                line.text.ifBlank { "♪" },
                                color = if (active) Accent else TextSecondary,
                                fontSize = if (active) 16.sp else 14.sp,
                                fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { player.seekTo(line.timeMs) }
                                    .padding(vertical = 6.dp, horizontal = 4.dp)
                            )
                        }
                    }
                }
            }
        }
    )
}

@Composable
fun BoostDialog(currentPercent: Int, onChange: (Int) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done", color = Accent) } },
        dismissButton = { TextButton(onClick = { onChange(100) }) { Text("Reset 100%") } },
        title = { Text("Audio boost", color = TextPrimary) },
        text = {
            Column {
                Text(
                    "Amplifies audio from 0% to 200% (VLC-style software gain).",
                    color = TextSecondary,
                    fontSize = 12.sp
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    "$currentPercent%",
                    color = if (currentPercent > 100) Color(0xFFFFC66A) else Accent,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold
                )
                Slider(
                    value = currentPercent.toFloat(),
                    onValueChange = { onChange(it.toInt()) },
                    valueRange = 0f..200f,
                    steps = 39,
                    colors = SliderDefaults.colors(thumbColor = Accent, activeTrackColor = Accent)
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("0%", color = TextTertiary, fontSize = 11.sp)
                    Text("100%", color = TextTertiary, fontSize = 11.sp)
                    Text("200%", color = TextTertiary, fontSize = 11.sp)
                }
                if (currentPercent > 100) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Above 100% uses soft limiting to reduce harsh clipping.",
                        color = TextSecondary,
                        fontSize = 11.sp
                    )
                }
            }
        }
    )
}
