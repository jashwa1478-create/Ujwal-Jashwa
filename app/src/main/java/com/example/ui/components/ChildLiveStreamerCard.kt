package com.example.ui.components

import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.data.model.CameraFacing
import com.example.data.model.LiveMonitorSession
import com.example.data.model.LiveStreamStatus
import com.example.device.LiveMediaEngine
import com.example.ui.theme.AmberGold
import com.example.ui.theme.DangerRed
import com.example.ui.theme.MintSage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong

@Composable
fun ChildLiveStreamerCard(
    session: LiveMonitorSession,
    hasCameraPermission: Boolean,
    hasAudioPermission: Boolean,
    onRequestPermissions: () -> Unit,
    onPublishFrame: (frameBase64: String, seq: Long) -> Unit,
    onPublishAudio: (audioBase64: String, seq: Long, level: Double) -> Unit,
    onReportStatus: (streaming: Boolean, status: LiveStreamStatus) -> Unit,
    onStopByChild: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val needsCamera = session.videoEnabled && !hasCameraPermission
    val needsAudio = session.audioEnabled && !hasAudioPermission
    val missingPerms = needsCamera || needsAudio

    // Report permission status if missing
    LaunchedEffect(session.active, missingPerms) {
        if (session.active && missingPerms) {
            onReportStatus(false, LiveStreamStatus.PERMISSION_REQUIRED)
        }
    }

    // Real AudioRecord streaming loop when audio is enabled & permitted
    var audioSeqCounter by remember { mutableLongStateOf(session.audioSeq) }
    LaunchedEffect(session.active, session.audioEnabled, hasAudioPermission) {
        if (!session.active || !session.audioEnabled || !hasAudioPermission) return@LaunchedEffect
        withContext(Dispatchers.IO) {
            val recorder = LiveMediaEngine.createAudioRecorder(context) ?: return@withContext
            try {
                recorder.startRecording()
                onReportStatus(true, LiveStreamStatus.LIVE)
                while (isActive) {
                    val chunk = LiveMediaEngine.readAudioChunk(recorder)
                    if (chunk != null) {
                        audioSeqCounter += 1L
                        onPublishAudio(chunk.encodedBase64, audioSeqCounter, chunk.normalizedLevel)
                    }
                }
            } catch (_: Exception) {
                // Gracefully stop recording on cancellation or hardware contention
            } finally {
                runCatching { recorder.stop() }
                runCatching { recorder.release() }
            }
        }
    }

    // Track bound CameraX Camera instance for real-time Flashlight Torch control
    var boundCamera by remember { mutableStateOf<Camera?>(null) }
    LaunchedEffect(boundCamera, session.flashlightOn, session.cameraFacing, session.videoEnabled) {
        val torchActive = session.active && session.videoEnabled &&
            session.parsedCameraFacing == CameraFacing.BACK && session.flashlightOn
        runCatching {
            boundCamera?.cameraControl?.enableTorch(torchActive)
        }
    }

    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f)),
        border = BorderStroke(1.5.dp, DangerRed.copy(alpha = 0.65f)),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    StatusChip(text = "● LIVE CHECK-IN", containerColor = DangerRed, contentColor = Color.White)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Parent Connected",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }

            // Transparent active sensors summary row
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (session.videoEnabled) {
                    StatusChip(
                        text = session.parsedCameraFacing.label,
                        containerColor = MaterialTheme.colorScheme.surface,
                        contentColor = MaterialTheme.colorScheme.onSurface
                    )
                }
                if (session.audioEnabled) {
                    StatusChip(
                        text = "Mic Listening",
                        containerColor = MintSage,
                        contentColor = Color.White
                    )
                }
                if (session.flashlightOn && session.parsedCameraFacing == CameraFacing.BACK && session.videoEnabled) {
                    StatusChip(
                        text = "Flashlight ON",
                        containerColor = AmberGold,
                        contentColor = Color.Black
                    )
                }
            }

            if (missingPerms) {
                Text(
                    text = "Parent requested a live safety check-in. Allow Camera and Microphone permissions to share transparently.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
                Button(
                    onClick = onRequestPermissions,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("child_grant_live_perms_button")
                ) {
                    Icon(Icons.Rounded.Videocam, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Allow Camera & Microphone")
                }
            } else if (session.videoEnabled && hasCameraPermission) {
                // Live visible CameraX preview + frame analyzer (bound once per lens selection)
                val analysisExecutor = remember { Executors.newSingleThreadExecutor() }
                val lastUploadMs = remember { AtomicLong(0L) }
                val frameSeqAtomic = remember { AtomicLong(session.frameSeq) }
                val cameraFacing = session.parsedCameraFacing
                var previewViewRef by remember { mutableStateOf<PreviewView?>(null) }

                DisposableEffect(Unit) {
                    onDispose {
                        analysisExecutor.shutdown()
                    }
                }

                DisposableEffect(previewViewRef, cameraFacing, session.active, session.videoEnabled) {
                    val view = previewViewRef
                    var activeProvider: ProcessCameraProvider? = null
                    if (view != null && session.active && session.videoEnabled) {
                        val providerFuture = ProcessCameraProvider.getInstance(context)
                        providerFuture.addListener({
                            runCatching {
                                val cameraProvider = providerFuture.get()
                                activeProvider = cameraProvider
                                val preview = Preview.Builder().build().also {
                                    it.surfaceProvider = view.surfaceProvider
                                }
                                val analyzer = ImageAnalysis.Builder()
                                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                                    .build()
                                analyzer.setAnalyzer(analysisExecutor) { imageProxy ->
                                    try {
                                        val now = System.currentTimeMillis()
                                        if (now - lastUploadMs.get() >= 700L) {
                                            lastUploadMs.set(now)
                                            val encoded = LiveMediaEngine.encodeImageProxyToJpegBase64(imageProxy)
                                            if (encoded != null) {
                                                val seq = frameSeqAtomic.incrementAndGet()
                                                onPublishFrame(encoded, seq)
                                            }
                                        }
                                    } finally {
                                        imageProxy.close()
                                    }
                                }
                                val selector = if (cameraFacing == CameraFacing.FRONT) {
                                    CameraSelector.DEFAULT_FRONT_CAMERA
                                } else {
                                    CameraSelector.DEFAULT_BACK_CAMERA
                                }
                                cameraProvider.unbindAll()
                                val cam = cameraProvider.bindToLifecycle(
                                    lifecycleOwner,
                                    selector,
                                    preview,
                                    analyzer
                                )
                                boundCamera = cam
                                cam.cameraControl.enableTorch(
                                    session.flashlightOn && cameraFacing == CameraFacing.BACK
                                )
                                onReportStatus(true, LiveStreamStatus.LIVE)
                            }
                        }, ContextCompat.getMainExecutor(context))
                    }
                    onDispose {
                        runCatching { boundCamera?.cameraControl?.enableTorch(false) }
                        runCatching { activeProvider?.unbindAll() }
                        boundCamera = null
                    }
                }

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 10f)
                        .clip(RoundedCornerShape(16.dp))
                ) {
                    AndroidView(
                        factory = { ctx ->
                            PreviewView(ctx).apply {
                                scaleType = PreviewView.ScaleType.FILL_CENTER
                            }.also { previewViewRef = it }
                        },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            } else if (session.audioEnabled && hasAudioPermission) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Mic, contentDescription = null, tint = DangerRed)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Audio-only family check-in is active.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }

            OutlinedButton(
                onClick = {
                    runCatching { boundCamera?.cameraControl?.enableTorch(false) }
                    onStopByChild()
                },
                colors = ButtonDefaults.outlinedButtonColors(contentColor = DangerRed),
                border = BorderStroke(1.dp, DangerRed),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("child_stop_live_checkin_button")
            ) {
                Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("Stop Live Check-In")
            }
        }
    }
}
