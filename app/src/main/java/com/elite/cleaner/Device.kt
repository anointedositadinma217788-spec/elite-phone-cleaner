package com.elite.cleaner

import android.app.ActivityManager
import android.app.AppOpsManager
import android.app.usage.StorageStatsManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.PowerManager
import android.os.Process
import android.os.StatFs
import android.os.storage.StorageManager
import android.text.format.Formatter

data class DeviceState(val total: Long, val free: Long, val ramTotal: Long, val ramFree: Long, val battery: Int?, val batteryTemp: Double?, val thermal: Int, val saver: Boolean)
data class AppCache(val pkg: String, val label: String, val bytes: Long)
data class CacheScan(val apps: List<AppCache>, val failures: Int) { val total get() = apps.sumOf { it.bytes } }
object Device {
    fun snapshot(c: Context): DeviceState {
        val disk = StatFs(c.filesDir.absolutePath)
        val mem = ActivityManager.MemoryInfo().also { c.getSystemService(ActivityManager::class.java).getMemoryInfo(it) }
        val b = c.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = b?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = b?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val temp = b?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE) ?: Int.MIN_VALUE
        val power = c.getSystemService(PowerManager::class.java)
        return DeviceState(disk.totalBytes, disk.availableBytes, mem.totalMem, mem.availMem, if(level >= 0 && scale > 0) level*100/scale else null, if(temp == Int.MIN_VALUE) null else temp/10.0, power.currentThermalStatus, power.isPowerSaveMode)
    }
    fun hasUsage(c: Context): Boolean = c.getSystemService(AppOpsManager::class.java).unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), c.packageName) == AppOpsManager.MODE_ALLOWED
    fun scanCache(c: Context): CacheScan? {
        if (!hasUsage(c)) return null
        val pm = c.packageManager
        val stats = c.getSystemService(StorageStatsManager::class.java)
        var failures = 0
        val rows = pm.getInstalledApplications(0).mapNotNull { app ->
            try {
                val bytes = stats.queryStatsForPackage(app.storageUuid ?: StorageManager.UUID_DEFAULT, app.packageName, Process.myUserHandle()).cacheBytes
                AppCache(app.packageName, app.loadLabel(pm).toString(), bytes)
            } catch (_: Exception) { failures++; null }
        }.sortedByDescending { it.bytes }
        return CacheScan(rows, failures)
    }
    fun size(c: Context, n: Long) = Formatter.formatFileSize(c, n)
    fun thermalName(t: Int) = when(t) { 0 -> "Normal"; 1 -> "Light"; 2 -> "Moderate"; 3 -> "Severe"; 4 -> "Critical"; 5 -> "Emergency"; 6 -> "Shutdown"; else -> "Unknown" }
}
