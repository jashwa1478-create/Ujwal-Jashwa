package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.GpsFixed
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.ChildDevice
import com.example.data.model.FamilySafetyEngine
import com.example.data.model.GeofenceZone
import com.example.data.model.WebCategory
import com.example.device.DeviceTelemetryHelper
import com.example.ui.components.SafeZoneRadarCanvas
import com.example.ui.components.StatusChip
import com.example.ui.components.formatRelativeTimestamp
import com.example.viewmodel.ChildDetailBundle
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ParentSafetyTab(
    activeChild: ChildDevice?,
    detail: ChildDetailBundle,
    onAddGeofence: (String, String, Double, Double, Int) -> Unit,
    onToggleGeofence: (String, GeofenceZone) -> Unit,
    onDeleteGeofence: (String, GeofenceZone) -> Unit,
    onUpdateWebPolicy: (
        child: ChildDevice,
        safeSearch: Boolean,
        blockedCats: List<String>,
        blockedDomains: List<String>,
        allowedDomains: List<String>,
        flaggedKeywords: List<String>,
    ) -> Unit,
) {
    if (activeChild == null) {
        BoxPlaceholderText("Add a child profile on Home to configure GPS safe zones and web content filtering.")
        return
    }

    val context = LocalContext.current
    var selectedSegment by remember { mutableIntStateOf(0) }
    var showAddZoneDialog by remember { mutableStateOf(false) }

    LazyColumn(
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item(key = "safety_segment") {
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = selectedSegment == 0,
                    onClick = { selectedSegment = 0 },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                    icon = { Icon(Icons.Rounded.LocationOn, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    modifier = Modifier.testTag("segment_location")
                ) { Text("Location & Zones") }
                SegmentedButton(
                    selected = selectedSegment == 1,
                    onClick = { selectedSegment = 1 },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                    icon = { Icon(Icons.Rounded.Language, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    modifier = Modifier.testTag("segment_web")
                ) { Text("Web & Content") }
            }
        }

        if (selectedSegment == 0) {
            item(key = "radar_canvas") {
                SafeZoneRadarCanvas(child = activeChild, zones = detail.geofences)
            }

            if (activeChild.lastLatitude != null && activeChild.lastLongitude != null) {
                item(key = "open_maps_btn") {
                    OutlinedButton(
                        onClick = {
                            val uri = Uri.parse(
                                "geo:${activeChild.lastLatitude},${activeChild.lastLongitude}?q=${activeChild.lastLatitude},${activeChild.lastLongitude}(${Uri.encode(activeChild.name)})"
                            )
                            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, uri)) }
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("open_in_maps_button")
                    ) {
                        Icon(Icons.Rounded.Map, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Open Last Location in Maps")
                    }
                }
            }

            item(key = "geofence_header") {
                SectionHeaderRow(
                    title = "Geofence Safe Zones",
                    actionLabel = "Add Zone",
                    tag = "add_geofence_button",
                    onAction = { showAddZoneDialog = true }
                )
            }

            if (detail.geofences.isEmpty()) {
                item(key = "geofence_empty") {
                    EmptyInlineCard("Add safe zones like Home or School to receive instant alerts when ${activeChild.name} checks in outside them.")
                }
            } else {
                items(detail.geofences, key = { "zone_${it.id}" }) { zone ->
                    val distText = if (activeChild.lastLatitude != null && activeChild.lastLongitude != null) {
                        val d = FamilySafetyEngine.distanceMeters(
                            activeChild.lastLatitude, activeChild.lastLongitude,
                            zone.latitude, zone.longitude
                        ).toInt()
                        if (d <= zone.radiusMeters) "Inside zone" else "${FamilySafetyEngine.formatDistance(d)} away"
                    } else {
                        "Radius ${zone.radiusMeters}m"
                    }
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
                                imageVector = Icons.Rounded.GpsFixed,
                                contentDescription = null,
                                tint = if (zone.enabled) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(zone.name, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = "$distText • Radius ${zone.radiusMeters}m",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = zone.enabled,
                                onCheckedChange = { onToggleGeofence(activeChild.id, zone) },
                                modifier = Modifier.testTag("toggle_zone_${zone.id}")
                            )
                            IconButton(
                                onClick = { onDeleteGeofence(activeChild.id, zone) },
                                modifier = Modifier.testTag("delete_zone_${zone.id}")
                            ) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete safe zone")
                            }
                        }
                    }
                }
            }

            item(key = "history_header") {
                Text(
                    text = "Recent Location Check-Ins",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }

            if (detail.locationLogs.isEmpty()) {
                item(key = "history_empty") {
                    EmptyInlineCard("No check-ins recorded yet.")
                }
            } else {
                items(detail.locationLogs.take(8), key = { "loc_${it.id}" }) { log ->
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(log.label.ifBlank { log.parsedZoneStatus.label }, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = "%.4f, %.4f • %s".format(log.latitude, log.longitude, formatRelativeTimestamp(log.createdAt)),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            StatusChip(
                                text = log.parsedZoneStatus.label,
                                containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        } else {
            // Web & Content Filter Segment
            item(key = "safesearch_card") {
                Card(
                    shape = RoundedCornerShape(20.dp),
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
                        Icon(Icons.Rounded.Search, contentDescription = null, tint = MaterialTheme.colorScheme.secondary)
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("SafeSearch Enforcement", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = "Filters explicit results inside Child Safe Browser.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = activeChild.safeSearchEnabled,
                            onCheckedChange = { enabled ->
                                onUpdateWebPolicy(
                                    activeChild,
                                    enabled,
                                    activeChild.blockedCategories,
                                    activeChild.blockedDomains,
                                    activeChild.allowedDomains,
                                    activeChild.flaggedKeywords
                                )
                            },
                            modifier = Modifier.testTag("safesearch_switch")
                        )
                    }
                }
            }

            item(key = "category_filters") {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Blocked Web Categories", style = MaterialTheme.typography.titleLarge)
                        WebCategory.entries.forEach { cat ->
                            val isBlocked = cat.id in activeChild.blockedCategories
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(cat.label, style = MaterialTheme.typography.bodyLarge)
                                Switch(
                                    checked = isBlocked,
                                    onCheckedChange = { next ->
                                        val updated = if (next) activeChild.blockedCategories + cat.id
                                        else activeChild.blockedCategories - cat.id
                                        onUpdateWebPolicy(
                                            activeChild,
                                            activeChild.safeSearchEnabled,
                                            updated,
                                            activeChild.blockedDomains,
                                            activeChild.allowedDomains,
                                            activeChild.flaggedKeywords
                                        )
                                    },
                                    modifier = Modifier.testTag("web_cat_${cat.id}")
                                )
                            }
                        }
                    }
                }
            }

            item(key = "custom_domains_card") {
                ChipListEditorCard(
                    title = "Custom Blocked Websites",
                    placeholder = "e.g. tiktok.com",
                    items = activeChild.blockedDomains,
                    tagPrefix = "blocked_domain",
                    onAdd = { domain ->
                        onUpdateWebPolicy(
                            activeChild,
                            activeChild.safeSearchEnabled,
                            activeChild.blockedCategories,
                            activeChild.blockedDomains + domain,
                            activeChild.allowedDomains,
                            activeChild.flaggedKeywords
                        )
                    },
                    onRemove = { domain ->
                        onUpdateWebPolicy(
                            activeChild,
                            activeChild.safeSearchEnabled,
                            activeChild.blockedCategories,
                            activeChild.blockedDomains - domain,
                            activeChild.allowedDomains,
                            activeChild.flaggedKeywords
                        )
                    }
                )
            }

            item(key = "allowed_domains_card") {
                ChipListEditorCard(
                    title = "Always Allowed Websites",
                    placeholder = "e.g. khanacademy.org",
                    items = activeChild.allowedDomains,
                    tagPrefix = "allowed_domain",
                    onAdd = { domain ->
                        onUpdateWebPolicy(
                            activeChild,
                            activeChild.safeSearchEnabled,
                            activeChild.blockedCategories,
                            activeChild.blockedDomains,
                            activeChild.allowedDomains + domain,
                            activeChild.flaggedKeywords
                        )
                    },
                    onRemove = { domain ->
                        onUpdateWebPolicy(
                            activeChild,
                            activeChild.safeSearchEnabled,
                            activeChild.blockedCategories,
                            activeChild.blockedDomains,
                            activeChild.allowedDomains - domain,
                            activeChild.flaggedKeywords
                        )
                    }
                )
            }

            item(key = "keyword_monitor_card") {
                ChipListEditorCard(
                    title = "Keyword Safety Alerts",
                    placeholder = "Flagged word or phrase",
                    items = activeChild.flaggedKeywords,
                    tagPrefix = "flagged_keyword",
                    onAdd = { kw ->
                        onUpdateWebPolicy(
                            activeChild,
                            activeChild.safeSearchEnabled,
                            activeChild.blockedCategories,
                            activeChild.blockedDomains,
                            activeChild.allowedDomains,
                            activeChild.flaggedKeywords + kw
                        )
                    },
                    onRemove = { kw ->
                        onUpdateWebPolicy(
                            activeChild,
                            activeChild.safeSearchEnabled,
                            activeChild.blockedCategories,
                            activeChild.blockedDomains,
                            activeChild.allowedDomains,
                            activeChild.flaggedKeywords - kw
                        )
                    }
                )
            }
        }
    }

    if (showAddZoneDialog) {
        AddGeofenceDialog(
            initialLat = activeChild.lastLatitude ?: 37.7749,
            initialLng = activeChild.lastLongitude ?: -122.4194,
            onDismiss = { showAddZoneDialog = false },
            onSave = { name, lat, lng, radius ->
                onAddGeofence(activeChild.id, name, lat, lng, radius)
                showAddZoneDialog = false
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChipListEditorCard(
    title: String,
    placeholder: String,
    items: List<String>,
    tagPrefix: String,
    onAdd: (String) -> Unit,
    onRemove: (String) -> Unit,
) {
    var input by remember { mutableStateOf("") }
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it.take(80) },
                    placeholder = { Text(placeholder) },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("${tagPrefix}_input")
                )
                Button(
                    enabled = input.trim().isNotEmpty(),
                    onClick = {
                        onAdd(input.trim().lowercase())
                        input = ""
                    },
                    modifier = Modifier.testTag("${tagPrefix}_add_btn")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Add")
                }
            }
            if (items.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    items.forEach { item ->
                        InputChip(
                            selected = false,
                            onClick = { onRemove(item) },
                            label = { Text(item) },
                            trailingIcon = {
                                Icon(Icons.Rounded.Close, contentDescription = "Remove $item", modifier = Modifier.size(16.dp))
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AddGeofenceDialog(
    initialLat: Double,
    initialLng: Double,
    onDismiss: () -> Unit,
    onSave: (String, Double, Double, Int) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("Home") }
    var latText by remember { mutableStateOf("%.5f".format(initialLat)) }
    var lngText by remember { mutableStateOf("%.5f".format(initialLng)) }
    var radius by remember { mutableFloatStateOf(250f) }

    val locLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { granted ->
        if (granted.values.any { it }) {
            scope.launch {
                DeviceTelemetryHelper.fetchCurrentLocation(context)?.let { loc ->
                    latText = "%.5f".format(loc.latitude)
                    lngText = "%.5f".format(loc.longitude)
                }
            }
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Safe Zone") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(60) },
                    label = { Text("Zone Name (Home, School, Park)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(
                    onClick = {
                        if (DeviceTelemetryHelper.hasLocationPermission(context)) {
                            scope.launch {
                                DeviceTelemetryHelper.fetchCurrentLocation(context)?.let { loc ->
                                    latText = "%.5f".format(loc.latitude)
                                    lngText = "%.5f".format(loc.longitude)
                                }
                            }
                        } else {
                            locLauncher.launch(
                                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.MyLocation, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Use My Current GPS")
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = latText,
                        onValueChange = { latText = it },
                        label = { Text("Latitude") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = lngText,
                        onValueChange = { lngText = it },
                        label = { Text("Longitude") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Text("Radius: ${radius.roundToInt()} meters", style = MaterialTheme.typography.labelMedium)
                Slider(
                    value = radius,
                    onValueChange = { radius = (it / 50f).roundToInt() * 50f },
                    valueRange = 100f..2000f
                )
            }
        },
        confirmButton = {
            val lat = latText.toDoubleOrNull()
            val lng = lngText.toDoubleOrNull()
            Button(
                enabled = name.trim().isNotEmpty() && lat != null && lng != null,
                onClick = { onSave(name.trim(), lat!!, lng!!, radius.roundToInt()) }
            ) { Text("Save Zone") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
