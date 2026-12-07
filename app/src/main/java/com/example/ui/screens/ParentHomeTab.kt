package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddAlarm
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatteryStd
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.ChildDevice
import com.example.data.model.SafetyAlert
import com.example.data.model.TimeRequestStatus
import com.example.ui.components.ScreenTimeArcGauge
import com.example.ui.components.StatusChip
import com.example.ui.components.avatarColorForKey
import com.example.ui.components.formatMinutesCompact
import com.example.ui.components.formatRelativeTimestamp
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.MintSage
import com.example.ui.theme.PetrolTeal
import com.example.ui.theme.PetrolTealLight
import com.example.ui.theme.WarmCoral
import com.example.viewmodel.ChildDetailBundle

@Composable
fun ParentHomeTab(
    children: List<ChildDevice>,
    activeChild: ChildDevice?,
    detail: ChildDetailBundle,
    alerts: List<SafetyAlert>,
    onSelectChild: (String) -> Unit,
    onOpenAddChild: () -> Unit,
    onToggleLock: (ChildDevice) -> Unit,
    onUpdateLockMessage: (ChildDevice, String) -> Unit,
    onGrantBonus: (ChildDevice, Int) -> Unit,
    onDecideTimeRequest: (SafetyAlert, Boolean) -> Unit,
    onNavigateTab: (Int) -> Unit,
    onOpenLiveMonitor: () -> Unit,
    onCopiedPairingCode: () -> Unit,
) {
    val clipboard = LocalClipboardManager.current
    var showEditMessageDialog by remember { mutableStateOf(false) }

    if (children.isEmpty() || activeChild == null) {
        EmptyFamilyHomeState(onOpenAddChild = onOpenAddChild)
        return
    }

    val pendingRequests = remember(alerts, activeChild.id) {
        alerts.filter {
            it.childId == activeChild.id && it.parsedRequestStatus == TimeRequestStatus.PENDING
        }
    }
    val activeDowntime = remember(detail.schedules) {
        detail.schedules.firstOrNull { it.isActiveNow() }
    }

    LazyColumn(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        // Child Device Switcher Bar
        item(key = "child_switcher") {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                items(children, key = { it.id }) { child ->
                    val selected = child.id == activeChild.id
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                        border = if (selected) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable { onSelectChild(child.id) }
                            .testTag("child_chip_${child.id}")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier
                                    .size(24.dp)
                                    .clip(CircleShape)
                                    .background(if (selected) Color.White.copy(alpha = 0.22f) else avatarColorForKey(child.avatarColor))
                            ) {
                                Text(
                                    text = child.name.take(1).uppercase(),
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = Color.White
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = child.name,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
                item(key = "add_child_chip") {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable(onClick = onOpenAddChild)
                            .testTag("add_child_button")
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = stringResource(R.string.action_add_child),
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.action_add_child),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                    }
                }
            }
        }

        // Pending Extra-Time Requests Banner
        if (pendingRequests.isNotEmpty()) {
            items(pendingRequests, key = { "req_${it.id}" }) { req ->
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "${req.childName} requested +${req.requestMinutes}m",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = req.detail,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.85f)
                        )
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = { onDecideTimeRequest(req, true) },
                                colors = ButtonDefaults.buttonColors(containerColor = MintSage),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("approve_req_${req.id}")
                            ) {
                                Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Approve +${req.requestMinutes}m")
                            }
                            OutlinedButton(
                                onClick = { onDecideTimeRequest(req, false) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("deny_req_${req.id}")
                            ) {
                                Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Deny")
                            }
                        }
                    }
                }
            }
        }

        // Hero Live Device Status Card
        item(key = "hero_status") {
            Surface(
                shape = RoundedCornerShape(24.dp),
                shadowElevation = 4.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.linearGradient(
                                colors = listOf(PetrolTeal, PetrolTealLight)
                            )
                        )
                        .padding(18.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.PhoneAndroid,
                                    contentDescription = null,
                                    tint = Color.White.copy(alpha = 0.8f),
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = activeChild.deviceModel,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White.copy(alpha = 0.85f),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "${activeChild.name}'s Device",
                                style = MaterialTheme.typography.headlineMedium,
                                color = Color.White
                            )
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = "Last sync: ${formatRelativeTimestamp(activeChild.lastSeenAt ?: activeChild.updatedAt)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.78f)
                            )
                        }

                        // Battery & Lock status column
                        Column(horizontalAlignment = Alignment.End) {
                            Surface(
                                color = Color.White.copy(alpha = 0.16f),
                                shape = RoundedCornerShape(50)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                ) {
                                    Icon(
                                        imageVector = if (activeChild.charging) Icons.Rounded.BatteryChargingFull else Icons.Rounded.BatteryStd,
                                        contentDescription = "Battery level",
                                        tint = Color.White,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(
                                        text = "${activeChild.batteryLevel}%",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White
                                    )
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            val statusText = when {
                                activeChild.deviceLocked -> "PAUSED"
                                activeDowntime != null -> "DOWNTIME"
                                activeChild.remainingMinutesToday <= 0 -> "LIMIT REACHED"
                                else -> "ACTIVE"
                            }
                            val statusBg = if (statusText == "ACTIVE") MintSage else WarmCoral
                            StatusChip(text = statusText, containerColor = statusBg, contentColor = Color.White)
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    // Pairing code pill
                    Surface(
                        color = Color.White.copy(alpha = 0.12f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                        ) {
                            Column {
                                Text(
                                    text = "CHILD PAIRING CODE",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Color.White.copy(alpha = 0.7f)
                                )
                                Text(
                                    text = activeChild.pairingCode,
                                    style = MaterialTheme.typography.titleLarge.copy(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold
                                    ),
                                    color = Color.White
                                )
                            }
                            Row {
                                IconButton(
                                    onClick = { showEditMessageDialog = true },
                                    modifier = Modifier.testTag("edit_lock_message_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Edit,
                                        contentDescription = "Edit pause screen message",
                                        tint = Color.White
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        clipboard.setText(AnnotatedString(activeChild.pairingCode))
                                        onCopiedPairingCode()
                                    },
                                    modifier = Modifier.testTag("copy_pairing_code_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.ContentCopy,
                                        contentDescription = "Copy pairing code",
                                        tint = Color.White
                                    )
                                }
                            }
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { onToggleLock(activeChild) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (activeChild.deviceLocked) MintSage else WarmCoral,
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("instant_pause_button")
                        ) {
                            Icon(
                                imageVector = if (activeChild.deviceLocked) Icons.Rounded.LockOpen else Icons.Rounded.Lock,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = stringResource(
                                    if (activeChild.deviceLocked) R.string.action_resume_device else R.string.action_pause_device
                                )
                            )
                        }

                        FilledTonalButton(
                            onClick = { onGrantBonus(activeChild, 15) },
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = Color.White.copy(alpha = 0.2f),
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("grant_bonus_button")
                        ) {
                            Icon(Icons.Rounded.AddAlarm, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(R.string.action_grant_bonus))
                        }
                    }

                    Spacer(Modifier.height(10.dp))

                    FilledTonalButton(
                        onClick = onOpenLiveMonitor,
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = Color.White.copy(alpha = 0.18f),
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("open_live_monitor_button")
                    ) {
                        Icon(Icons.Rounded.Videocam, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Live Camera, Sound & Flashlight")
                    }
                }
            }
        }

        // Screen Time Ring & Top Apps Card
        item(key = "screen_time_card") {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    ScreenTimeArcGauge(
                        usedMinutes = activeChild.usedMinutesToday,
                        totalAllowedMinutes = activeChild.totalAllowedMinutesToday,
                        locked = activeChild.deviceLocked
                    )
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Today's Screen Time",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                        if (activeChild.bonusMinutesToday > 0) {
                            Text(
                                text = "Includes +${activeChild.bonusMinutesToday}m bonus",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        val topApps = detail.appRules.take(3)
                        if (topApps.isEmpty()) {
                            Text(
                                text = "No app usage synced yet. Sync from Child Companion or add app rules in Limits.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        } else {
                            topApps.forEach { app ->
                                Column(modifier = Modifier.padding(vertical = 4.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = app.appName,
                                            style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            text = if (app.blocked) "Blocked" else formatMinutesCompact(app.usedMinutesToday),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (app.blocked) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Spacer(Modifier.height(3.dp))
                                    val barProgress = if (activeChild.totalAllowedMinutesToday > 0) {
                                        (app.usedMinutesToday.toFloat() / activeChild.totalAllowedMinutesToday).coerceIn(0.05f, 1f)
                                    } else 0.1f
                                    LinearProgressIndicator(
                                        progress = { barProgress },
                                        color = if (app.blocked) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary,
                                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(5.dp)
                                            .clip(RoundedCornerShape(50))
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Quick Control 2x2 Grid
        item(key = "quick_grid") {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    QuickTile(
                        title = "Downtime",
                        subtitle = "${detail.schedules.count { it.enabled }} active",
                        icon = Icons.Rounded.Bedtime,
                        accent = MaterialTheme.colorScheme.primary,
                        tag = "quick_tile_downtime",
                        onClick = { onNavigateTab(1) },
                        modifier = Modifier.weight(1f)
                    )
                    QuickTile(
                        title = "App Rules",
                        subtitle = "${detail.appRules.count { it.blocked }} blocked",
                        icon = Icons.Rounded.Apps,
                        accent = MaterialTheme.colorScheme.tertiary,
                        tag = "quick_tile_apps",
                        onClick = { onNavigateTab(1) },
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    QuickTile(
                        title = "Safe Zones",
                        subtitle = activeChild.lastLocationLabel ?: "${detail.geofences.size} zones",
                        icon = Icons.Rounded.LocationOn,
                        accent = MaterialTheme.colorScheme.secondary,
                        tag = "quick_tile_location",
                        onClick = { onNavigateTab(2) },
                        modifier = Modifier.weight(1f)
                    )
                    QuickTile(
                        title = "Web Filter",
                        subtitle = "${activeChild.blockedCategories.size} categories blocked",
                        icon = Icons.Rounded.Language,
                        accent = PetrolTeal,
                        tag = "quick_tile_web",
                        onClick = { onNavigateTab(2) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }

    if (showEditMessageDialog) {
        var msgInput by remember(activeChild.lockMessage) { mutableStateOf(activeChild.lockMessage) }
        AlertDialog(
            onDismissRequest = { showEditMessageDialog = false },
            title = { Text("Pause Screen Message") },
            text = {
                OutlinedTextField(
                    value = msgInput,
                    onValueChange = { msgInput = it.take(160) },
                    label = { Text("Message shown to ${activeChild.name}") },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    onUpdateLockMessage(activeChild, msgInput)
                    showEditMessageDialog = false
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showEditMessageDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun QuickTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    tag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag(tag)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Surface(
                color = accent.copy(alpha = 0.14f),
                shape = CircleShape,
                modifier = Modifier.size(38.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
                }
            }
            Spacer(Modifier.height(10.dp))
            Text(text = title, style = MaterialTheme.typography.titleMedium)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun EmptyFamilyHomeState(onOpenAddChild: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(190.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_pairing_link_1796664916680),
                contentDescription = stringResource(R.string.content_desc_pairing),
                contentScale = ContentScale.Crop
            )
        }
        Spacer(Modifier.height(22.dp))
        Text(
            text = "Add your first child profile",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = "Create a child profile to generate a 6-digit pairing code, set screen-time schedules, monitor apps, and track GPS safe zones.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(20.dp))
        Button(
            onClick = onOpenAddChild,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("empty_add_child_button")
        ) {
            Icon(Icons.Rounded.Add, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(R.string.action_add_child))
        }
    }
}
