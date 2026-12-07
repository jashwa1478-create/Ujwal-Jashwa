package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.rounded.ChildCare
import androidx.compose.material.icons.rounded.Pin
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.model.ChildDevice
import com.example.data.model.DeviceRole
import com.example.ui.components.formatMinutesCompact
import com.example.viewmodel.ChildDetailBundle
import com.example.viewmodel.FamilyViewModel
import com.example.viewmodel.UiState
import kotlin.math.roundToInt

private data class ParentTabSpec(
    val index: Int,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String,
)

private val parentTabs = listOf(
    ParentTabSpec(0, R.string.nav_home, Icons.Filled.Home, Icons.Outlined.Home, "nav_home"),
    ParentTabSpec(1, R.string.nav_limits, Icons.Filled.Timer, Icons.Outlined.Timer, "nav_limits"),
    ParentTabSpec(2, R.string.nav_safety, Icons.Filled.Shield, Icons.Outlined.Shield, "nav_safety"),
    ParentTabSpec(3, R.string.nav_alerts, Icons.Filled.Notifications, Icons.Outlined.Notifications, "nav_alerts"),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ParentShellScreen(
    viewModel: FamilyViewModel,
    onSignOut: () -> Unit,
) {
    val childrenState by viewModel.childrenState.collectAsStateWithLifecycle()
    val activeChild by viewModel.activeChild.collectAsStateWithLifecycle()
    val detailState by viewModel.childDetailState.collectAsStateWithLifecycle()
    val alertsState by viewModel.alertsState.collectAsStateWithLifecycle()
    val profileState by viewModel.profileState.collectAsStateWithLifecycle()
    val liveSessionState by viewModel.liveSessionState.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()

    var currentTab by remember { mutableIntStateOf(0) }
    var showLiveMonitor by remember { mutableStateOf(false) }
    var showAddChildDialog by remember { mutableStateOf(false) }
    var showSettingsDialog by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(statusMessage) {
        statusMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusMessage()
        }
    }

    if (currentTab != 0) {
        BackHandler { currentTab = 0 }
    }

    val children = (childrenState as? UiState.Success)?.data.orEmpty()
    val detail = (detailState as? UiState.Success)?.data ?: ChildDetailBundle()
    val alerts = (alertsState as? UiState.Success)?.data.orEmpty()
    val liveSession = (liveSessionState as? UiState.Success)?.data
    val unreadAlerts = remember(alerts) { alerts.count { !it.resolved } }
    val currentPin = (profileState as? UiState.Success)?.data?.parentPin ?: "1234"

    if (showLiveMonitor && activeChild != null) {
        val child = activeChild!!
        ParentLiveMonitorScreen(
            child = child,
            session = liveSession,
            onUpdateControls = { active, video, audio, facing, flash ->
                viewModel.updateLiveSession(child.id, active, video, audio, facing, flash)
            },
            onBack = { showLiveMonitor = false }
        )
        return
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 680.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.titleLarge
                            )
                            Text(
                                text = "Parent Hub",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = { viewModel.selectDeviceRole(DeviceRole.CHILD) },
                            modifier = Modifier.testTag("switch_to_child_mode_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ChildCare,
                                contentDescription = "Switch to Child Companion Mode"
                            )
                        }
                        IconButton(
                            onClick = { showSettingsDialog = true },
                            modifier = Modifier.testTag("parent_settings_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Settings,
                                contentDescription = "Family Settings"
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background
                    )
                )
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar {
                        parentTabs.forEach { tab ->
                            val selected = currentTab == tab.index
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = tab.index },
                                icon = {
                                    if (tab.index == 3 && unreadAlerts > 0) {
                                        BadgedBox(badge = { Badge { Text("$unreadAlerts") } }) {
                                            Icon(
                                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = stringResource(tab.labelRes)
                                            )
                                        }
                                    } else {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = stringResource(tab.labelRes)
                                        )
                                    }
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag(tab.tag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(modifier = Modifier.fillMaxHeight()) {
                        parentTabs.forEach { tab ->
                            val selected = currentTab == tab.index
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTab = tab.index },
                                icon = {
                                    if (tab.index == 3 && unreadAlerts > 0) {
                                        BadgedBox(badge = { Badge { Text("$unreadAlerts") } }) {
                                            Icon(
                                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = stringResource(tab.labelRes)
                                            )
                                        }
                                    } else {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = stringResource(tab.labelRes)
                                        )
                                    }
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag(tab.tag)
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Box(modifier = Modifier.fillMaxSize().widthIn(max = 760.dp)) {
                        when (val cs = childrenState) {
                            UiState.Loading -> {
                                CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                            }
                            is UiState.Error -> {
                                BoxPlaceholderText("Error: ${cs.message}")
                            }
                            is UiState.Success -> {
                                when (currentTab) {
                                    0 -> ParentHomeTab(
                                        children = children,
                                        activeChild = activeChild,
                                        detail = detail,
                                        alerts = alerts,
                                        onSelectChild = viewModel::selectActiveChild,
                                        onOpenAddChild = { showAddChildDialog = true },
                                        onToggleLock = { viewModel.toggleLock(it) },
                                        onUpdateLockMessage = viewModel::updateLockMessage,
                                        onGrantBonus = viewModel::grantBonusTime,
                                        onDecideTimeRequest = viewModel::decideTimeRequest,
                                        onNavigateTab = { currentTab = it },
                                        onOpenLiveMonitor = { showLiveMonitor = true },
                                        onCopiedPairingCode = {
                                            viewModel.selectActiveChild(activeChild?.id ?: "")
                                        }
                                    )
                                    1 -> ParentLimitsTab(
                                        activeChild = activeChild,
                                        detail = detail,
                                        onUpdateDailyLimit = viewModel::updateDailyLimit,
                                        onAddSchedule = viewModel::addSchedule,
                                        onToggleSchedule = viewModel::toggleSchedule,
                                        onDeleteSchedule = viewModel::deleteSchedule,
                                        onUpsertAppRule = viewModel::addOrUpdateAppRule,
                                        onDeleteAppRule = viewModel::deleteAppRule
                                    )
                                    2 -> ParentSafetyTab(
                                        activeChild = activeChild,
                                        detail = detail,
                                        onAddGeofence = viewModel::addGeofence,
                                        onToggleGeofence = viewModel::toggleGeofence,
                                        onDeleteGeofence = viewModel::deleteGeofence,
                                        onUpdateWebPolicy = { child, safe, cats, blocked, allowed, kw ->
                                            viewModel.updateWebFilterPolicy(child, safe, cats, blocked, allowed, kw)
                                        }
                                    )
                                    3 -> ParentAlertsTab(
                                        alerts = alerts,
                                        onDecideTimeRequest = viewModel::decideTimeRequest,
                                        onResolveAlert = viewModel::resolveAlert,
                                        onDeleteAlert = viewModel::deleteAlert
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddChildDialog) {
        AddChildDialog(
            onDismiss = { showAddChildDialog = false },
            onSave = { name, model, limit, color ->
                viewModel.addChild(name, model, limit, color)
                showAddChildDialog = false
            }
        )
    }

    if (showSettingsDialog) {
        ParentSettingsDialog(
            currentPin = currentPin,
            activeChild = activeChild,
            onDismiss = { showSettingsDialog = false },
            onUpdatePin = { newPin -> viewModel.updateParentPin(newPin) },
            onDeleteActiveChild = { child ->
                viewModel.deleteChild(child)
                showSettingsDialog = false
            },
            onSwitchRole = {
                showSettingsDialog = false
                viewModel.selectDeviceRole(DeviceRole.UNSET)
            },
            onSignOut = {
                showSettingsDialog = false
                onSignOut()
            }
        )
    }
}

@Composable
private fun AddChildDialog(
    onDismiss: () -> Unit,
    onSave: (String, String, Int, String) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var deviceModel by remember { mutableStateOf("Child Android Phone") }
    var dailyLimit by remember { mutableFloatStateOf(120f) }
    var colorKey by remember { mutableStateOf("TEAL") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Child Profile") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(50) },
                    label = { Text("Child Name") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("add_child_name_input")
                )
                OutlinedTextField(
                    value = deviceModel,
                    onValueChange = { deviceModel = it.take(80) },
                    label = { Text("Device Label") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Daily Screen Time: ${formatMinutesCompact(dailyLimit.roundToInt())}", style = MaterialTheme.typography.labelMedium)
                Slider(
                    value = dailyLimit,
                    onValueChange = { dailyLimit = (it / 15f).roundToInt() * 15f },
                    valueRange = 30f..360f
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("TEAL", "MINT", "CORAL", "AMBER").forEach { key ->
                        FilterChip(
                            selected = colorKey == key,
                            onClick = { colorKey = key },
                            label = { Text(key.lowercase().replaceFirstChar { it.uppercaseChar() }) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = name.trim().isNotEmpty(),
                onClick = { onSave(name.trim(), deviceModel.trim(), dailyLimit.roundToInt(), colorKey) },
                modifier = Modifier.testTag("confirm_add_child_button")
            ) { Text("Create") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun ParentSettingsDialog(
    currentPin: String,
    activeChild: ChildDevice?,
    onDismiss: () -> Unit,
    onUpdatePin: (String) -> Unit,
    onDeleteActiveChild: (ChildDevice) -> Unit,
    onSwitchRole: () -> Unit,
    onSignOut: () -> Unit,
) {
    var pinInput by remember(currentPin) { mutableStateOf(currentPin) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Family Hub Settings") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = pinInput,
                    onValueChange = { pinInput = it.filter { c -> c.isDigit() }.take(6) },
                    label = { Text("Parent PIN (4-6 digits to exit Child Mode)") },
                    leadingIcon = { Icon(Icons.Rounded.Pin, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Button(
                    enabled = pinInput.length in 4..6 && pinInput != currentPin,
                    onClick = { onUpdatePin(pinInput) },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Update Parent PIN") }

                OutlinedButton(
                    onClick = onSwitchRole,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(stringResource(R.string.action_switch_mode))
                }

                if (activeChild != null) {
                    TextButton(
                        onClick = { onDeleteActiveChild(activeChild) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Remove ${activeChild.name}'s Profile", color = MaterialTheme.colorScheme.error)
                    }
                }

                OutlinedButton(
                    onClick = onSignOut,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_sign_out_button")
                ) {
                    Icon(Icons.AutoMirrored.Rounded.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.action_sign_out))
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}
