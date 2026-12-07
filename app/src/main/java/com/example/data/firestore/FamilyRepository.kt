package com.example.data.firestore

import android.content.Context
import com.example.R
import com.example.data.model.AlertSeverity
import com.example.data.model.AlertType
import com.example.data.model.AppCategory
import com.example.data.model.AppRule
import com.example.data.model.CameraFacing
import com.example.data.model.ChildDevice
import com.example.data.model.DowntimeSchedule
import com.example.data.model.FamilyProfile
import com.example.data.model.FamilySafetyEngine
import com.example.data.model.GeofenceZone
import com.example.data.model.LiveMonitorSession
import com.example.data.model.LiveStreamStatus
import com.example.data.model.LocationLog
import com.example.data.model.SafetyAlert
import com.example.data.model.TimeRequestStatus
import com.example.data.model.ZoneStatus
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class FamilyRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(expectedUserId: String): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
        check(uid == expectedUserId) { "Signed-in user changed; refusing cross-user operation." }
        return uid
    }

    private fun userDoc(uid: String) = db.collection("users").document(uid)
    private fun childrenCol(uid: String) = userDoc(uid).collection("children")
    private fun childDoc(uid: String, childId: String) = childrenCol(uid).document(childId)
    private fun alertsCol(uid: String) = userDoc(uid).collection("alerts")

    private fun <T> Flow<T>.logFirestoreErrors(
        uid: String,
        operationType: OperationType,
        path: String,
    ): Flow<T> = catch { error ->
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, operationType, path)
        }
        throw error
    }

    // --- Profile ---

    fun observeProfile(userId: String): Flow<FamilyProfile?> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid"
        emitAll(
            userDoc(uid).snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(FamilyProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
                .logFirestoreErrors(uid, OperationType.GET, path)
        )
    }

    suspend fun ensureProfileExists(userId: String, displayName: String): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId(userId)
            val docRef = userDoc(uid)
            val snap = docRef.get().await()
            if (!snap.exists()) {
                val safeName = displayName.trim().ifBlank { "Parent" }.take(80)
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "displayName" to safeName,
                        "parentPin" to "1234",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateParentPin(userId: String, newPin: String): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId(userId)
            require(newPin.matches(Regex("^[0-9]{4,6}$"))) { "PIN must be 4 to 6 digits." }
            userDoc(uid).update(
                mapOf(
                    "parentPin" to newPin,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- Children ---

    fun observeChildren(userId: String): Flow<List<ChildDevice>> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid/children"
        emitAll(
            childrenCol(uid).snapshots()
                .map { snapshot ->
                    snapshot.toObjects(ChildDevice::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.name.lowercase() }
                }
                .logFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    suspend fun createChildDevice(
        userId: String,
        name: String,
        deviceModel: String,
        dailyLimitMinutes: Int,
        avatarColor: String,
    ): Result<String> {
        var path = "users/$userId/children"
        return try {
            val uid = requireUserId(userId)
            val safeName = name.trim().take(50)
            require(safeName.isNotEmpty()) { "Child name is required." }
            val safeModel = deviceModel.trim().ifBlank { "Android Device" }.take(80)
            val safeLimit = dailyLimitMinutes.coerceIn(15, 720)
            val safeColor = avatarColor.trim().ifBlank { "TEAL" }.take(20)
            val code = FamilySafetyEngine.generatePairingCode()

            val docRef = childrenCol(uid).document()
            path = docRef.path
            docRef.set(
                mapOf(
                    "name" to safeName,
                    "avatarColor" to safeColor,
                    "deviceModel" to safeModel,
                    "pairingCode" to code,
                    "deviceLocked" to false,
                    "lockMessage" to "Time to take a healthy screen break!",
                    "dailyLimitMinutes" to safeLimit,
                    "usedMinutesToday" to 0,
                    "bonusMinutesToday" to 0,
                    "batteryLevel" to 100,
                    "charging" to false,
                    "safeSearchEnabled" to true,
                    "blockedCategories" to listOf("ADULT", "GAMBLING"),
                    "blockedDomains" to emptyList<String>(),
                    "allowedDomains" to listOf("khanacademy.org", "wikipedia.org"),
                    "flaggedKeywords" to listOf("proxy", "unblock", "bypass"),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()

            // Create a default Bedtime Downtime schedule (21:00 - 07:00)
            val schedRef = docRef.collection("schedules").document()
            schedRef.set(
                mapOf(
                    "title" to "Bedtime Quiet Hours",
                    "startHour" to 21,
                    "startMinute" to 0,
                    "endHour" to 7,
                    "endMinute" to 0,
                    "daysMask" to listOf(1, 2, 3, 4, 5, 6, 7),
                    "enabled" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()

            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteChildDevice(userId: String, childId: String): Result<Unit> {
        val path = "users/$userId/children/$childId"
        return try {
            val uid = requireUserId(userId)
            require(childId.isNotBlank())
            childDoc(uid, childId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun updateChildLock(
        userId: String,
        childId: String,
        locked: Boolean,
        lockMessage: String? = null,
    ): Result<Unit> {
        val path = "users/$userId/children/$childId"
        return try {
            val uid = requireUserId(userId)
            val updates = mutableMapOf<String, Any>(
                "deviceLocked" to locked,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (lockMessage != null) {
                updates["lockMessage"] = lockMessage.trim().take(160)
            }
            childDoc(uid, childId).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateChildDailyLimit(
        userId: String,
        childId: String,
        dailyLimitMinutes: Int,
    ): Result<Unit> {
        val path = "users/$userId/children/$childId"
        return try {
            val uid = requireUserId(userId)
            childDoc(uid, childId).update(
                mapOf(
                    "dailyLimitMinutes" to dailyLimitMinutes.coerceIn(15, 720),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun grantBonusMinutes(
        userId: String,
        childId: String,
        currentBonus: Int,
        addMinutes: Int,
    ): Result<Unit> {
        val path = "users/$userId/children/$childId"
        return try {
            val uid = requireUserId(userId)
            val updatedBonus = (currentBonus + addMinutes).coerceIn(0, 240)
            childDoc(uid, childId).update(
                mapOf(
                    "bonusMinutesToday" to updatedBonus,
                    "deviceLocked" to false,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateWebFilter(
        userId: String,
        childId: String,
        safeSearchEnabled: Boolean,
        blockedCategories: List<String>,
        blockedDomains: List<String>,
        allowedDomains: List<String>,
        flaggedKeywords: List<String>,
    ): Result<Unit> {
        val path = "users/$userId/children/$childId"
        return try {
            val uid = requireUserId(userId)
            childDoc(uid, childId).update(
                mapOf(
                    "safeSearchEnabled" to safeSearchEnabled,
                    "blockedCategories" to blockedCategories.distinct().take(12),
                    "blockedDomains" to blockedDomains.map { it.trim().lowercase() }.filter { it.isNotEmpty() }.distinct().take(50),
                    "allowedDomains" to allowedDomains.map { it.trim().lowercase() }.filter { it.isNotEmpty() }.distinct().take(50),
                    "flaggedKeywords" to flaggedKeywords.map { it.trim().lowercase() }.filter { it.isNotEmpty() }.distinct().take(30),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun reportChildTelemetry(
        userId: String,
        childId: String,
        deviceModel: String,
        batteryLevel: Int,
        charging: Boolean,
        usedMinutesToday: Int?,
        latitude: Double?,
        longitude: Double?,
        accuracyMeters: Double?,
        locationLabel: String?,
    ): Result<Unit> {
        val path = "users/$userId/children/$childId"
        return try {
            val uid = requireUserId(userId)
            val raw = mutableMapOf<String, Any?>(
                "deviceModel" to deviceModel.trim().ifBlank { "Android Device" }.take(80),
                "batteryLevel" to batteryLevel.coerceIn(0, 100),
                "charging" to charging,
                "usedMinutesToday" to usedMinutesToday?.coerceIn(0, 1440),
                "lastLatitude" to latitude?.coerceIn(-90.0, 90.0),
                "lastLongitude" to longitude?.coerceIn(-180.0, 180.0),
                "lastAccuracyMeters" to accuracyMeters?.coerceIn(0.0, 10000.0),
                "lastLocationLabel" to locationLabel?.trim()?.take(120),
                "lastSeenAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            val payload = raw.filterValues { it != null } as Map<String, Any>
            childDoc(uid, childId).update(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- App Rules ---

    fun observeAppRules(userId: String, childId: String): Flow<List<AppRule>> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid/children/$childId/appRules"
        emitAll(
            childDoc(uid, childId).collection("appRules").snapshots()
                .map { snapshot ->
                    snapshot.toObjects(AppRule::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.usedMinutesToday }
                }
                .logFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    suspend fun upsertAppRule(
        userId: String,
        childId: String,
        existingRuleId: String?,
        appName: String,
        packageName: String,
        category: AppCategory,
        blocked: Boolean,
        dailyLimitMinutes: Int,
        usedMinutesToday: Int = 0,
    ): Result<Unit> {
        var path = "users/$userId/children/$childId/appRules"
        return try {
            val uid = requireUserId(userId)
            val safeAppName = appName.trim().take(80)
            val safePkg = packageName.trim().take(140)
            require(safeAppName.isNotEmpty() && safePkg.isNotEmpty()) { "App name and package are required." }

            val col = childDoc(uid, childId).collection("appRules")
            if (existingRuleId.isNullOrBlank()) {
                val docRef = col.document()
                path = docRef.path
                docRef.set(
                    mapOf(
                        "appName" to safeAppName,
                        "packageName" to safePkg,
                        "category" to category.name,
                        "blocked" to blocked,
                        "dailyLimitMinutes" to dailyLimitMinutes.coerceIn(0, 720),
                        "usedMinutesToday" to usedMinutesToday.coerceIn(0, 1440),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            } else {
                val docRef = col.document(existingRuleId)
                path = docRef.path
                docRef.update(
                    mapOf(
                        "appName" to safeAppName,
                        "category" to category.name,
                        "blocked" to blocked,
                        "dailyLimitMinutes" to dailyLimitMinutes.coerceIn(0, 720),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateAppRuleUsage(
        userId: String,
        childId: String,
        ruleId: String,
        usedMinutesToday: Int,
    ): Result<Unit> {
        val path = "users/$userId/children/$childId/appRules/$ruleId"
        return try {
            val uid = requireUserId(userId)
            childDoc(uid, childId).collection("appRules").document(ruleId).update(
                mapOf(
                    "usedMinutesToday" to usedMinutesToday.coerceIn(0, 1440),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteAppRule(userId: String, childId: String, ruleId: String): Result<Unit> {
        val path = "users/$userId/children/$childId/appRules/$ruleId"
        return try {
            val uid = requireUserId(userId)
            childDoc(uid, childId).collection("appRules").document(ruleId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Downtime Schedules ---

    fun observeSchedules(userId: String, childId: String): Flow<List<DowntimeSchedule>> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid/children/$childId/schedules"
        emitAll(
            childDoc(uid, childId).collection("schedules").snapshots()
                .map { snapshot ->
                    snapshot.toObjects(DowntimeSchedule::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.startHour * 60 + it.startMinute }
                }
                .logFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    suspend fun addSchedule(
        userId: String,
        childId: String,
        title: String,
        startHour: Int,
        startMinute: Int,
        endHour: Int,
        endMinute: Int,
        daysMask: List<Int>,
    ): Result<Unit> {
        var path = "users/$userId/children/$childId/schedules"
        return try {
            val uid = requireUserId(userId)
            val safeTitle = title.trim().take(60)
            require(safeTitle.isNotEmpty()) { "Schedule title is required." }
            val safeDays = daysMask.filter { it in 1..7 }.distinct().sorted().ifEmpty { listOf(1, 2, 3, 4, 5, 6, 7) }
            val docRef = childDoc(uid, childId).collection("schedules").document()
            path = docRef.path
            docRef.set(
                mapOf(
                    "title" to safeTitle,
                    "startHour" to startHour.coerceIn(0, 23),
                    "startMinute" to startMinute.coerceIn(0, 59),
                    "endHour" to endHour.coerceIn(0, 23),
                    "endMinute" to endMinute.coerceIn(0, 59),
                    "daysMask" to safeDays,
                    "enabled" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleSchedule(
        userId: String,
        childId: String,
        scheduleId: String,
        enabled: Boolean,
    ): Result<Unit> {
        val path = "users/$userId/children/$childId/schedules/$scheduleId"
        return try {
            val uid = requireUserId(userId)
            childDoc(uid, childId).collection("schedules").document(scheduleId).update(
                mapOf(
                    "enabled" to enabled,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteSchedule(userId: String, childId: String, scheduleId: String): Result<Unit> {
        val path = "users/$userId/children/$childId/schedules/$scheduleId"
        return try {
            val uid = requireUserId(userId)
            childDoc(uid, childId).collection("schedules").document(scheduleId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Geofence Safe Zones & Location Logs ---

    fun observeGeofences(userId: String, childId: String): Flow<List<GeofenceZone>> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid/children/$childId/geofences"
        emitAll(
            childDoc(uid, childId).collection("geofences").snapshots()
                .map { snapshot ->
                    snapshot.toObjects(GeofenceZone::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedBy { it.name.lowercase() }
                }
                .logFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    suspend fun addGeofence(
        userId: String,
        childId: String,
        name: String,
        latitude: Double,
        longitude: Double,
        radiusMeters: Int,
        alertOnEnter: Boolean = true,
        alertOnExit: Boolean = true,
    ): Result<Unit> {
        var path = "users/$userId/children/$childId/geofences"
        return try {
            val uid = requireUserId(userId)
            val safeName = name.trim().take(60)
            require(safeName.isNotEmpty()) { "Zone name is required." }
            val docRef = childDoc(uid, childId).collection("geofences").document()
            path = docRef.path
            docRef.set(
                mapOf(
                    "name" to safeName,
                    "latitude" to latitude.coerceIn(-90.0, 90.0),
                    "longitude" to longitude.coerceIn(-180.0, 180.0),
                    "radiusMeters" to radiusMeters.coerceIn(50, 5000),
                    "enabled" to true,
                    "alertOnEnter" to alertOnEnter,
                    "alertOnExit" to alertOnExit,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleGeofence(
        userId: String,
        childId: String,
        zoneId: String,
        enabled: Boolean,
    ): Result<Unit> {
        val path = "users/$userId/children/$childId/geofences/$zoneId"
        return try {
            val uid = requireUserId(userId)
            childDoc(uid, childId).collection("geofences").document(zoneId).update(
                mapOf(
                    "enabled" to enabled,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteGeofence(userId: String, childId: String, zoneId: String): Result<Unit> {
        val path = "users/$userId/children/$childId/geofences/$zoneId"
        return try {
            val uid = requireUserId(userId)
            childDoc(uid, childId).collection("geofences").document(zoneId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    fun observeLocationLogs(userId: String, childId: String): Flow<List<LocationLog>> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid/children/$childId/locationLogs"
        emitAll(
            childDoc(uid, childId).collection("locationLogs")
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(20)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(LocationLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .logFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    suspend fun addLocationLog(
        userId: String,
        childId: String,
        latitude: Double,
        longitude: Double,
        accuracyMeters: Double,
        label: String,
        zoneStatus: ZoneStatus,
    ): Result<Unit> {
        var path = "users/$userId/children/$childId/locationLogs"
        return try {
            val uid = requireUserId(userId)
            val docRef = childDoc(uid, childId).collection("locationLogs").document()
            path = docRef.path
            docRef.set(
                mapOf(
                    "latitude" to latitude.coerceIn(-90.0, 90.0),
                    "longitude" to longitude.coerceIn(-180.0, 180.0),
                    "accuracyMeters" to accuracyMeters.coerceIn(0.0, 10000.0),
                    "label" to label.trim().take(120),
                    "zoneStatus" to zoneStatus.name,
                    "createdAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    // --- Safety Alerts & Time Requests ---

    fun observeAlerts(userId: String): Flow<List<SafetyAlert>> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid/alerts"
        emitAll(
            alertsCol(uid)
                .orderBy("createdAt", Query.Direction.DESCENDING)
                .limit(50)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(SafetyAlert::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .logFirestoreErrors(uid, OperationType.LIST, path)
        )
    }

    suspend fun createAlert(
        userId: String,
        childId: String,
        childName: String,
        alertType: AlertType,
        severity: AlertSeverity,
        title: String,
        detail: String,
        requestMinutes: Int = 0,
        requestStatus: TimeRequestStatus = TimeRequestStatus.NONE,
    ): Result<Unit> {
        var path = "users/$userId/alerts"
        return try {
            val uid = requireUserId(userId)
            val docRef = alertsCol(uid).document()
            path = docRef.path
            docRef.set(
                mapOf(
                    "childId" to childId,
                    "childName" to childName.trim().ifBlank { "Child" }.take(50),
                    "alertType" to alertType.name,
                    "severity" to severity.name,
                    "title" to title.trim().ifBlank { alertType.label }.take(100),
                    "detail" to detail.trim().take(300),
                    "resolved" to false,
                    "requestMinutes" to requestMinutes.coerceIn(0, 120),
                    "requestStatus" to requestStatus.name,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun resolveAlert(userId: String, alertId: String, resolved: Boolean = true): Result<Unit> {
        val path = "users/$userId/alerts/$alertId"
        return try {
            val uid = requireUserId(userId)
            alertsCol(uid).document(alertId).update(
                mapOf(
                    "resolved" to resolved,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun decideTimeRequest(
        userId: String,
        alert: SafetyAlert,
        approved: Boolean,
        currentChildBonus: Int,
    ): Result<Unit> {
        val path = "users/$userId/alerts/${alert.id}"
        return try {
            val uid = requireUserId(userId)
            val newStatus = if (approved) TimeRequestStatus.APPROVED else TimeRequestStatus.DENIED
            alertsCol(uid).document(alert.id).update(
                mapOf(
                    "requestStatus" to newStatus.name,
                    "resolved" to true,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            if (approved && alert.requestMinutes > 0) {
                grantBonusMinutes(uid, alert.childId, currentChildBonus, alert.requestMinutes)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteAlert(userId: String, alertId: String): Result<Unit> {
        val path = "users/$userId/alerts/$alertId"
        return try {
            val uid = requireUserId(userId)
            alertsCol(uid).document(alertId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Transparent Live Camera & Audio Check-In Sessions ---

    private fun liveSessionDoc(uid: String, childId: String) =
        childDoc(uid, childId).collection("liveSessions").document("current")

    fun observeLiveSession(userId: String, childId: String): Flow<LiveMonitorSession?> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid/children/$childId/liveSessions/current"
        emitAll(
            liveSessionDoc(uid, childId).snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(LiveMonitorSession::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    } else null
                }
                .logFirestoreErrors(uid, OperationType.GET, path)
        )
    }

    suspend fun updateLiveSessionControls(
        userId: String,
        childId: String,
        active: Boolean,
        videoEnabled: Boolean,
        audioEnabled: Boolean,
        cameraFacing: CameraFacing,
        flashlightOn: Boolean,
    ): Result<Unit> {
        val path = "users/$userId/children/$childId/liveSessions/current"
        return try {
            val uid = requireUserId(userId)
            val docRef = liveSessionDoc(uid, childId)
            val safeFlash = if (cameraFacing == CameraFacing.BACK && active && videoEnabled) flashlightOn else false
            val targetStatus = if (active) LiveStreamStatus.CONNECTING.name else LiveStreamStatus.IDLE.name
            val existingSnap = docRef.get().await()
            if (!existingSnap.exists()) {
                docRef.set(
                    mapOf(
                        "active" to active,
                        "videoEnabled" to videoEnabled,
                        "audioEnabled" to audioEnabled,
                        "cameraFacing" to cameraFacing.name,
                        "flashlightOn" to safeFlash,
                        "childStreaming" to false,
                        "streamStatus" to targetStatus,
                        "frameBase64" to "",
                        "frameSeq" to 0L,
                        "audioBase64" to "",
                        "audioSeq" to 0L,
                        "audioLevel" to 0.0,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            } else {
                val currentlyStreaming = existingSnap.getBoolean("childStreaming") == true
                val nextStatus = when {
                    !active -> LiveStreamStatus.IDLE.name
                    currentlyStreaming -> LiveStreamStatus.LIVE.name
                    else -> LiveStreamStatus.CONNECTING.name
                }
                docRef.update(
                    mapOf(
                        "active" to active,
                        "videoEnabled" to videoEnabled,
                        "audioEnabled" to audioEnabled,
                        "cameraFacing" to cameraFacing.name,
                        "flashlightOn" to safeFlash,
                        "streamStatus" to nextStatus,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun publishChildLiveChunk(
        userId: String,
        childId: String,
        streaming: Boolean,
        status: LiveStreamStatus,
        frameBase64: String? = null,
        frameSeq: Long? = null,
        audioBase64: String? = null,
        audioSeq: Long? = null,
        audioLevel: Double? = null,
    ): Result<Unit> {
        val path = "users/$userId/children/$childId/liveSessions/current"
        return try {
            val uid = requireUserId(userId)
            val updates = mutableMapOf<String, Any>(
                "childStreaming" to streaming,
                "streamStatus" to status.name,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (frameBase64 != null && frameBase64.length <= 150_000) {
                updates["frameBase64"] = frameBase64
            }
            if (frameSeq != null && frameSeq >= 0L) {
                updates["frameSeq"] = frameSeq
            }
            if (audioBase64 != null && audioBase64.length <= 80_000) {
                updates["audioBase64"] = audioBase64
            }
            if (audioSeq != null && audioSeq >= 0L) {
                updates["audioSeq"] = audioSeq
            }
            if (audioLevel != null) {
                updates["audioLevel"] = audioLevel.coerceIn(0.0, 1.0)
            }
            liveSessionDoc(uid, childId).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun stopLiveSessionByChild(userId: String, childId: String): Result<Unit> {
        val path = "users/$userId/children/$childId/liveSessions/current"
        return try {
            val uid = requireUserId(userId)
            liveSessionDoc(uid, childId).update(
                mapOf(
                    "active" to false,
                    "childStreaming" to false,
                    "flashlightOn" to false,
                    "streamStatus" to LiveStreamStatus.STOPPED_BY_CHILD.name,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }
}
