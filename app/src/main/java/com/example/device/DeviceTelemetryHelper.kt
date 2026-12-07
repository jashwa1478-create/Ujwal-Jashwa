package com.example.device

import android.Manifest
import android.annotation.SuppressLint
import android.app.AppOpsManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.BatteryManager
import android.os.Build
import android.os.Process
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.example.data.model.AppCategory
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.tasks.await
import java.util.Calendar

data class BatterySnapshot(
    val levelPercent: Int,
    val charging: Boolean,
)

data class AppUsageSnapshot(
    val packageName: String,
    val appName: String,
    val category: AppCategory,
    val usedMinutesToday: Int,
)

data class LocationSnapshot(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Double,
)

object DeviceTelemetryHelper {

    fun getDeviceModel(): String {
        val manufacturer = Build.MANUFACTURER.orEmpty().trim()
        val model = Build.MODEL.orEmpty().trim()
        val raw = if (model.startsWith(manufacturer, ignoreCase = true)) model else "$manufacturer $model"
        return raw.trim().replaceFirstChar { it.uppercaseChar() }.ifBlank { "Android Device" }.take(80)
    }

    fun readBatterySnapshot(context: Context): BatterySnapshot {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val pct = if (level >= 0 && scale > 0) ((level * 100) / scale).coerceIn(0, 100) else 100
        val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        return BatterySnapshot(levelPercent = pct, charging = charging)
    }

    fun hasLocationPermission(context: Context): Boolean {
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    fun hasUsageStatsPermission(context: Context): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return false
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun openUsageAccessSettings(context: Context) {
        val intent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun readTodayAppUsage(context: Context): List<AppUsageSnapshot> {
        if (!hasUsageStatsPermission(context)) return emptyList()
        val usageStatsManager = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
            ?: return emptyList()
        val cal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val startTime = cal.timeInMillis
        val endTime = System.currentTimeMillis()
        val stats = usageStatsManager.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, startTime, endTime)
            .orEmpty()

        val pm = context.packageManager
        return stats
            .groupBy { it.packageName }
            .mapNotNull { (pkg, entries) ->
                if (pkg.isNullOrBlank() || pkg == context.packageName) return@mapNotNull null
                val totalMs = entries.sumOf { it.totalTimeInForeground }
                val mins = (totalMs / 60_000L).toInt().coerceIn(0, 1440)
                if (mins <= 0) return@mapNotNull null
                val label = runCatching {
                    val info = pm.getApplicationInfo(pkg, 0)
                    pm.getApplicationLabel(info).toString()
                }.getOrElse { pkg.substringAfterLast('.').replaceFirstChar { c -> c.uppercaseChar() } }
                AppUsageSnapshot(
                    packageName = pkg.take(140),
                    appName = label.take(80),
                    category = inferCategory(pkg),
                    usedMinutesToday = mins
                )
            }
            .sortedByDescending { it.usedMinutesToday }
            .take(15)
    }

    @SuppressLint("MissingPermission")
    suspend fun fetchCurrentLocation(context: Context): LocationSnapshot? {
        if (!hasLocationPermission(context)) return null
        val client = LocationServices.getFusedLocationProviderClient(context)
        return runCatching {
            val tokenSource = CancellationTokenSource()
            val fresh = client.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, tokenSource.token).await()
            val location = fresh ?: client.lastLocation.await()
            location?.let {
                LocationSnapshot(
                    latitude = it.latitude.coerceIn(-90.0, 90.0),
                    longitude = it.longitude.coerceIn(-180.0, 180.0),
                    accuracyMeters = it.accuracy.toDouble().coerceIn(0.0, 10000.0)
                )
            }
        }.getOrNull()
    }

    private fun inferCategory(packageName: String): AppCategory {
        val lower = packageName.lowercase()
        return when {
            lower.contains("youtube") || lower.contains("netflix") || lower.contains("twitch") || lower.contains("video") -> AppCategory.VIDEO
            lower.contains("instagram") || lower.contains("tiktok") || lower.contains("snapchat") || lower.contains("facebook") || lower.contains("twitter") || lower.contains("reddit") -> AppCategory.SOCIAL
            lower.contains("game") || lower.contains("roblox") || lower.contains("minecraft") || lower.contains("supercell") -> AppCategory.GAMES
            lower.contains("whatsapp") || lower.contains("messaging") || lower.contains("telegram") || lower.contains("discord") -> AppCategory.COMMUNICATION
            lower.contains("chrome") || lower.contains("browser") || lower.contains("firefox") -> AppCategory.BROWSER
            lower.contains("duolingo") || lower.contains("khan") || lower.contains("classroom") || lower.contains("books") -> AppCategory.EDUCATION
            else -> AppCategory.OTHER
        }
    }
}
