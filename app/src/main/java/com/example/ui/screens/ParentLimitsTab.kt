package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.AppCategory
import com.example.data.model.AppRule
import com.example.data.model.ChildDevice
import com.example.data.model.DowntimeSchedule
import com.example.ui.components.StatusChip
import com.example.ui.components.formatMinutesCompact
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.viewmodel.ChildDetailBundle
import kotlin.math.roundToInt

@Composable
fun ParentLimitsTab(
    activeChild: ChildDevice?,
    detail: ChildDetailBundle,
    onUpdateDailyLimit: (ChildDevice, Int) -> Unit,
    onAddSchedule: (String, String, Int, Int, Int, Int, List<Int>) -> Unit,
    onToggleSchedule: (String, DowntimeSchedule) -> Unit,
    onDeleteSchedule: (String, DowntimeSchedule) -> Unit,
    onUpsertAppRule: (String, String?, String, String, AppCategory, Boolean, Int) -> Unit,
    onDeleteAppRule: (String, AppRule) -> Unit,
) {
    if (activeChild == null) {
        BoxPlaceholderText("Add a child device on Home to configure screen-time limits, schedules, and app rules.")
        return
    }

    var sliderMinutes by remember(activeChild.id, activeChild.dailyLimitMinutes) {
        mutableFloatStateOf(activeChild.dailyLimitMinutes.toFloat())
    }
    var showAddScheduleDialog by remember { mutableStateOf(false) }
    var showAddAppDialog by remember { mutableStateOf(false) }
    var editingAppRule by remember { mutableStateOf<AppRule?>(null) }

    LazyColumn(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        // Daily Screen Time Budget
        item(key = "daily_limit_card") {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Timer, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(8.dp))
                            Text("Daily Screen Time Limit", style = MaterialTheme.typography.titleLarge)
                        }
                        Text(
                            text = formatMinutesCompact(sliderMinutes.roundToInt()),
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold
                            ),
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Slider(
                        value = sliderMinutes,
                        onValueChange = { sliderMinutes = (it / 15f).roundToInt() * 15f },
                        valueRange = 30f..480f,
                        onValueChangeFinished = {
                            onUpdateDailyLimit(activeChild, sliderMinutes.roundToInt())
                        },
                        modifier = Modifier.testTag("daily_limit_slider")
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("30m", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("Used today: ${formatMinutesCompact(activeChild.usedMinutesToday)}", style = MaterialTheme.typography.bodySmall)
                        Text("8h", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }

        // Downtime Schedules Header
        item(key = "schedules_header") {
            SectionHeaderRow(
                title = "Downtime Schedules",
                actionLabel = "Add",
                tag = "add_schedule_button",
                onAction = { showAddScheduleDialog = true }
            )
        }

        if (detail.schedules.isEmpty()) {
            item(key = "schedules_empty") {
                EmptyInlineCard("No downtime schedules yet. Add Bedtime or Study hours to automatically pause the device.")
            }
        } else {
            items(detail.schedules, key = { "sched_${it.id}" }) { sched ->
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Bedtime,
                            contentDescription = null,
                            tint = if (sched.enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(sched.title, style = MaterialTheme.typography.titleMedium)
                                if (sched.isActiveNow()) {
                                    Spacer(Modifier.width(8.dp))
                                    StatusChip(
                                        text = "ACTIVE",
                                        containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                        contentColor = MaterialTheme.colorScheme.onTertiaryContainer
                                    )
                                }
                            }
                            Text(
                                text = "${sched.formattedRange()} • ${sched.formattedDays()}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = sched.enabled,
                            onCheckedChange = { onToggleSchedule(activeChild.id, sched) },
                            modifier = Modifier.testTag("toggle_schedule_${sched.id}")
                        )
                        IconButton(
                            onClick = { onDeleteSchedule(activeChild.id, sched) },
                            modifier = Modifier.testTag("delete_schedule_${sched.id}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "Delete schedule",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }

        // App Blocker & Limits Header
        item(key = "apps_header") {
            SectionHeaderRow(
                title = "App Blocker & Time Caps",
                actionLabel = "Add App",
                tag = "add_app_rule_button",
                onAction = { showAddAppDialog = true }
            )
        }

        if (detail.appRules.isEmpty()) {
            item(key = "apps_empty") {
                EmptyInlineCard("Add popular apps or sync Usage Access from Child Companion to set per-app blocks and minute caps.")
            }
        } else {
            items(detail.appRules, key = { "app_${it.id}" }) { rule ->
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (rule.blocked) Icons.Rounded.Block else Icons.Rounded.Apps,
                            contentDescription = null,
                            tint = if (rule.blocked) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(rule.appName, style = MaterialTheme.typography.titleMedium)
                            val capLabel = if (rule.dailyLimitMinutes > 0) "Cap ${formatMinutesCompact(rule.dailyLimitMinutes)}" else "No cap"
                            Text(
                                text = "${rule.parsedCategory.label} • Used ${formatMinutesCompact(rule.usedMinutesToday)} • $capLabel",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        TextButton(
                            onClick = { editingAppRule = rule },
                            modifier = Modifier.testTag("edit_app_${rule.id}")
                        ) {
                            Text(if (rule.blocked) "Blocked" else "Edit")
                        }
                        Switch(
                            checked = !rule.blocked,
                            onCheckedChange = { allowed ->
                                onUpsertAppRule(
                                    activeChild.id,
                                    rule.id,
                                    rule.appName,
                                    rule.packageName,
                                    rule.parsedCategory,
                                    !allowed,
                                    rule.dailyLimitMinutes
                                )
                            },
                            modifier = Modifier.testTag("toggle_app_${rule.id}")
                        )
                    }
                }
            }
        }
    }

    if (showAddScheduleDialog) {
        AddScheduleDialog(
            onDismiss = { showAddScheduleDialog = false },
            onSave = { title, sh, sm, eh, em, days ->
                onAddSchedule(activeChild.id, title, sh, sm, eh, em, days)
                showAddScheduleDialog = false
            }
        )
    }

    if (showAddAppDialog || editingAppRule != null) {
        val current = editingAppRule
        AppRuleDialog(
            existing = current,
            onDismiss = {
                showAddAppDialog = false
                editingAppRule = null
            },
            onSave = { name, pkg, cat, blocked, limit ->
                onUpsertAppRule(activeChild.id, current?.id, name, pkg, cat, blocked, limit)
                showAddAppDialog = false
                editingAppRule = null
            },
            onDelete = current?.let { rule ->
                {
                    onDeleteAppRule(activeChild.id, rule)
                    editingAppRule = null
                }
            }
        )
    }
}

@Composable
internal fun SectionHeaderRow(
    title: String,
    actionLabel: String,
    tag: String,
    onAction: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onBackground
        )
        TextButton(
            onClick = onAction,
            modifier = Modifier.testTag(tag)
        ) {
            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
            Text(actionLabel)
        }
    }
}

@Composable
internal fun EmptyInlineCard(message: String) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(16.dp)
        )
    }
}

@Composable
internal fun BoxPlaceholderText(message: String) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddScheduleDialog(
    onDismiss: () -> Unit,
    onSave: (String, Int, Int, Int, Int, List<Int>) -> Unit,
) {
    var title by remember { mutableStateOf("Homework Focus") }
    var startHour by remember { mutableIntStateOf(16) }
    var endHour by remember { mutableIntStateOf(18) }
    val selectedDays = remember { mutableStateListOf(1, 2, 3, 4, 5) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New Downtime Schedule") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it.take(60) },
                    label = { Text("Schedule Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Start hour: %02d:00".format(startHour), style = MaterialTheme.typography.labelMedium)
                Slider(
                    value = startHour.toFloat(),
                    onValueChange = { startHour = it.roundToInt().coerceIn(0, 23) },
                    valueRange = 0f..23f
                )
                Text("End hour: %02d:00".format(endHour), style = MaterialTheme.typography.labelMedium)
                Slider(
                    value = endHour.toFloat(),
                    onValueChange = { endHour = it.roundToInt().coerceIn(0, 23) },
                    valueRange = 0f..23f
                )
                Text("Active Days", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    (1..7).forEach { day ->
                        val active = day in selectedDays
                        FilterChip(
                            selected = active,
                            onClick = { if (active && selectedDays.size > 1) selectedDays.remove(day) else if (!active) selectedDays.add(day) },
                            label = { Text(DowntimeSchedule.dayNumberToShort(day)) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(title.ifBlank { "Quiet Hours" }, startHour, 0, endHour, 0, selectedDays.toList()) }
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AppRuleDialog(
    existing: AppRule?,
    onDismiss: () -> Unit,
    onSave: (String, String, AppCategory, Boolean, Int) -> Unit,
    onDelete: (() -> Unit)?,
) {
    var appName by remember(existing) { mutableStateOf(existing?.appName ?: "") }
    var packageName by remember(existing) { mutableStateOf(existing?.packageName ?: "") }
    var category by remember(existing) { mutableStateOf(existing?.parsedCategory ?: AppCategory.SOCIAL) }
    var blocked by remember(existing) { mutableStateOf(existing?.blocked ?: false) }
    var limitMins by remember(existing) { mutableFloatStateOf((existing?.dailyLimitMinutes ?: 45).toFloat()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Add App Rule" else "Edit ${existing.appName}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = appName,
                    onValueChange = {
                        appName = it.take(80)
                        if (existing == null && packageName.isBlank()) {
                            packageName = "app.${it.lowercase().filter { c -> c.isLetterOrDigit() }}"
                        }
                    },
                    label = { Text("App Name (e.g. YouTube, TikTok)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (existing == null) {
                    OutlinedTextField(
                        value = packageName,
                        onValueChange = { packageName = it.take(140) },
                        label = { Text("Package Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    AppCategory.entries.forEach { cat ->
                        FilterChip(
                            selected = category == cat,
                            onClick = { category = cat },
                            label = { Text(cat.label) }
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Block App Completely", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = blocked, onCheckedChange = { blocked = it })
                }
                if (!blocked) {
                    val cap = limitMins.roundToInt()
                    Text(
                        text = if (cap == 0) "Daily Cap: Unlimited" else "Daily Cap: ${formatMinutesCompact(cap)}",
                        style = MaterialTheme.typography.labelMedium
                    )
                    Slider(
                        value = limitMins,
                        onValueChange = { limitMins = (it / 15f).roundToInt() * 15f },
                        valueRange = 0f..240f
                    )
                }
            }
        },
        confirmButton = {
            Button(
                enabled = appName.trim().isNotEmpty(),
                onClick = {
                    val safePkg = packageName.trim().ifBlank { "app.${appName.lowercase().filter { it.isLetterOrDigit() }.ifBlank { "custom" }}" }
                    onSave(appName.trim(), safePkg, category, blocked, if (blocked) 0 else limitMins.roundToInt())
                }
            ) { Text("Save") }
        },
        dismissButton = {
            Row {
                if (onDelete != null) {
                    TextButton(onClick = onDelete) {
                        Text("Delete", color = MaterialTheme.colorScheme.error)
                    }
                }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        }
    )
}
