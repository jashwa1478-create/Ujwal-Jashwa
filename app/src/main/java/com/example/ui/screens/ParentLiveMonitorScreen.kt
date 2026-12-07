package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Cameraswitch
import androidx.compose.material.icons.rounded.FlashlightOff
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.model.CameraFacing
import com.example.data.model.ChildDevice
import com.example.data.model.LiveMonitorSession
import com.example.data.model.LiveStreamStatus
import com.example.device.LiveAudioPlayer
import com.example.device.LiveMediaEngine
import com.example.ui.components.StatusChip
import com.example.ui.theme.AmberGold
import com.example.ui.theme.DangerRed
import com.example.ui.theme.MintSage
import com.example.ui.theme.PetrolTeal
import com.example.ui.theme.WarmCoral
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ParentLiveMonitorScreen(
    child: ChildDevice,
    session: LiveMonitorSession?,
    onUpdateControls: (
        active: Boolean,
        videoEnabled: Boolean,
        audioEnabled: Boolean,
        cameraFacing: CameraFacing,
        flashlightOn: Boolean,
    ) -> Unit,
    onBack: () -> Unit,
) {
    BackHandler(onBack = onBack)

    val current = session ?: LiveMonitorSession()
    val audioPlayer = remember { LiveAudioPlayer() }
    var lastPlayedSeq by remember { mutableLongStateOf(-1L) }

    // Cleanly release AudioTrack when leaving Live Monitor
    DisposableEffect(Unit) {
        onDispose {
            audioPlayer.release()
        }
    }

    // Play incoming real G.711 mu-law ambient audio chunks whenever audioEnabled & active
    LaunchedEffect(current.active, current.audioEnabled, current.audioSeq, current.audioBase64) {
        if (current.active && current.audioEnabled && current.audioSeq > lastPlayedSeq && current.audioBase64.isNotBlank()) {
            lastPlayedSeq = current.audioSeq
            withContext(Dispatchers.IO) {
                audioPlayer.playBase64Chunk(current.audioBase64)
            }
        }
    }

    // Decode latest JPEG camera frame off main thread
    var decodedBitmap by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    LaunchedEffect(current.frameSeq, current.frameBase64, current.videoEnabled, current.active) {
        if (current.active && current.videoEnabled && current.frameBase64.isNotBlank()) {
            val bmp = withContext(Dispatchers.Default) {
                LiveMediaEngine.decodeJpegBase64ToBitmap(current.frameBase64)
            }
            if (bmp != null) {
                decodedBitmap = bmp
            }
        } else if (!current.active || !current.videoEnabled) {
            decodedBitmap = null
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Live Safety Check-In", style = MaterialTheme.typography.titleLarge)
                        Text(
                            text = "${child.name}'s ${child.deviceModel}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("live_monitor_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 680.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Live Video / Audio Viewport
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = Color(0xFF0A181C),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(4f / 3f)
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        val bmp = decodedBitmap
                        if (current.active && current.videoEnabled && bmp != null) {
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "Live camera stream from ${child.name}",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(
                                        Brush.radialGradient(
                                            colors = listOf(PetrolTeal.copy(alpha = 0.7f), Color(0xFF081418))
                                        )
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.padding(24.dp)
                                ) {
                                    Icon(
                                        imageVector = when {
                                            current.active && !current.videoEnabled && current.audioEnabled -> Icons.Rounded.GraphicEq
                                            current.active -> Icons.Rounded.Videocam
                                            else -> Icons.Rounded.VideocamOff
                                        },
                                        contentDescription = null,
                                        tint = if (current.active) MintSage else Color.White.copy(alpha = 0.55f),
                                        modifier = Modifier.size(52.dp)
                                    )
                                    Spacer(Modifier.height(12.dp))
                                    Text(
                                        text = when {
                                            current.active && !current.videoEnabled && current.audioEnabled -> "Audio-Only Listen Active"
                                            current.active -> current.parsedStreamStatus.label
                                            else -> "Ready to Connect"
                                        },
                                        style = MaterialTheme.typography.titleMedium,
                                        color = Color.White,
                                        textAlign = TextAlign.Center
                                    )
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        text = if (current.active) {
                                            "Ensure Child Companion is open on ${child.name}'s phone with Camera & Mic allowed."
                                        } else {
                                            "Tap Start Live Check-In below to watch front/back camera, toggle flashlight, and listen to sound."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color.White.copy(alpha = 0.72f),
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }

                        // Top overlay badges inside viewport
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .align(Alignment.TopCenter)
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val badgeText = when {
                                current.active && current.childStreaming -> "● LIVE"
                                current.active -> current.parsedStreamStatus.name
                                else -> "OFFLINE"
                            }
                            val badgeColor = when {
                                current.active && current.childStreaming -> DangerRed
                                current.active -> AmberGold
                                else -> Color.Black.copy(alpha = 0.55f)
                            }
                            StatusChip(text = badgeText, containerColor = badgeColor, contentColor = Color.White)

                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                StatusChip(
                                    text = current.parsedCameraFacing.label,
                                    containerColor = Color.Black.copy(alpha = 0.58f),
                                    contentColor = Color.White
                                )
                                if (current.flashlightOn && current.parsedCameraFacing == CameraFacing.BACK) {
                                    StatusChip(
                                        text = "FLASH ON",
                                        containerColor = AmberGold,
                                        contentColor = Color.Black
                                    )
                                }
                            }
                        }

                        // Live Ambient Audio Level Meter overlay at bottom
                        if (current.active && current.audioEnabled) {
                            AudioLevelMeterBar(
                                level = current.audioLevel.toFloat(),
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .fillMaxWidth()
                                    .padding(12.dp)
                            )
                        }
                    }
                }

                // Primary Start / Stop Button
                Button(
                    onClick = {
                        val nextActive = !current.active
                        onUpdateControls(
                            nextActive,
                            if (nextActive) true else current.videoEnabled,
                            if (nextActive) true else current.audioEnabled,
                            current.parsedCameraFacing,
                            if (nextActive) current.flashlightOn else false
                        )
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (current.active) DangerRed else MintSage,
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("live_start_stop_button")
                ) {
                    Icon(
                        imageVector = if (current.active) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                        contentDescription = null
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (current.active) "Stop Live Check-In" else "Start Live Camera & Sound",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                }

                // 2x2 Live Controls Grid: Front/Back, Sound, Video/Audio-Only, Flashlight
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        LiveControlButton(
                            label = if (current.parsedCameraFacing == CameraFacing.BACK) "Switch to Front" else "Switch to Back",
                            sublabel = current.parsedCameraFacing.label,
                            icon = Icons.Rounded.Cameraswitch,
                            highlighted = current.active && current.videoEnabled,
                            enabled = current.active && current.videoEnabled,
                            tag = "live_switch_camera_button",
                            onClick = {
                                val nextFacing = if (current.parsedCameraFacing == CameraFacing.BACK) CameraFacing.FRONT else CameraFacing.BACK
                                val nextFlash = if (nextFacing == CameraFacing.FRONT) false else current.flashlightOn
                                onUpdateControls(current.active, current.videoEnabled, current.audioEnabled, nextFacing, nextFlash)
                            },
                            modifier = Modifier.weight(1f)
                        )

                        LiveControlButton(
                            label = if (current.audioEnabled) "Sound: ON" else "Sound: Muted",
                            sublabel = "Listen live audio",
                            icon = if (current.audioEnabled) Icons.AutoMirrored.Rounded.VolumeUp else Icons.AutoMirrored.Rounded.VolumeOff,
                            highlighted = current.active && current.audioEnabled,
                            enabled = true,
                            tag = "live_toggle_sound_button",
                            onClick = {
                                onUpdateControls(
                                    if (!current.active) true else current.active,
                                    current.videoEnabled,
                                    !current.audioEnabled,
                                    current.parsedCameraFacing,
                                    current.flashlightOn
                                )
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        LiveControlButton(
                            label = if (current.flashlightOn) "Flashlight: ON" else "Flashlight: OFF",
                            sublabel = if (current.parsedCameraFacing == CameraFacing.BACK) "Back camera LED" else "Back lens only",
                            icon = if (current.flashlightOn) Icons.Rounded.FlashlightOn else Icons.Rounded.FlashlightOff,
                            highlighted = current.active && current.flashlightOn && current.parsedCameraFacing == CameraFacing.BACK,
                            enabled = current.active && current.videoEnabled && current.parsedCameraFacing == CameraFacing.BACK,
                            tag = "live_toggle_flashlight_button",
                            onClick = {
                                onUpdateControls(
                                    current.active,
                                    current.videoEnabled,
                                    current.audioEnabled,
                                    current.parsedCameraFacing,
                                    !current.flashlightOn
                                )
                            },
                            modifier = Modifier.weight(1f)
                        )

                        LiveControlButton(
                            label = if (current.videoEnabled) "Camera: ON" else "Audio-Only",
                            sublabel = if (current.videoEnabled) "Tap for sound-only" else "Tap to show video",
                            icon = if (current.videoEnabled) Icons.Rounded.Videocam else Icons.Rounded.GraphicEq,
                            highlighted = current.active && !current.videoEnabled,
                            enabled = true,
                            tag = "live_toggle_video_mode_button",
                            onClick = {
                                val nextVideo = !current.videoEnabled
                                val nextAudio = if (!nextVideo) true else current.audioEnabled
                                onUpdateControls(
                                    if (!current.active) true else current.active,
                                    nextVideo,
                                    nextAudio,
                                    current.parsedCameraFacing,
                                    if (nextVideo) current.flashlightOn else false
                                )
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                // Transparency & Family Privacy Notice
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "Transparent Family Care: While Live Check-In is active, ${child.name}'s Companion app visibly displays a live indicator and allows stopping at any time. Camera & Microphone permissions are required on the child device.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LiveControlButton(
    label: String,
    sublabel: String,
    icon: ImageVector,
    highlighted: Boolean,
    enabled: Boolean,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    FilledTonalButton(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(18.dp),
        colors = ButtonDefaults.filledTonalButtonColors(
            containerColor = if (highlighted) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
            contentColor = if (highlighted) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
        ),
        modifier = modifier
            .height(74.dp)
            .testTag(tag)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Start,
            modifier = Modifier.fillMaxWidth()
        ) {
            Surface(
                color = if (highlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                shape = CircleShape,
                modifier = Modifier.size(36.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (highlighted) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            Column {
                Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1)
                Text(
                    text = sublabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun AudioLevelMeterBar(
    level: Float,
    modifier: Modifier = Modifier,
) {
    val animatedLevel by animateFloatAsState(targetValue = level.coerceIn(0.05f, 1f), label = "audioMeter")
    Surface(
        color = Color.Black.copy(alpha = 0.62f),
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.GraphicEq,
                contentDescription = "Live ambient sound level",
                tint = MintSage,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "SOUND",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White
            )
            Spacer(Modifier.width(10.dp))
            Canvas(
                modifier = Modifier
                    .weight(1f)
                    .height(16.dp)
                    .clip(RoundedCornerShape(8.dp))
            ) {
                val barCount = 18
                val gap = 3.dp.toPx()
                val barWidth = (size.width - gap * (barCount - 1)) / barCount
                for (i in 0 until barCount) {
                    val threshold = (i + 1).toFloat() / barCount
                    val active = animatedLevel >= threshold * 0.85f
                    val barColor = when {
                        !active -> Color.White.copy(alpha = 0.2f)
                        threshold > 0.78f -> WarmCoral
                        threshold > 0.5f -> AmberGold
                        else -> MintSage
                    }
                    drawRoundRect(
                        color = barColor,
                        topLeft = Offset(i * (barWidth + gap), 0f),
                        size = Size(barWidth, size.height),
                        cornerRadius = CornerRadius(4.dp.toPx(), 4.dp.toPx())
                    )
                }
            }
        }
    }
}
