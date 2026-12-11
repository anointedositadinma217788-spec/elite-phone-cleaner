package com.elite.cleaner

import android.Manifest
import android.app.*
import android.content.*
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import androidx.work.*
import java.util.concurrent.TimeUnit

class Monitor(c: Context, p: WorkerParameters): Worker(c,p) {
    override fun doWork(): Result {
        val c = applicationContext
        val d = Device.snapshot(c)
        val alerts = mutableListOf<String>()
        if (d.battery != null && d.battery <= 15 && !d.saver) alerts += "Battery is low. Consider Battery Saver."
        if (d.thermal >= PowerManager.THERMAL_STATUS_SEVERE) alerts += "Device is under thermal stress. Stop demanding apps and let it cool."
        if (d.total > 0 && d.free.toDouble()/d.total < 0.10) alerts += "Storage is low. Review cache and junk."
        val cache = runCatching { Device.scanCache(c) }.getOrNull()
        if (cache != null && cache.total >= 500L*1024*1024) alerts += "Measured app cache: ${Device.size(c,cache.total)}. Review before clearing."
        if (alerts.isEmpty()) return Result.success()
        if (Build.VERSION.SDK_INT >= 33 && c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return Result.success()
        val nm = c.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel("maintenance", "Maintenance reminders", NotificationManager.IMPORTANCE_DEFAULT))
        val pi = PendingIntent.getActivity(c,0,Intent(c,MainActivity::class.java),PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        nm.notify(101,Notification.Builder(c,"maintenance").setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle("Elite Cleaner · Maintenance").setContentText(alerts.first()).setStyle(Notification.BigTextStyle().bigText(alerts.joinToString("\n"))).setContentIntent(pi).setAutoCancel(true).build())
        return Result.success()
    }
    companion object {
        fun schedule(c: Context, enabled: Boolean) {
            val wm = WorkManager.getInstance(c)
            if (enabled) wm.enqueueUniquePeriodicWork("maintenance", ExistingPeriodicWorkPolicy.KEEP, PeriodicWorkRequestBuilder<Monitor>(6,TimeUnit.HOURS).build()) else wm.cancelUniqueWork("maintenance")
        }
    }
}
