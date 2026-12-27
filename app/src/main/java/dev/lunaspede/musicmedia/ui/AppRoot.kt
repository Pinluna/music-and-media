package dev.lunaspede.musicmedia.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.lunaspede.musicmedia.R
import dev.lunaspede.musicmedia.player.PlayerController
import dev.lunaspede.musicmedia.ui.components.GlassSurface
import dev.lunaspede.musicmedia.ui.components.LiquidBackground
import dev.lunaspede.musicmedia.ui.media.MediaShell
import dev.lunaspede.musicmedia.ui.music.MusicShell
import dev.lunaspede.musicmedia.ui.vault.VaultScreen
import dev.lunaspede.musicmedia.ui.theme.Accent
import dev.lunaspede.musicmedia.ui.theme.Accent2
import dev.lunaspede.musicmedia.ui.theme.TextPrimary
import dev.lunaspede.musicmedia.ui.theme.TextSecondary
import dev.lunaspede.musicmedia.ui.theme.TextTertiary

private enum class HomeDest { HOME, MUSIC, MEDIA }

@Composable
fun AppRoot(
    hasPermission: Boolean,
    onRequestPermission: () -> Unit,
    player: PlayerController,
    openNowPlayingRequest: Int = 0
) {
    var dest by remember { mutableStateOf(HomeDest.HOME) }
    var showVault by remember { mutableStateOf(false) }
    var logoTapCount by remember { mutableIntStateOf(0) }
    var logoTapWindow by remember { mutableLongStateOf(0L) }

    LaunchedEffect(openNowPlayingRequest) {
        if (openNowPlayingRequest > 0) {
            dest = HomeDest.MUSIC
        }
    }

    // Permission gate
    if (!hasPermission) {
        PermissionScreen(onRequestPermission = onRequestPermission)
        return
    }

    BackHandler(enabled = dest != HomeDest.HOME) {
        dest = HomeDest.HOME
    }

    Box(Modifier.fillMaxSize()) {
        AnimatedContent(
            targetState = dest,
            transitionSpec = { fadeIn(tween(260)) togetherWith fadeOut(tween(200)) },
            label = "root"
        ) { d ->
            when (d) {
                HomeDest.HOME -> HomeChooser(
                    onMusic = { dest = HomeDest.MUSIC },
                    onMedia = { dest = HomeDest.MEDIA },
                    onLogoTap = {
                        val now = System.currentTimeMillis()
                        if (now - logoTapWindow > 1200L) {
                            logoTapCount = 1
                            logoTapWindow = now
                        } else {
                            logoTapCount++
                            logoTapWindow = now
                        }
                        if (logoTapCount >= 3) {
                            logoTapCount = 0
                            logoTapWindow = 0L
                            showVault = true
                        }
                    }
                )
                HomeDest.MUSIC -> MusicShell(
                    player = player,
                    onBackHome = { dest = HomeDest.HOME },
                    onRequestPermission = onRequestPermission,
                    openNowPlayingRequest = openNowPlayingRequest
                )
                HomeDest.MEDIA -> MediaShell(
                    onBackHome = { dest = HomeDest.HOME },
                    onRequestPermission = onRequestPermission
                )
            }
        }

        if (showVault) {
            VaultScreen(onClose = { showVault = false })
        }
    }
}

@Composable
private fun PermissionScreen(onRequestPermission: () -> Unit) {
    Box(modifier = Modifier.fillMaxSize()) {
        LiquidBackground(Modifier.fillMaxSize(), accentA = Accent, accentB = Accent2)
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Image(
                painter = painterResource(R.drawable.logo_mark),
                contentDescription = "Logo",
                modifier = Modifier.size(120.dp),
                contentScale = ContentScale.Fit
            )
            Spacer(Modifier.height(24.dp))
            Text("Music & Media", color = TextPrimary, fontSize = 28.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(10.dp))
            Text(
                "Your music and gallery, together. All offline, all yours.",
                color = TextSecondary,
                fontSize = 15.sp,
                textAlign = TextAlign.Center,
                lineHeight = 22.sp
            )
            Spacer(Modifier.height(28.dp))
            GlassSurface(
                modifier = Modifier
                    .clip(RoundedCornerShape(18.dp))
                    .clickable { onRequestPermission() },
                shape = RoundedCornerShape(18.dp),
                strong = true
            ) {
                Box(
                    modifier = Modifier.padding(horizontal = 28.dp, vertical = 14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text("Allow access to music & photos", color = TextPrimary, fontWeight = FontWeight.Medium)
                }
            }
            Spacer(Modifier.height(12.dp))
            Text("We only read your local media. Nothing leaves your device.", color = TextTertiary, fontSize = 12.sp, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun HomeChooser(
    onMusic: () -> Unit,
    onMedia: () -> Unit,
    onLogoTap: () -> Unit
) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val landscape = maxWidth > maxHeight * 1.2f
        Box(modifier = Modifier.fillMaxSize()) {
            LiquidBackground(Modifier.fillMaxSize(), accentA = Accent, accentB = Accent2)
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = if (landscape) 20.dp else 24.dp, vertical = if (landscape) 10.dp else 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (!landscape) Spacer(Modifier.height(20.dp))
                Image(
                    painter = painterResource(R.drawable.logo_mark),
                    contentDescription = "Music & Media logo",
                    modifier = Modifier
                        .size(if (landscape) 56.dp else 96.dp)
                        .clickable(
                            indication = null,
                            interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                        ) { onLogoTap() },
                    contentScale = ContentScale.Fit
                )
                Spacer(Modifier.height(if (landscape) 6.dp else 14.dp))
                Text(
                    "Music & Media",
                    color = TextPrimary,
                    fontSize = if (landscape) 22.sp else 30.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.5).sp
                )
                Spacer(Modifier.height(4.dp))
                Text("What do you feel like?", color = TextSecondary, fontSize = if (landscape) 13.sp else 15.sp)
                Spacer(Modifier.height(if (landscape) 14.dp else 32.dp))

                BoxWithConstraints(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    if (landscape) {
                        Row(
                            modifier = Modifier.fillMaxSize(),
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            ModeCard(
                                title = "Music",
                                subtitle = "Your library, beautifully played",
                                icon = Icons.Rounded.GraphicEq,
                                accent = Accent,
                                onClick = onMusic,
                                compact = true,
                                modifier = Modifier.weight(1f).fillMaxHeight()
                            )
                            ModeCard(
                                title = "Media",
                                subtitle = "Photos & videos, sorted by moment",
                                icon = Icons.Rounded.PhotoLibrary,
                                accent = Accent2,
                                onClick = onMedia,
                                compact = true,
                                modifier = Modifier.weight(1f).fillMaxHeight()
                            )
                        }
                    } else {
                        Column(modifier = Modifier.fillMaxSize()) {
                            ModeCard(
                                title = "Music",
                                subtitle = "Your library, beautifully played",
                                icon = Icons.Rounded.GraphicEq,
                                accent = Accent,
                                onClick = onMusic,
                                modifier = Modifier.fillMaxWidth().weight(1f)
                            )
                            Spacer(Modifier.height(16.dp))
                            ModeCard(
                                title = "Media",
                                subtitle = "Photos & videos, sorted by moment",
                                icon = Icons.Rounded.PhotoLibrary,
                                accent = Accent2,
                                onClick = onMedia,
                                modifier = Modifier.fillMaxWidth().weight(1f)
                            )
                        }
                    }
                }
                Spacer(Modifier.height(if (landscape) 6.dp else 14.dp))
                Text("Offline • Private • Smooth", color = TextTertiary, fontSize = 12.sp, letterSpacing = 1.sp)
            }
        }
    }
}

@Composable
private fun ModeCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    onClick: () -> Unit,
    compact: Boolean = false,
    modifier: Modifier = Modifier
) {
    GlassSurface(
        modifier = modifier
            .clip(RoundedCornerShape(if (compact) 24.dp else 32.dp))
            .clickable { onClick() },
        shape = RoundedCornerShape(if (compact) 24.dp else 32.dp),
        strong = true
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.linearGradient(
                        listOf(accent.copy(alpha = 0.18f), Color.Transparent, accent.copy(alpha = 0.08f))
                    )
                )
                .padding(if (compact) 16.dp else 28.dp)
        ) {
            Column(modifier = Modifier.align(Alignment.BottomStart)) {
                Box(
                    modifier = Modifier
                        .size(if (compact) 36.dp else 56.dp)
                        .clip(CircleShape)
                        .background(accent.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(if (compact) 20.dp else 28.dp))
                }
                Spacer(Modifier.height(if (compact) 8.dp else 18.dp))
                Text(title, color = TextPrimary, fontSize = if (compact) 24.sp else 32.sp, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(if (compact) 2.dp else 6.dp))
                Text(subtitle, color = TextSecondary, fontSize = if (compact) 12.sp else 14.sp, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            }
            // decorative orb
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .size(if (compact) 72.dp else 120.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.radialGradient(listOf(accent.copy(alpha = 0.35f), Color.Transparent))
                    )
            )
        }
    }
}
