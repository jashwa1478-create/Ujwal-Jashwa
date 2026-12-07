package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.AlertSeverity
import com.example.data.model.AlertType
import com.example.data.model.SafetyAlert
import com.example.data.model.TimeRequestStatus
import com.example.ui.components.StatusChip
import com.example.ui.components.formatRelativeTimestamp
import com.example.ui.theme.MintSage

private enum class AlertFilter(val label: String) {
    ALL("All"),
    URGENT("SOS & Urgent"),
    LOCATION("Location"),
    WEB("Web & Apps"),
    TIME("Time Requests"),
}

@Composable
fun ParentAlertsTab(
    alerts: List<SafetyAlert>,
    onDecideTimeRequest: (SafetyAlert, Boolean) -> Unit,
    onResolveAlert: (SafetyAlert) -> Unit,
    onDeleteAlert: (SafetyAlert) -> Unit,
) {
    var selectedFilter by remember { mutableStateOf(AlertFilter.ALL) }

    val filtered = remember(alerts, selectedFilter) {
        when (selectedFilter) {
            AlertFilter.ALL -> alerts
            AlertFilter.URGENT -> alerts.filter { it.parsedType == AlertType.SOS || it.parsedSeverity == AlertSeverity.HIGH }
            AlertFilter.LOCATION -> alerts.filter { it.parsedType == AlertType.GEOFENCE || it.parsedType == AlertType.CHECK_IN }
            AlertFilter.WEB -> alerts.filter { it.parsedType == AlertType.WEB_BLOCK || it.parsedType == AlertType.APP_BLOCK }
            AlertFilter.TIME -> alerts.filter { it.parsedType == AlertType.TIME_REQUEST || it.parsedType == AlertType.SCREEN_TIME }
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item(key = "alert_filters") {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(AlertFilter.entries, key = { it.name }) { filter ->
                    FilterChip(
                        selected = selectedFilter == filter,
                        onClick = { selectedFilter = filter },
                        label = { Text(filter.label) },
                        modifier = Modifier.testTag("alert_filter_${filter.name}")
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            item(key = "alerts_empty") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 48.dp, horizontal = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Rounded.NotificationsNone,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(56.dp)
                    )
                    Spacer(Modifier.height(12.dp))
                    Text("All clear!", style = MaterialTheme.typography.headlineSmall)
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "SOS alerts, safe-zone check-ins, blocked sites, and extra-time requests appear here in real time.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            items(filtered, key = { it.id }) { alert ->
                val isHigh = alert.parsedSeverity == AlertSeverity.HIGH || alert.parsedType == AlertType.SOS
                val icon = when (alert.parsedType) {
                    AlertType.SOS -> Icons.Rounded.Warning
                    AlertType.GEOFENCE, AlertType.CHECK_IN -> Icons.Rounded.LocationOn
                    AlertType.WEB_BLOCK, AlertType.APP_BLOCK -> Icons.Rounded.Language
                    AlertType.TIME_REQUEST, AlertType.SCREEN_TIME -> Icons.Rounded.Schedule
                }
                val cardBg = if (isHigh && !alert.resolved) {
                    MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f)
                } else {
                    MaterialTheme.colorScheme.surface
                }

                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = cardBg),
                    border = BorderStroke(
                        1.dp,
                        if (isHigh && !alert.resolved) MaterialTheme.colorScheme.error.copy(alpha = 0.4f)
                        else MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = when {
                                    isHigh -> MaterialTheme.colorScheme.error
                                    alert.parsedType == AlertType.CHECK_IN -> MintSage
                                    else -> MaterialTheme.colorScheme.primary
                                },
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = alert.title,
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        modifier = Modifier.weight(1f)
                                    )
                                    Text(
                                        text = formatRelativeTimestamp(alert.createdAt),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = "${alert.childName} • ${alert.detail}",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        Spacer(Modifier.height(10.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            when (alert.parsedRequestStatus) {
                                TimeRequestStatus.PENDING -> {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.weight(1f)) {
                                        Button(
                                            onClick = { onDecideTimeRequest(alert, true) },
                                            colors = ButtonDefaults.buttonColors(containerColor = MintSage),
                                            modifier = Modifier.testTag("alert_approve_${alert.id}")
                                        ) {
                                            Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Approve +${alert.requestMinutes}m")
                                        }
                                        OutlinedButton(
                                            onClick = { onDecideTimeRequest(alert, false) },
                                            modifier = Modifier.testTag("alert_deny_${alert.id}")
                                        ) {
                                            Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Deny")
                                        }
                                    }
                                }
                                TimeRequestStatus.APPROVED -> {
                                    StatusChip("APPROVED", MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)
                                }
                                TimeRequestStatus.DENIED -> {
                                    StatusChip("DENIED", MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                TimeRequestStatus.NONE -> {
                                    if (alert.resolved) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Rounded.CheckCircle, contentDescription = null, tint = MintSage, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Acknowledged", style = MaterialTheme.typography.labelSmall, color = MintSage)
                                        }
                                    } else {
                                        TextButton(
                                            onClick = { onResolveAlert(alert) },
                                            modifier = Modifier.testTag("alert_resolve_${alert.id}")
                                        ) {
                                            Text("Mark Resolved")
                                        }
                                    }
                                }
                            }

                            IconButton(
                                onClick = { onDeleteAlert(alert) },
                                modifier = Modifier.testTag("alert_delete_${alert.id}")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.DeleteOutline,
                                    contentDescription = "Delete alert",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
