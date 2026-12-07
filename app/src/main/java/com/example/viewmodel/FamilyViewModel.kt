package com.example.viewmodel

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firestore.FamilyRepository
import com.example.data.local.DevicePreferencesStore
import com.example.data.local.LocalDevicePrefs
import com.example.data.model.AlertSeverity
import com.example.data.model.AlertType
import com.example.data.model.AppCategory
import com.example.data.model.AppRule
import com.example.data.model.CameraFacing
import com.example.data.model.ChildDevice
import com.example.data.model.DeviceRole
import com.example.data.model.DowntimeSchedule
import com.example.data.model.FamilyProfile
import com.example.data.model.FamilySafetyEngine
import com.example.data.model.GeofenceZone
import com.example.data.model.LiveMonitorSession
import com.example.data.model.LiveStreamStatus
import com.example.data.model.LocationLog
import com.example.data.model.SafetyAlert
import com.example.data.model.TimeRequestStatus
import com.example.data.model.WebFilterDecision
import com.example.data.model.ZoneStatus
import com.example.device.DeviceTelemetryHelper
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

data class ChildDetailBundle(
    val appRules: List<AppRule> = emptyList(),
    val schedules: List<DowntimeSchedule> = emptyList(),
    val geofences: List<GeofenceZone> = emptyList(),
    val locationLogs: List<LocationLog> = emptyList(),
)

@OptIn(ExperimentalCoroutinesApi::class)
class FamilyViewModel(
    private val repository: FamilyRepository,
    private val prefsStore: DevicePreferencesStore,
    private val currentUserId: String,
    private val userDisplayName: String,
) : ViewModel() {

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    private val _lastWebDecision = MutableStateFlow<WebFilterDecision?>(null)
    val lastWebDecision: StateFlow<WebFilterDecision?> = _lastWebDecision.asStateFlow()

    val localPrefs: StateFlow<LocalDevicePrefs> = prefsStore.observePrefs(currentUserId)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), LocalDevicePrefs())

    val profileState: StateFlow<UiState<FamilyProfile?>> = repository.observeProfile(currentUserId)
        .toUiState("Failed to load family profile")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)

    val childrenState: StateFlow<UiState<List<ChildDevice>>> = repository.observeChildren(currentUserId)
        .toUiState("Failed to load child devices")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)

    val alertsState: StateFlow<UiState<List<SafetyAlert>>> = repository.observeAlerts(currentUserId)
        .toUiState("Failed to load safety alerts")
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)

    val activeChild: StateFlow<ChildDevice?> = combine(childrenState, localPrefs) { state, prefs ->
        val list = (state as? UiState.Success)?.data.orEmpty()
        list.firstOrNull { it.id == prefs.activeChildId } ?: list.firstOrNull()
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), null)

    val childDetailState: StateFlow<UiState<ChildDetailBundle>> = activeChild
        .map { it?.id }
        .flatMapLatest { childId ->
            if (childId.isNullOrBlank()) {
                flowOf(UiState.Success(ChildDetailBundle()))
            } else {
                combine(
                    repository.observeAppRules(currentUserId, childId),
                    repository.observeSchedules(currentUserId, childId),
                    repository.observeGeofences(currentUserId, childId),
                    repository.observeLocationLogs(currentUserId, childId),
                ) { rules, schedules, fences, logs ->
                    ChildDetailBundle(
                        appRules = rules,
                        schedules = schedules,
                        geofences = fences,
                        locationLogs = logs,
                    )
                }.toUiState("Failed to load child settings")
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)

    val liveSessionState: StateFlow<UiState<LiveMonitorSession?>> = activeChild
        .map { it?.id }
        .flatMapLatest { childId ->
            if (childId.isNullOrBlank()) {
                flowOf(UiState.Success(null))
            } else {
                repository.observeLiveSession(currentUserId, childId)
                    .toUiState("Failed to observe live check-in session")
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS), UiState.Loading)

    init {
        viewModelScope.launch {
            repository.ensureProfileExists(currentUserId, userDisplayName)
        }
    }

    private fun <T> Flow<T>.toUiState(fallbackMessage: String): Flow<UiState<T>> =
        map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, fallbackMessage, rootError)
                emit(UiState.Error(rootError.message ?: fallbackMessage))
            }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    private fun postMessage(msg: String) {
        _statusMessage.value = msg
    }

    // --- Role & Child Selection ---

    fun selectDeviceRole(role: DeviceRole) {
        viewModelScope.launch {
            prefsStore.setDeviceRole(currentUserId, role)
        }
    }

    fun selectActiveChild(childId: String) {
        viewModelScope.launch {
            prefsStore.setActiveChildId(currentUserId, childId)
        }
    }

    fun pairChildByCode(code: String, onPaired: () -> Unit = {}) {
        val clean = code.trim().uppercase()
        val children = (childrenState.value as? UiState.Success)?.data.orEmpty()
        val matched = children.firstOrNull { it.pairingCode.equals(clean, ignoreCase = true) }
        if (matched == null) {
            postMessage("No child device matches code \"$clean\".")
            return
        }
        viewModelScope.launch {
            prefsStore.setActiveChildId(currentUserId, matched.id)
            prefsStore.setDeviceRole(currentUserId, DeviceRole.CHILD)
            postMessage("Linked to ${matched.name}'s profile")
            onPaired()
        }
    }

    fun verifyParentPin(inputPin: String): Boolean {
        val savedPin = (profileState.value as? UiState.Success)?.data?.parentPin ?: "1234"
        return inputPin.trim() == savedPin
    }

    fun updateParentPin(newPin: String) {
        viewModelScope.launch {
            val res = repository.updateParentPin(currentUserId, newPin.trim())
            if (res.isSuccess) postMessage("Parent PIN updated")
            else postMessage(res.exceptionOrNull()?.localizedMessage ?: "Could not update PIN")
        }
    }

    // --- Parent Actions: Children & Screen Time ---

    fun addChild(name: String, deviceModel: String, dailyLimitMinutes: Int, avatarColor: String) {
        viewModelScope.launch {
            _busy.value = true
            val res = repository.createChildDevice(
                userId = currentUserId,
                name = name,
                deviceModel = deviceModel,
                dailyLimitMinutes = dailyLimitMinutes,
                avatarColor = avatarColor,
            )
            _busy.value = false
            res.onSuccess { newId ->
                prefsStore.setActiveChildId(currentUserId, newId)
                postMessage("Added $name with default Bedtime schedule")
            }.onFailure { err ->
                postMessage(err.localizedMessage ?: "Failed to add child")
            }
        }
    }

    fun deleteChild(child: ChildDevice) {
        viewModelScope.launch {
            val res = repository.deleteChildDevice(currentUserId, child.id)
            if (res.isSuccess) postMessage("Removed ${child.name}")
            else postMessage(res.exceptionOrNull()?.localizedMessage ?: "Could not remove child")
        }
    }

    fun toggleLock(child: ChildDevice, customMessage: String? = null) {
        viewModelScope.launch {
            val nextLocked = !child.deviceLocked
            val res = repository.updateChildLock(currentUserId, child.id, nextLocked, customMessage)
            if (res.isSuccess) {
                postMessage(if (nextLocked) "${child.name}'s device paused" else "${child.name}'s device resumed")
            } else {
                postMessage(res.exceptionOrNull()?.localizedMessage ?: "Failed to update lock state")
            }
        }
    }

    fun updateLockMessage(child: ChildDevice, message: String) {
        viewModelScope.launch {
            val res = repository.updateChildLock(currentUserId, child.id, child.deviceLocked, message)
            if (res.isSuccess) postMessage("Pause message updated")
            else postMessage(res.exceptionOrNull()?.localizedMessage ?: "Failed to update message")
        }
    }

    fun updateDailyLimit(child: ChildDevice, minutes: Int) {
        viewModelScope.launch {
            val res = repository.updateChildDailyLimit(currentUserId, child.id, minutes)
            if (res.isSuccess) postMessage("Daily limit set to ${minutes / 60}h ${minutes % 60}m")
            else postMessage(res.exceptionOrNull()?.localizedMessage ?: "Failed to update daily limit")
        }
    }

    fun grantBonusTime(child: ChildDevice, addMinutes: Int) {
        viewModelScope.launch {
            val res = repository.grantBonusMinutes(currentUserId, child.id, child.bonusMinutesToday, addMinutes)
            if (res.isSuccess) postMessage("Granted +$addMinutes min bonus to ${child.name}")
            else postMessage(res.exceptionOrNull()?.localizedMessage ?: "Failed to grant bonus time")
        }
    }

    // --- Parent Actions: App Rules ---

    fun addOrUpdateAppRule(
        childId: String,
        existingRuleId: String?,
        appName: String,
        packageName: String,
        category: AppCategory,
        blocked: Boolean,
        dailyLimitMinutes: Int,
    ) {
        viewModelScope.launch {
            val res = repository.upsertAppRule(
                userId = currentUserId,
                childId = childId,
                existingRuleId = existingRuleId,
                appName = appName,
                packageName = packageName,
                category = category,
                blocked = blocked,
                dailyLimitMinutes = dailyLimitMinutes,
            )
            if (res.isSuccess) postMessage("Saved rule for $appName")
            else postMessage(res.exceptionOrNull()?.localizedMessage ?: "Could not save app rule")
        }
    }

    fun deleteAppRule(childId: String, rule: AppRule) {
        viewModelScope.launch {
            val res = repository.deleteAppRule(currentUserId, childId, rule.id)
            if (res.isSuccess) postMessage("Removed ${rule.appName} rule")
            else postMessage(res.exceptionOrNull()?.localizedMessage ?: "Failed to delete rule")
        }
    }

    // --- Parent Actions: Downtime Schedules ---

    fun addSchedule(
        childId: String,
        title: String,
        startHour: Int,
        startMinute: Int,
        endHour: Int,
        endMinute: Int,
        daysMask: List<Int>,
    ) {
        viewModelScope.launch {
            val res = repository.addSchedule(
                userId = currentUserId,
                childId = childId,
                title = title,
                startHour = startHour,
                startMinute = startMinute,
                endHour = endHour,
                endMinute = endMinute,
                daysMask = daysMask,
            )
            if (res.isSuccess) postMessage("Schedule \"$title\" added")
            else postMessage(res.exceptionOrNull()?.localizedMessage ?: "Could not save schedule")
        }
    }

    fun toggleSchedule(childId: String, schedule: DowntimeSchedule) {
        viewModelScope.launch {
            val res = repository.toggleSchedule(currentUserId, childId, schedule.id, !schedule.enabled)
            if (res.isFailure) postMessage("Failed to toggle schedule")
        }
    }

    fun deleteSchedule(childId: String, schedule: DowntimeSchedule) {
        viewModelScope.launch {
            val res = repository.deleteSchedule(currentUserId, childId, schedule.id)
            if (res.isSuccess) postMessage("Deleted schedule")
            else postMessage("Failed to delete schedule")
        }
    }

    // --- Parent Actions: Geofences & Web Filtering ---

    fun addGeofence(
        childId: String,
        name: String,
        latitude: Double,
        longitude: Double,
        radiusMeters: Int,
    ) {
        viewModelScope.launch {
            val res = repository.addGeofence(
                userId = currentUserId,
                childId = childId,
                name = name,
                latitude = latitude,
                longitude = longitude,
                radiusMeters = radiusMeters,
            )
            if (res.isSuccess) postMessage("Safe zone \"$name\" added")
            else postMessage(res.exceptionOrNull()?.localizedMessage ?: "Could not save safe zone")
        }
    }

    fun toggleGeofence(childId: String, zone: GeofenceZone) {
        viewModelScope.launch {
            repository.toggleGeofence(currentUserId, childId, zone.id, !zone.enabled)
        }
    }

    fun deleteGeofence(childId: String, zone: GeofenceZone) {
        viewModelScope.launch {
            val res = repository.deleteGeofence(currentUserId, childId, zone.id)
            if (res.isSuccess) postMessage("Removed safe zone")
        }
    }

    fun updateWebFilterPolicy(
        child: ChildDevice,
        safeSearchEnabled: Boolean = child.safeSearchEnabled,
        blockedCategories: List<String> = child.blockedCategories,
        blockedDomains: List<String> = child.blockedDomains,
        allowedDomains: List<String> = child.allowedDomains,
        flaggedKeywords: List<String> = child.flaggedKeywords,
    ) {
        viewModelScope.launch {
            val res = repository.updateWebFilter(
                userId = currentUserId,
                childId = child.id,
                safeSearchEnabled = safeSearchEnabled,
                blockedCategories = blockedCategories,
                blockedDomains = blockedDomains,
                allowedDomains = allowedDomains,
                flaggedKeywords = flaggedKeywords,
            )
            if (res.isFailure) {
                postMessage(res.exceptionOrNull()?.localizedMessage ?: "Could not update web filter")
            }
        }
    }

    // --- Alerts & Requests ---

    fun decideTimeRequest(alert: SafetyAlert, approved: Boolean) {
        viewModelScope.launch {
            val children = (childrenState.value as? UiState.Success)?.data.orEmpty()
            val child = children.firstOrNull { it.id == alert.childId }
            val currentBonus = child?.bonusMinutesToday ?: 0
            val res = repository.decideTimeRequest(currentUserId, alert, approved, currentBonus)
            if (res.isSuccess) {
                postMessage(if (approved) "Approved +${alert.requestMinutes}m for ${alert.childName}" else "Denied request")
            } else {
                postMessage(res.exceptionOrNull()?.localizedMessage ?: "Failed to process request")
            }
        }
    }

    fun resolveAlert(alert: SafetyAlert) {
        viewModelScope.launch {
            repository.resolveAlert(currentUserId, alert.id, true)
        }
    }

    fun deleteAlert(alert: SafetyAlert) {
        viewModelScope.launch {
            repository.deleteAlert(currentUserId, alert.id)
        }
    }

    // --- Child Companion Actions (Real Hardware Telemetry & Safety Flows) ---

    fun syncChildDeviceTelemetry(context: Context, child: ChildDevice) {
        viewModelScope.launch {
            _busy.value = true
            val battery = DeviceTelemetryHelper.readBatterySnapshot(context)
            val model = DeviceTelemetryHelper.getDeviceModel()
            val usageList = DeviceTelemetryHelper.readTodayAppUsage(context)
            val totalUsedMins = if (usageList.isNotEmpty()) {
                usageList.sumOf { it.usedMinutesToday }.coerceIn(0, 1440)
            } else {
                null
            }
            val gps = DeviceTelemetryHelper.fetchCurrentLocation(context)
            val bundle = (childDetailState.value as? UiState.Success)?.data ?: ChildDetailBundle()

            var locationLabel: String? = null
            var zoneStatus: ZoneStatus? = null
            if (gps != null) {
                val evaluated = FamilySafetyEngine.evaluateGeofences(gps.latitude, gps.longitude, bundle.geofences)
                zoneStatus = evaluated.first
                locationLabel = evaluated.second
            }

            val updateRes = repository.reportChildTelemetry(
                userId = currentUserId,
                childId = child.id,
                deviceModel = model,
                batteryLevel = battery.levelPercent,
                charging = battery.charging,
                usedMinutesToday = totalUsedMins,
                latitude = gps?.latitude,
                longitude = gps?.longitude,
                accuracyMeters = gps?.accuracyMeters,
                locationLabel = locationLabel,
            )

            // Sync discovered app usage stats into appRules subcollection
            if (usageList.isNotEmpty()) {
                val existingByPkg = bundle.appRules.associateBy { it.packageName }
                usageList.take(10).forEach { app ->
                    val existing = existingByPkg[app.packageName]
                    if (existing != null) {
                        repository.updateAppRuleUsage(currentUserId, child.id, existing.id, app.usedMinutesToday)
                    } else {
                        repository.upsertAppRule(
                            userId = currentUserId,
                            childId = child.id,
                            existingRuleId = null,
                            appName = app.appName,
                            packageName = app.packageName,
                            category = app.category,
                            blocked = false,
                            dailyLimitMinutes = 0,
                            usedMinutesToday = app.usedMinutesToday,
                        )
                    }
                }
            }

            // Log GPS & evaluate geofence exit alert
            if (gps != null && zoneStatus != null && locationLabel != null) {
                repository.addLocationLog(
                    userId = currentUserId,
                    childId = child.id,
                    latitude = gps.latitude,
                    longitude = gps.longitude,
                    accuracyMeters = gps.accuracyMeters,
                    label = locationLabel,
                    zoneStatus = zoneStatus,
                )
                if (zoneStatus == ZoneStatus.OUTSIDE_SAFE_ZONE) {
                    repository.createAlert(
                        userId = currentUserId,
                        childId = child.id,
                        childName = child.name,
                        alertType = AlertType.GEOFENCE,
                        severity = AlertSeverity.MEDIUM,
                        title = "${child.name} is outside safe zones",
                        detail = locationLabel,
                    )
                }
            }

            _busy.value = false
            if (updateRes.isSuccess) {
                val parts = buildList {
                    add("Battery ${battery.levelPercent}%")
                    if (totalUsedMins != null) add("${totalUsedMins}m usage")
                    if (gps != null) add("GPS synced")
                }
                postMessage("Synced: ${parts.joinToString(" • ")}")
            } else {
                postMessage(updateRes.exceptionOrNull()?.localizedMessage ?: "Sync failed")
            }
        }
    }

    fun sendSafeCheckIn(context: Context, child: ChildDevice, note: String) {
        viewModelScope.launch {
            _busy.value = true
            val gps = DeviceTelemetryHelper.fetchCurrentLocation(context)
            val battery = DeviceTelemetryHelper.readBatterySnapshot(context)
            val label = note.trim().ifBlank { "I'm safe!" }.take(120)

            repository.reportChildTelemetry(
                userId = currentUserId,
                childId = child.id,
                deviceModel = DeviceTelemetryHelper.getDeviceModel(),
                batteryLevel = battery.levelPercent,
                charging = battery.charging,
                usedMinutesToday = null,
                latitude = gps?.latitude,
                longitude = gps?.longitude,
                accuracyMeters = gps?.accuracyMeters,
                locationLabel = label,
            )
            if (gps != null) {
                repository.addLocationLog(
                    userId = currentUserId,
                    childId = child.id,
                    latitude = gps.latitude,
                    longitude = gps.longitude,
                    accuracyMeters = gps.accuracyMeters,
                    label = label,
                    zoneStatus = ZoneStatus.CHECK_IN,
                )
            }
            val res = repository.createAlert(
                userId = currentUserId,
                childId = child.id,
                childName = child.name,
                alertType = AlertType.CHECK_IN,
                severity = AlertSeverity.INFO,
                title = "${child.name} checked in safe",
                detail = if (gps != null) "$label (GPS shared)" else label,
            )
            _busy.value = false
            if (res.isSuccess) postMessage("Safe check-in sent to parent")
            else postMessage("Failed to send check-in")
        }
    }

    fun sendSosAlert(context: Context, child: ChildDevice) {
        viewModelScope.launch {
            _busy.value = true
            val gps = DeviceTelemetryHelper.fetchCurrentLocation(context)
            val battery = DeviceTelemetryHelper.readBatterySnapshot(context)
            val detail = if (gps != null) {
                "Urgent SOS triggered at %.5f, %.5f (Battery %d%%)".format(
                    gps.latitude, gps.longitude, battery.levelPercent
                )
            } else {
                "Urgent SOS triggered (Battery ${battery.levelPercent}%)"
            }

            if (gps != null) {
                repository.reportChildTelemetry(
                    userId = currentUserId,
                    childId = child.id,
                    deviceModel = DeviceTelemetryHelper.getDeviceModel(),
                    batteryLevel = battery.levelPercent,
                    charging = battery.charging,
                    usedMinutesToday = null,
                    latitude = gps.latitude,
                    longitude = gps.longitude,
                    accuracyMeters = gps.accuracyMeters,
                    locationLabel = "SOS Alert Location",
                )
                repository.addLocationLog(
                    userId = currentUserId,
                    childId = child.id,
                    latitude = gps.latitude,
                    longitude = gps.longitude,
                    accuracyMeters = gps.accuracyMeters,
                    label = "SOS Alert",
                    zoneStatus = ZoneStatus.SOS,
                )
            }
            val res = repository.createAlert(
                userId = currentUserId,
                childId = child.id,
                childName = child.name,
                alertType = AlertType.SOS,
                severity = AlertSeverity.HIGH,
                title = "SOS Alert from ${child.name}",
                detail = detail,
            )
            _busy.value = false
            if (res.isSuccess) postMessage("SOS alert sent immediately!")
            else postMessage("Could not send SOS alert")
        }
    }

    fun requestExtraTime(child: ChildDevice, minutes: Int, reason: String) {
        viewModelScope.launch {
            val safeMins = minutes.coerceIn(5, 120)
            val detail = reason.trim().ifBlank { "${child.name} asked for +$safeMins extra minutes." }
            val res = repository.createAlert(
                userId = currentUserId,
                childId = child.id,
                childName = child.name,
                alertType = AlertType.TIME_REQUEST,
                severity = AlertSeverity.MEDIUM,
                title = "Requesting +$safeMins min screen time",
                detail = detail,
                requestMinutes = safeMins,
                requestStatus = TimeRequestStatus.PENDING,
            )
            if (res.isSuccess) postMessage("Sent +${safeMins}m request to parent")
            else postMessage("Could not send time request")
        }
    }

    fun checkUrlInSafeBrowser(child: ChildDevice, rawInput: String): WebFilterDecision {
        val decision = FamilySafetyEngine.evaluateWebTarget(rawInput, child)
        _lastWebDecision.value = decision
        if (!decision.allowed) {
            viewModelScope.launch {
                repository.createAlert(
                    userId = currentUserId,
                    childId = child.id,
                    childName = child.name,
                    alertType = AlertType.WEB_BLOCK,
                    severity = if (decision.matchedKeyword != null) AlertSeverity.HIGH else AlertSeverity.MEDIUM,
                    title = "Blocked: ${decision.normalizedTarget}",
                    detail = decision.reason,
                )
            }
        }
        return decision
    }

    // --- Transparent Live Camera, Sound & Flashlight Controls ---

    fun updateLiveSession(
        childId: String,
        active: Boolean,
        videoEnabled: Boolean,
        audioEnabled: Boolean,
        cameraFacing: CameraFacing,
        flashlightOn: Boolean,
    ) {
        viewModelScope.launch {
            val res = repository.updateLiveSessionControls(
                userId = currentUserId,
                childId = childId,
                active = active,
                videoEnabled = videoEnabled,
                audioEnabled = audioEnabled,
                cameraFacing = cameraFacing,
                flashlightOn = flashlightOn,
            )
            if (res.isFailure) {
                postMessage(res.exceptionOrNull()?.localizedMessage ?: "Failed to update live session")
            }
        }
    }

    fun publishChildMediaChunk(
        childId: String,
        streaming: Boolean,
        status: LiveStreamStatus,
        frameBase64: String? = null,
        frameSeq: Long? = null,
        audioBase64: String? = null,
        audioSeq: Long? = null,
        audioLevel: Double? = null,
    ) {
        viewModelScope.launch {
            repository.publishChildLiveChunk(
                userId = currentUserId,
                childId = childId,
                streaming = streaming,
                status = status,
                frameBase64 = frameBase64,
                frameSeq = frameSeq,
                audioBase64 = audioBase64,
                audioSeq = audioSeq,
                audioLevel = audioLevel,
            )
        }
    }

    fun stopLiveSessionByChild(childId: String) {
        viewModelScope.launch {
            val res = repository.stopLiveSessionByChild(currentUserId, childId)
            if (res.isSuccess) postMessage("Live check-in ended")
        }
    }

    companion object {
        private const val TAG = "FamilyVM"
        private const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
