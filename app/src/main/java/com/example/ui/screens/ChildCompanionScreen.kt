package com.example.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddAlarm
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.GppBad
import androidx.compose.material.icons.rounded.GppGood
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.QueryStats
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.ChildDevice
import com.example.data.model.DeviceRole
import com.example.device.DeviceTelemetryHelper
import com.example.device.LiveMediaEngine
import com.example.ui.components.ChildLiveStreamerCard
import com.example.ui.components.ScreenTimeArcGauge
import com.example.ui.components.StatusChip
import com.example.ui.components.formatMinutesCompact
import com.example.ui.theme.DangerRed
import com.example.ui.theme.MintSage
import com.example.ui.theme.PetrolTeal
import com.example.ui.theme.WarmCoral
import com.example.viewmodel.ChildDetailBundle
import com.example.viewmodel.FamilyViewModel
import com.example.viewmodel.UiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChildCompanionScreen(
    viewModel: FamilyViewModel,
) {
    val context = LocalContext.current
    val activeChild by viewModel.activeChild.collectAsStateWithLifecycle()
    val detailState by viewModel.childDetailState.collectAsStateWithLifecycle()
    val liveSessionState by viewModel.liveSessionState.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    val isBusy by viewModel.busy.collectAsStateWithLifecycle()
    val lastWebDecision by viewModel.lastWebDecision.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    var showParentPinDialog by remember { mutableStateOf(false) }
    var showRequestTimeDialog by remember { mutableStateOf(false) }
    var showCheckInDialog by remember { mutableStateOf(false) }
    var urlInput by remember { mutableStateOf("") }

    var hasLocationPerm by remember { mutableStateOf(DeviceTelemetryHelper.hasLocationPermission(context)) }
    var hasUsagePerm by remember { mutableStateOf(DeviceTelemetryHelper.hasUsageStatsPermission(context)) }
    var hasCameraPerm by remember { mutableStateOf(LiveMediaEngine.hasCameraPermission(context)) }
    var hasAudioPerm by remember { mutableStateOf(LiveMediaEngine.hasAudioPermission(context)) }

    val locationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        hasLocationPerm = result.values.any { it }
        activeChild?.let { child ->
            if (hasLocationPerm) viewModel.syncChildDeviceTelemetry(context, child)
        }
    }

    val mediaPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        hasCameraPerm = LiveMediaEngine.hasCameraPermission(context)
        hasAudioPerm = LiveMediaEngine.hasAudioPermission(context)
    }

    LaunchedEffect(statusMessage) {
        statusMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearStatusMessage()
        }
    }

    val child = activeChild
    val detail = (detailState as? UiState.Success)?.data ?: ChildDetailBundle()
    val liveSession = (liveSessionState as? UiState.Success)?.data

    if (child == null) {
        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) }
        ) { padding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text("No Child Profile Linked", style = MaterialTheme.typography.headlineMedium)
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Create a child profile in Parent Hub first, then pair this device.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(20.dp))
                Button(onClick = { viewModel.selectDeviceRole(DeviceRole.PARENT) }) {
                    Text("Open Parent Hub")
                }
            }
        }
        return
    }

    val activeDowntime = detail.schedules.firstOrNull { it.isActiveNow() }
    val limitReached = child.remainingMinutesToday <= 0
    val isPausedOverlay = child.deviceLocked || activeDowntime != null || limitReached

    Scaffold(
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("${child.name}'s Companion", style = MaterialTheme.typography.titleLarge)
                        Text(
                            text = "Kindred Guard Family Care",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = { showParentPinDialog = true },
                        modifier = Modifier.testTag("child_parent_pin_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AdminPanelSettings,
                            contentDescription = "Parent Mode (PIN Protected)"
                        )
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
            if (isPausedOverlay) {
                // Full-screen Family Pause / Downtime / Daily Limit overlay
                PausedOverlayView(
                    child = child,
                    pauseTitle = when {
                        child.deviceLocked -> "Device Paused by Parent"
                        activeDowntime != null -> "${activeDowntime.title} Active"
                        else -> "Daily Screen Time Complete"
                    },
                    pauseBody = when {
                        child.deviceLocked -> child.lockMessage.ifBlank { "Time to take a healthy break!" }
                        activeDowntime != null -> "Quiet hours run ${activeDowntime.formattedRange()}."
                        else -> "You've used all ${formatMinutesCompact(child.totalAllowedMinutesToday)} for today."
                    },
                    onRequestExtraTime = { showRequestTimeDialog = true },
                    onSendSos = { viewModel.sendSosAlert(context, child) },
                    onParentUnlock = { showParentPinDialog = true }
                )
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 680.dp)
                ) {
                    // Transparent Live Camera & Audio Check-In Card when parent initiates
                    if (liveSession != null && liveSession.active) {
                        item(key = "live_streamer_card") {
                            ChildLiveStreamerCard(
                                session = liveSession,
                                hasCameraPermission = hasCameraPerm,
                                hasAudioPermission = hasAudioPerm,
                                onRequestPermissions = {
                                    mediaPermLauncher.launch(
                                        arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
                                    )
                                },
                                onPublishFrame = { base64, seq ->
                                    viewModel.publishChildMediaChunk(
                                        childId = child.id,
                                        streaming = true,
                                        status = com.example.data.model.LiveStreamStatus.LIVE,
                                        frameBase64 = base64,
                                        frameSeq = seq,
                                    )
                                },
                                onPublishAudio = { base64, seq, level ->
                                    viewModel.publishChildMediaChunk(
                                        childId = child.id,
                                        streaming = true,
                                        status = com.example.data.model.LiveStreamStatus.LIVE,
                                        audioBase64 = base64,
                                        audioSeq = seq,
                                        audioLevel = level,
                                    )
                                },
                                onReportStatus = { streaming, status ->
                                    viewModel.publishChildMediaChunk(
                                        childId = child.id,
                                        streaming = streaming,
                                        status = status,
                                    )
                                },
                                onStopByChild = { viewModel.stopLiveSessionByChild(child.id) }
                            )
                        }
                    }

                    // Screen-Time Status & Live Sync Card
                    item(key = "child_status_hero") {
                        Card(
                            shape = RoundedCornerShape(22.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(18.dp)
                            ) {
                                ScreenTimeArcGauge(
                                    usedMinutes = child.usedMinutesToday,
                                    totalAllowedMinutes = child.totalAllowedMinutesToday,
                                    locked = false
                                )
                                Spacer(Modifier.height(12.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                                    Button(
                                        onClick = {
                                            hasUsagePerm = DeviceTelemetryHelper.hasUsageStatsPermission(context)
                                            hasLocationPerm = DeviceTelemetryHelper.hasLocationPermission(context)
                                            viewModel.syncChildDeviceTelemetry(context, child)
                                        },
                                        enabled = !isBusy,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(48.dp)
                                            .testTag("child_sync_button")
                                    ) {
                                        if (isBusy) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(18.dp),
                                                color = MaterialTheme.colorScheme.onPrimary,
                                                strokeWidth = 2.dp
                                            )
                                        } else {
                                            Icon(Icons.Rounded.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                                        }
                                        Spacer(Modifier.width(6.dp))
                                        Text(stringResource(R.string.action_sync_now))
                                    }
                                    FilledTonalButton(
                                        onClick = { showRequestTimeDialog = true },
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .height(48.dp)
                                            .testTag("child_request_time_button")
                                    ) {
                                        Icon(Icons.Rounded.AddAlarm, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(stringResource(R.string.action_request_time))
                                    }
                                }
                            }
                        }
                    }

                    // Safety Quick Actions: I'm Safe & SOS
                    item(key = "child_safety_actions") {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = { showCheckInDialog = true },
                                colors = ButtonDefaults.buttonColors(containerColor = MintSage, contentColor = Color.White),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(54.dp)
                                    .testTag("child_im_safe_button")
                            ) {
                                Icon(Icons.Rounded.CheckCircle, contentDescription = null, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.action_im_safe))
                            }
                            Button(
                                onClick = { viewModel.sendSosAlert(context, child) },
                                colors = ButtonDefaults.buttonColors(containerColor = DangerRed, contentColor = Color.White),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(54.dp)
                                    .testTag("child_sos_button")
                            ) {
                                Icon(Icons.Rounded.Warning, contentDescription = null, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(stringResource(R.string.action_sos))
                            }
                        }
                    }

                    // Built-in Safe Browser / Web Filter Checker
                    item(key = "safe_browser_card") {
                        Card(
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Rounded.Language, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                    Spacer(Modifier.width(8.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Kid-Safe Browser Check", style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            text = if (child.safeSearchEnabled) "SafeSearch & parent filters active" else "Parent web rules active",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = urlInput,
                                        onValueChange = { urlInput = it.take(120) },
                                        placeholder = { Text("Enter website or search term") },
                                        singleLine = true,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("safe_browser_input")
                                    )
                                    Button(
                                        enabled = urlInput.trim().isNotEmpty(),
                                        onClick = { viewModel.checkUrlInSafeBrowser(child, urlInput) },
                                        modifier = Modifier.testTag("safe_browser_go_button")
                                    ) { Text("Check") }
                                }

                                lastWebDecision?.let { decision ->
                                    Surface(
                                        color = if (decision.allowed) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.errorContainer,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier.padding(12.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (decision.allowed) Icons.Rounded.GppGood else Icons.Rounded.GppBad,
                                                contentDescription = null,
                                                tint = if (decision.allowed) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onErrorContainer
                                            )
                                            Spacer(Modifier.width(10.dp))
                                            Column {
                                                Text(
                                                    text = if (decision.allowed) "Safe to visit: ${decision.normalizedTarget}" else "Blocked: ${decision.normalizedTarget}",
                                                    style = MaterialTheme.typography.titleSmall,
                                                    color = if (decision.allowed) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onErrorContainer
                                                )
                                                Text(
                                                    text = decision.reason,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = if (decision.allowed) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onErrorContainer
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Transparent Device Permissions Status
                    item(key = "permissions_card") {
                        Card(
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                Text("Device Sync Permissions", style = MaterialTheme.typography.titleMedium)

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                        Icon(Icons.Rounded.LocationOn, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                                        Spacer(Modifier.width(10.dp))
                                        Column {
                                            Text("Location Check-In", style = MaterialTheme.typography.bodyLarge)
                                            Text("Used for safe-zone & SOS sharing", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                    if (hasLocationPerm) {
                                        StatusChip("GRANTED", MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
                                    } else {
                                        OutlinedButton(
                                            onClick = {
                                                locationLauncher.launch(
                                                    arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
                                                )
                                            },
                                            modifier = Modifier.testTag("grant_location_perm_button")
                                        ) { Text("Allow") }
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                        Icon(Icons.Rounded.QueryStats, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                        Spacer(Modifier.width(10.dp))
                                        Column {
                                            Text("App Usage Access", style = MaterialTheme.typography.bodyLarge)
                                            Text("Reads daily foreground minutes", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                    if (hasUsagePerm) {
                                        StatusChip("GRANTED", MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
                                    } else {
                                        OutlinedButton(
                                            onClick = { DeviceTelemetryHelper.openUsageAccessSettings(context) },
                                            modifier = Modifier.testTag("grant_usage_perm_button")
                                        ) { Text("Enable") }
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                        Icon(Icons.Rounded.Videocam, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary)
                                        Spacer(Modifier.width(10.dp))
                                        Column {
                                            Text("Live Check-In (Camera & Mic)", style = MaterialTheme.typography.bodyLarge)
                                            Text("Always displays a visible live indicator", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                    if (hasCameraPerm && hasAudioPerm) {
                                        StatusChip("GRANTED", MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
                                    } else {
                                        OutlinedButton(
                                            onClick = {
                                                mediaPermLauncher.launch(
                                                    arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
                                                )
                                            },
                                            modifier = Modifier.testTag("grant_camera_mic_perm_button")
                                        ) { Text("Allow") }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showParentPinDialog) {
        var pin by remember { mutableStateOf("") }
        var pinError by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { showParentPinDialog = false },
            title = { Text("Enter Parent PIN") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Enter your family PIN (default 1234) to return to Parent Hub.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = pin,
                        onValueChange = {
                            pin = it.filter { c -> c.isDigit() }.take(6)
                            pinError = false
                        },
                        label = { Text("Parent PIN") },
                        isError = pinError,
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("parent_pin_input")
                    )
                    if (pinError) {
                        Text("Incorrect PIN", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (viewModel.verifyParentPin(pin)) {
                            showParentPinDialog = false
                            viewModel.selectDeviceRole(DeviceRole.PARENT)
                        } else {
                            pinError = true
                        }
                    },
                    modifier = Modifier.testTag("verify_parent_pin_button")
                ) { Text("Unlock") }
            },
            dismissButton = {
                TextButton(onClick = { showParentPinDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showRequestTimeDialog) {
        var reason by remember { mutableStateOf("Finishing homework") }
        AlertDialog(
            onDismissRequest = { showRequestTimeDialog = false },
            title = { Text("Ask Parent for Extra Time") },
            text = {
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it.take(140) },
                    label = { Text("Reason") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.requestExtraTime(child, 15, reason)
                    showRequestTimeDialog = false
                }) { Text("Request +15m") }
            },
            dismissButton = {
                TextButton(onClick = { showRequestTimeDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showCheckInDialog) {
        var note by remember { mutableStateOf("Arrived safely!") }
        AlertDialog(
            onDismissRequest = { showCheckInDialog = false },
            title = { Text("Send Safe Check-In") },
            text = {
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it.take(100) },
                    label = { Text("Quick note for parent") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    viewModel.sendSafeCheckIn(context, child, note)
                    showCheckInDialog = false
                }) { Text("Send") }
            },
            dismissButton = {
                TextButton(onClick = { showCheckInDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun PausedOverlayView(
    child: ChildDevice,
    pauseTitle: String,
    pauseBody: String,
    onRequestExtraTime: () -> Unit,
    onSendSos: () -> Unit,
    onParentUnlock: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(PetrolTeal, Color(0xFF072229))))
            .padding(28.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.widthIn(max = 460.dp)
        ) {
            Surface(
                color = Color.White.copy(alpha = 0.14f),
                shape = CircleShape,
                modifier = Modifier.size(84.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (child.deviceLocked) Icons.Rounded.Lock else Icons.Rounded.Bedtime,
                        contentDescription = null,
                        tint = WarmCoral,
                        modifier = Modifier.size(42.dp)
                    )
                }
            }
            Spacer(Modifier.height(22.dp))
            Text(
                text = pauseTitle,
                style = MaterialTheme.typography.headlineLarge,
                color = Color.White,
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = pauseBody,
                style = MaterialTheme.typography.bodyLarge,
                color = Color.White.copy(alpha = 0.82f),
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(28.dp))
            Button(
                onClick = onRequestExtraTime,
                colors = ButtonDefaults.buttonColors(containerColor = MintSage, contentColor = Color.White),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("paused_request_time_button")
            ) {
                Icon(Icons.Rounded.AddAlarm, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Ask Parent for +15 Minutes")
            }
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = onSendSos,
                colors = ButtonDefaults.buttonColors(containerColor = DangerRed, contentColor = Color.White),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("paused_sos_button")
            ) {
                Icon(Icons.Rounded.Warning, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.action_sos))
            }
            Spacer(Modifier.height(16.dp))
            TextButton(onClick = onParentUnlock) {
                Text("Parent Unlock (PIN)", color = Color.White.copy(alpha = 0.8f), fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
