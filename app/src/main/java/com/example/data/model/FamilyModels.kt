package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import java.util.Calendar
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

enum class DeviceRole(val storedValue: String) {
    UNSET("UNSET"),
    PARENT("PARENT"),
    CHILD("CHILD");

    companion object {
        fun fromRaw(raw: String?): DeviceRole =
            entries.firstOrNull { it.storedValue == raw } ?: UNSET
    }
}

enum class AppCategory(val label: String) {
    SOCIAL("Social"),
    GAMES("Games"),
    VIDEO("Video"),
    EDUCATION("Education"),
    COMMUNICATION("Messaging"),
    BROWSER("Browser"),
    OTHER("Other");

    companion object {
        fun fromRaw(raw: String?): AppCategory =
            entries.firstOrNull { it.name == raw } ?: OTHER
    }
}

enum class WebCategory(val id: String, val label: String, val sampleDomains: List<String>) {
    ADULT("ADULT", "Adult & Explicit", listOf("explicit-site.example", "adult-content.example")),
    GAMBLING("GAMBLING", "Gambling & Betting", listOf("bet365.com", "draftkings.com", "pokerstars.com", "casino")),
    SOCIAL("SOCIAL", "Social Media", listOf("tiktok.com", "instagram.com", "snapchat.com", "facebook.com", "x.com", "twitter.com", "reddit.com")),
    STREAMING("STREAMING", "Video Streaming", listOf("youtube.com", "twitch.tv", "netflix.com", "hulu.com")),
    GAMING("GAMING", "Online Gaming", listOf("roblox.com", "poki.com", "crazygames.com", "steampowered.com", "epicgames.com")),
    SHOPPING("SHOPPING", "Online Shopping", listOf("amazon.com", "ebay.com", "temu.com", "shein.com"));

    companion object {
        fun fromId(id: String): WebCategory? = entries.firstOrNull { it.id == id }
    }
}

enum class AlertType(val label: String) {
    SOS("SOS Alert"),
    GEOFENCE("Safe Zone"),
    SCREEN_TIME("Screen Time"),
    WEB_BLOCK("Web Filter"),
    APP_BLOCK("App Rule"),
    TIME_REQUEST("Time Request"),
    CHECK_IN("Check-In");

    companion object {
        fun fromRaw(raw: String?): AlertType =
            entries.firstOrNull { it.name == raw } ?: CHECK_IN
    }
}

enum class AlertSeverity {
    HIGH,
    MEDIUM,
    INFO;

    companion object {
        fun fromRaw(raw: String?): AlertSeverity =
            entries.firstOrNull { it.name == raw } ?: INFO
    }
}

enum class TimeRequestStatus {
    NONE,
    PENDING,
    APPROVED,
    DENIED;

    companion object {
        fun fromRaw(raw: String?): TimeRequestStatus =
            entries.firstOrNull { it.name == raw } ?: NONE
    }
}

enum class ZoneStatus(val label: String) {
    INSIDE_SAFE_ZONE("Inside Safe Zone"),
    OUTSIDE_SAFE_ZONE("Outside Safe Zone"),
    CHECK_IN("Safe Check-In"),
    SOS("SOS Location");

    companion object {
        fun fromRaw(raw: String?): ZoneStatus =
            entries.firstOrNull { it.name == raw } ?: CHECK_IN
    }
}

@Keep
@IgnoreExtraProperties
data class FamilyProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val parentPin: String = "1234",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class ChildDevice(
    @DocumentId val id: String = "",
    val name: String = "",
    val avatarColor: String = "TEAL",
    val deviceModel: String = "Android Device",
    val pairingCode: String = "",
    val deviceLocked: Boolean = false,
    val lockMessage: String = "Time to take a screen break!",
    val dailyLimitMinutes: Int = 120,
    val usedMinutesToday: Int = 0,
    val bonusMinutesToday: Int = 0,
    val batteryLevel: Int = 100,
    val charging: Boolean = false,
    val safeSearchEnabled: Boolean = true,
    val blockedCategories: List<String> = listOf("ADULT", "GAMBLING"),
    val blockedDomains: List<String> = emptyList(),
    val allowedDomains: List<String> = listOf("khanacademy.org", "wikipedia.org"),
    val flaggedKeywords: List<String> = listOf("proxy", "unblock", "bypass"),
    val lastLatitude: Double? = null,
    val lastLongitude: Double? = null,
    val lastLocationLabel: String? = null,
    val lastAccuracyMeters: Double? = null,
    @ServerTimestamp val lastSeenAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val totalAllowedMinutesToday: Int
        get() = dailyLimitMinutes + bonusMinutesToday

    val remainingMinutesToday: Int
        get() = (totalAllowedMinutesToday - usedMinutesToday).coerceAtLeast(0)

    val usageProgress: Float
        get() = if (totalAllowedMinutesToday <= 0) 1f
        else (usedMinutesToday.toFloat() / totalAllowedMinutesToday.toFloat()).coerceIn(0f, 1f)
}

@Keep
@IgnoreExtraProperties
data class AppRule(
    @DocumentId val id: String = "",
    val appName: String = "",
    val packageName: String = "",
    val category: String = AppCategory.OTHER.name,
    val blocked: Boolean = false,
    val dailyLimitMinutes: Int = 0,
    val usedMinutesToday: Int = 0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val parsedCategory: AppCategory
        get() = AppCategory.fromRaw(category)

    val overLimit: Boolean
        get() = dailyLimitMinutes > 0 && usedMinutesToday >= dailyLimitMinutes
}

@Keep
@IgnoreExtraProperties
data class DowntimeSchedule(
    @DocumentId val id: String = "",
    val title: String = "",
    val startHour: Int = 21,
    val startMinute: Int = 0,
    val endHour: Int = 7,
    val endMinute: Int = 0,
    val daysMask: List<Int> = listOf(1, 2, 3, 4, 5, 6, 7),
    val enabled: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    fun formattedRange(): String =
        "%02d:%02d – %02d:%02d".format(startHour, startMinute, endHour, endMinute)

    fun formattedDays(): String {
        val sorted = daysMask.distinct().sorted()
        return when {
            sorted.size == 7 -> "Every day"
            sorted == listOf(1, 2, 3, 4, 5) -> "Mon – Fri"
            sorted == listOf(6, 7) -> "Weekends"
            else -> sorted.joinToString(", ") { dayNumberToShort(it) }
        }
    }

    fun isActiveNow(calendar: Calendar = Calendar.getInstance()): Boolean {
        if (!enabled) return false
        val calDay = calendar.get(Calendar.DAY_OF_WEEK)
        // Map Calendar.MONDAY(2)..SUNDAY(1) -> ISO 1..7
        val isoDay = if (calDay == Calendar.SUNDAY) 7 else calDay - 1
        if (isoDay !in daysMask) return false

        val nowMins = calendar.get(Calendar.HOUR_OF_DAY) * 60 + calendar.get(Calendar.MINUTE)
        val startMins = startHour * 60 + startMinute
        val endMins = endHour * 60 + endMinute
        return if (startMins <= endMins) {
            nowMins in startMins until endMins
        } else {
            // Overnight range (e.g., 21:00 to 07:00)
            nowMins >= startMins || nowMins < endMins
        }
    }

    companion object {
        fun dayNumberToShort(day: Int): String = when (day) {
            1 -> "Mon"
            2 -> "Tue"
            3 -> "Wed"
            4 -> "Thu"
            5 -> "Fri"
            6 -> "Sat"
            7 -> "Sun"
            else -> ""
        }
    }
}

@Keep
@IgnoreExtraProperties
data class GeofenceZone(
    @DocumentId val id: String = "",
    val name: String = "",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val radiusMeters: Int = 250,
    val enabled: Boolean = true,
    val alertOnEnter: Boolean = true,
    val alertOnExit: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class LocationLog(
    @DocumentId val id: String = "",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val accuracyMeters: Double = 0.0,
    val label: String = "",
    val zoneStatus: String = ZoneStatus.CHECK_IN.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
) {
    val parsedZoneStatus: ZoneStatus
        get() = ZoneStatus.fromRaw(zoneStatus)
}

@Keep
@IgnoreExtraProperties
data class SafetyAlert(
    @DocumentId val id: String = "",
    val childId: String = "",
    val childName: String = "",
    val alertType: String = AlertType.CHECK_IN.name,
    val severity: String = AlertSeverity.INFO.name,
    val title: String = "",
    val detail: String = "",
    val resolved: Boolean = false,
    val requestMinutes: Int = 0,
    val requestStatus: String = TimeRequestStatus.NONE.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val parsedType: AlertType get() = AlertType.fromRaw(alertType)
    val parsedSeverity: AlertSeverity get() = AlertSeverity.fromRaw(severity)
    val parsedRequestStatus: TimeRequestStatus get() = TimeRequestStatus.fromRaw(requestStatus)
}

enum class CameraFacing(val label: String) {
    BACK("Back Camera"),
    FRONT("Front Camera");

    companion object {
        fun fromRaw(raw: String?): CameraFacing =
            entries.firstOrNull { it.name == raw } ?: BACK
    }
}

enum class LiveStreamStatus(val label: String) {
    IDLE("Idle"),
    CONNECTING("Waiting for child device…"),
    LIVE("Live"),
    PERMISSION_REQUIRED("Camera/Mic permission needed on child device"),
    STOPPED_BY_CHILD("Ended on child device");

    companion object {
        fun fromRaw(raw: String?): LiveStreamStatus =
            entries.firstOrNull { it.name == raw } ?: IDLE
    }
}

@Keep
@IgnoreExtraProperties
data class LiveMonitorSession(
    @DocumentId val id: String = "",
    val active: Boolean = false,
    val videoEnabled: Boolean = true,
    val audioEnabled: Boolean = true,
    val cameraFacing: String = CameraFacing.BACK.name,
    val flashlightOn: Boolean = false,
    val childStreaming: Boolean = false,
    val streamStatus: String = LiveStreamStatus.IDLE.name,
    val frameBase64: String = "",
    val frameSeq: Long = 0L,
    val audioBase64: String = "",
    val audioSeq: Long = 0L,
    val audioLevel: Double = 0.0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val parsedCameraFacing: CameraFacing get() = CameraFacing.fromRaw(cameraFacing)
    val parsedStreamStatus: LiveStreamStatus get() = LiveStreamStatus.fromRaw(streamStatus)
}

data class WebFilterDecision(
    val allowed: Boolean,
    val normalizedTarget: String,
    val reason: String,
    val matchedKeyword: String? = null,
)

object FamilySafetyEngine {
    private const val EARTH_RADIUS_METERS = 6371000.0
    private val PAIRING_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"

    fun generatePairingCode(): String =
        (1..6).map { PAIRING_CHARS.random() }.joinToString("")

    fun distanceMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val a = sin(dLat / 2).pow(2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return EARTH_RADIUS_METERS * c
    }

    fun evaluateGeofences(
        lat: Double,
        lng: Double,
        zones: List<GeofenceZone>,
    ): Pair<ZoneStatus, String> {
        val activeZones = zones.filter { it.enabled }
        if (activeZones.isEmpty()) {
            return ZoneStatus.CHECK_IN to "Location updated"
        }
        val insideZone = activeZones.firstOrNull { zone ->
            distanceMeters(lat, lng, zone.latitude, zone.longitude) <= zone.radiusMeters
        }
        return if (insideZone != null) {
            ZoneStatus.INSIDE_SAFE_ZONE to "Inside ${insideZone.name}"
        } else {
            val nearest = activeZones.minByOrNull { distanceMeters(lat, lng, it.latitude, it.longitude) }
            val distM = nearest?.let { distanceMeters(lat, lng, it.latitude, it.longitude).toInt() } ?: 0
            val label = if (nearest != null) "Outside ${nearest.name} (${formatDistance(distM)} away)" else "Outside safe zones"
            ZoneStatus.OUTSIDE_SAFE_ZONE to label
        }
    }

    fun formatDistance(meters: Int): String =
        if (meters >= 1000) "%.1f km".format(meters / 1000.0) else "$meters m"

    fun evaluateWebTarget(rawInput: String, child: ChildDevice): WebFilterDecision {
        val trimmed = rawInput.trim().lowercase()
        val host = trimmed
            .removePrefix("https://")
            .removePrefix("http://")
            .removePrefix("www.")
            .substringBefore("/")
            .substringBefore("?")

        // 1. Always-allowed list takes precedence
        val matchedAllowed = child.allowedDomains.firstOrNull { domain ->
            val clean = domain.trim().lowercase().removePrefix("www.")
            clean.isNotEmpty() && (host == clean || host.endsWith(".$clean"))
        }
        if (matchedAllowed != null) {
            return WebFilterDecision(
                allowed = true,
                normalizedTarget = host.ifBlank { trimmed },
                reason = "Allowed by parent allowlist ($matchedAllowed)"
            )
        }

        // 2. Flagged keywords check
        val matchedKeyword = child.flaggedKeywords.firstOrNull { kw ->
            val clean = kw.trim().lowercase()
            clean.isNotEmpty() && trimmed.contains(clean)
        }
        if (matchedKeyword != null) {
            return WebFilterDecision(
                allowed = false,
                normalizedTarget = host.ifBlank { trimmed },
                reason = "Blocked by keyword monitor: \"$matchedKeyword\"",
                matchedKeyword = matchedKeyword
            )
        }

        // 3. Custom blocked domains
        val matchedBlockedDomain = child.blockedDomains.firstOrNull { domain ->
            val clean = domain.trim().lowercase().removePrefix("www.")
            clean.isNotEmpty() && (host == clean || host.endsWith(".$clean") || trimmed.contains(clean))
        }
        if (matchedBlockedDomain != null) {
            return WebFilterDecision(
                allowed = false,
                normalizedTarget = host.ifBlank { trimmed },
                reason = "Domain blocked by parent ($matchedBlockedDomain)"
            )
        }

        // 4. Category filter
        for (catId in child.blockedCategories) {
            val category = WebCategory.fromId(catId) ?: continue
            val hit = category.sampleDomains.firstOrNull { pattern ->
                host == pattern || host.endsWith(".$pattern") || trimmed.contains(pattern)
            }
            if (hit != null) {
                return WebFilterDecision(
                    allowed = false,
                    normalizedTarget = host.ifBlank { trimmed },
                    reason = "Blocked category: ${category.label}"
                )
            }
        }

        return WebFilterDecision(
            allowed = true,
            normalizedTarget = host.ifBlank { trimmed },
            reason = if (child.safeSearchEnabled) "Allowed with SafeSearch active" else "Allowed"
        )
    }
}
