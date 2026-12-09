package com.lowlauncher.app.data.usage

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Process
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

data class AppUsageEntry(
    val packageName: String,
    val label: String,
    val minutes: Long
) {
    val formattedDuration: String
        get() = formatMinutes(minutes)
}

data class DailyScreenTime(
    val dateIso: String,
    val totalMinutes: Long,
    val topApps: List<AppUsageEntry> = emptyList()
) {
    val localDate: LocalDate
        get() = LocalDate.parse(dateIso)

    val formattedDuration: String
        get() = formatMinutes(totalMinutes)
}

data class DailyUsageInfo(
    val totalScreenTimeMinutes: Long = 0,
    val hasPermission: Boolean = false,
    val history: List<DailyScreenTime> = emptyList(),
    val historyByDate: Map<String, DailyScreenTime> = emptyMap()
) {
    val formattedDuration: String
        get() {
            if (!hasPermission) return ""
            return "${formatMinutes(totalScreenTimeMinutes)} hoje"
        }
}

fun formatMinutes(totalMinutes: Long): String {
    val safe = totalMinutes.coerceAtLeast(0L)
    val hours = safe / 60
    val mins = safe % 60
    return when {
        hours > 0 && mins > 0 -> "${hours}h ${mins}m"
        hours > 0 -> "${hours}h"
        else -> "${mins}m"
    }
}

class UsageTracker(private val context: Context) {

    private val historyFile: File
        get() = File(context.filesDir, "usage_history.json")

    private val dateFormatter = DateTimeFormatter.ISO_LOCAL_DATE

    fun hasUsagePermission(): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = appOps.checkOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            context.packageName
        )
        return mode == AppOpsManager.MODE_ALLOWED
    }

    suspend fun getUsageSummaryAndHistory(maxCachedDays: Int = 30): DailyUsageInfo = withContext(Dispatchers.IO) {
        if (!hasUsagePermission()) {
            return@withContext DailyUsageInfo(
                totalScreenTimeMinutes = 0,
                hasPermission = false
            )
        }

        val usageStatsManager = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
            ?: return@withContext DailyUsageInfo(0, true)

        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        val todayIso = today.format(dateFormatter)

        // Query detailed events for the last 7 days (including today)
        val queryStartDate = today.minusDays(6)
        val queryStartMs = queryStartDate.atStartOfDay(zone).toInstant().toEpochMilli()
        val nowMs = System.currentTimeMillis()

        val computedByDate = computeDailyUsageFromEvents(
            usageStatsManager = usageStatsManager,
            startMs = queryStartMs,
            endMs = nowMs,
            zone = zone
        )

        // Merge with locally cached history so days older than Android's ~7-day event window are preserved
        val cached = loadCachedHistory().toMutableMap()
        computedByDate.forEach { (dateIso, computedDay) ->
            // Always update today; for past days, update if we got fresh event data (>0) or didn't have a cache entry
            val existing = cached[dateIso]
            if (dateIso == todayIso || existing == null || computedDay.totalMinutes >= existing.totalMinutes) {
                cached[dateIso] = computedDay
            }
        }

        // Ensure today is always present in the map
        if (!cached.containsKey(todayIso)) {
            cached[todayIso] = DailyScreenTime(dateIso = todayIso, totalMinutes = 0L)
        }

        // Trim to last maxCachedDays
        val cutoffDate = today.minusDays((maxCachedDays - 1).toLong())
        val trimmedMap = cached.filterKeys { dateIso ->
            try {
                !LocalDate.parse(dateIso).isBefore(cutoffDate)
            } catch (_: Exception) {
                false
            }
        }

        // Persist updated history (excluding nothing, so offline/reboot retains it)
        saveCachedHistory(trimmedMap)

        // Build continuous list for at least the last 7 days + any older cached days with data
        val displayMap = trimmedMap.toMutableMap()
        for (i in 0..6) {
            val dIso = today.minusDays(i.toLong()).format(dateFormatter)
            if (!displayMap.containsKey(dIso)) {
                displayMap[dIso] = DailyScreenTime(dateIso = dIso, totalMinutes = 0L)
            }
        }

        val sortedHistory = displayMap.values.sortedByDescending { it.dateIso }
        val todayMinutes = displayMap[todayIso]?.totalMinutes ?: 0L

        DailyUsageInfo(
            totalScreenTimeMinutes = todayMinutes,
            hasPermission = true,
            history = sortedHistory,
            historyByDate = displayMap
        )
    }

    private fun computeDailyUsageFromEvents(
        usageStatsManager: UsageStatsManager,
        startMs: Long,
        endMs: Long,
        zone: ZoneId
    ): Map<String, DailyScreenTime> {
        val events = usageStatsManager.queryEvents(startMs, endMs) ?: return emptyMap()
        val selfPackage = context.packageName
        val event = UsageEvents.Event()

        // Active foreground start time per package
        val activeStartByPkg = mutableMapOf<String, Long>()
        // Accumulated duration (ms) per dateIso -> packageName
        val durationByDayAndPkg = mutableMapOf<String, MutableMap<String, Long>>()

        fun recordInterval(pkg: String, fromMs: Long, toMs: Long) {
            if (pkg == selfPackage || toMs <= fromMs) return
            // Ignore implausibly long single sessions (> 12h) caused by missing PAUSE events
            val clampedEnd = minOf(toMs, fromMs + 12L * 60L * 60L * 1000L)
            var cursor = fromMs
            while (cursor < clampedEnd) {
                val cursorDate = Instant.ofEpochMilli(cursor).atZone(zone).toLocalDate()
                val nextMidnightMs = cursorDate.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
                val segmentEnd = minOf(clampedEnd, nextMidnightMs)
                val delta = segmentEnd - cursor
                if (delta > 0) {
                    val dateIso = cursorDate.format(dateFormatter)
                    val dayMap = durationByDayAndPkg.getOrPut(dateIso) { mutableMapOf() }
                    dayMap[pkg] = (dayMap[pkg] ?: 0L) + delta
                }
                cursor = segmentEnd
            }
        }

        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            val pkg = event.packageName ?: continue
            val ts = event.timeStamp

            @Suppress("DEPRECATION")
            when (event.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED,
                UsageEvents.Event.MOVE_TO_FOREGROUND -> {
                    activeStartByPkg[pkg] = ts
                }
                UsageEvents.Event.ACTIVITY_PAUSED,
                UsageEvents.Event.ACTIVITY_STOPPED,
                UsageEvents.Event.MOVE_TO_BACKGROUND -> {
                    val start = activeStartByPkg.remove(pkg)
                    if (start != null) {
                        recordInterval(pkg, start, ts)
                    }
                }
                UsageEvents.Event.SCREEN_NON_INTERACTIVE,
                UsageEvents.Event.KEYGUARD_SHOWN -> {
                    // Screen turned off / locked: close all open foreground sessions
                    val snapshot = activeStartByPkg.toMap()
                    activeStartByPkg.clear()
                    snapshot.forEach { (openPkg, start) ->
                        recordInterval(openPkg, start, ts)
                    }
                }
            }
        }

        // Resolve labels once
        val labelCache = mutableMapOf<String, String>()
        val pm = context.packageManager
        fun getLabel(pkg: String): String {
            return labelCache.getOrPut(pkg) {
                try {
                    val appInfo = pm.getApplicationInfo(pkg, 0)
                    pm.getApplicationLabel(appInfo).toString()
                } catch (_: Exception) {
                    pkg.substringAfterLast('.').replaceFirstChar { it.uppercase() }
                }
            }
        }

        return durationByDayAndPkg.mapValues { (dateIso, pkgMap) ->
            val totalMs = pkgMap.values.sum()
            val totalMins = totalMs / (1000L * 60L)
            val topApps = pkgMap.entries
                .map { (pkg, ms) ->
                    AppUsageEntry(
                        packageName = pkg,
                        label = getLabel(pkg),
                        minutes = ms / (1000L * 60L)
                    )
                }
                .filter { it.minutes > 0L }
                .sortedByDescending { it.minutes }
                .take(5)

            DailyScreenTime(
                dateIso = dateIso,
                totalMinutes = totalMins,
                topApps = topApps
            )
        }
    }

    private fun loadCachedHistory(): Map<String, DailyScreenTime> {
        if (!historyFile.exists()) return emptyMap()
        return try {
            val root = JSONObject(historyFile.readText())
            val daysArray = root.optJSONArray("days") ?: return emptyMap()
            val result = mutableMapOf<String, DailyScreenTime>()
            for (i in 0 until daysArray.length()) {
                val obj = daysArray.getJSONObject(i)
                val dateIso = obj.optString("dateIso", "")
                if (dateIso.isBlank()) continue
                val totalMinutes = obj.optLong("totalMinutes", 0L)
                val appsArray = obj.optJSONArray("topApps")
                val topApps = mutableListOf<AppUsageEntry>()
                if (appsArray != null) {
                    for (j in 0 until appsArray.length()) {
                        val aObj = appsArray.getJSONObject(j)
                        topApps.add(
                            AppUsageEntry(
                                packageName = aObj.optString("packageName", ""),
                                label = aObj.optString("label", ""),
                                minutes = aObj.optLong("minutes", 0L)
                            )
                        )
                    }
                }
                result[dateIso] = DailyScreenTime(
                    dateIso = dateIso,
                    totalMinutes = totalMinutes,
                    topApps = topApps
                )
            }
            result
        } catch (_: Exception) {
            emptyMap()
        }
    }

    private fun saveCachedHistory(map: Map<String, DailyScreenTime>) {
        try {
            val daysArray = JSONArray()
            map.values.sortedByDescending { it.dateIso }.forEach { day ->
                val appsArray = JSONArray()
                day.topApps.forEach { app ->
                    appsArray.put(JSONObject().apply {
                        put("packageName", app.packageName)
                        put("label", app.label)
                        put("minutes", app.minutes)
                    })
                }
                daysArray.put(JSONObject().apply {
                    put("dateIso", day.dateIso)
                    put("totalMinutes", day.totalMinutes)
                    put("topApps", appsArray)
                })
            }
            val root = JSONObject().apply {
                put("days", daysArray)
            }
            historyFile.writeText(root.toString())
        } catch (_: Exception) {
            // Ignore write failure
        }
    }
}
