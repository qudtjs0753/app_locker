package com.kbs.applocker.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.kbs.applocker.data.AppDatabase
import com.kbs.applocker.ui.BlockActivity
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class AppMonitorService : LifecycleService() {

    @Volatile
    private var blockedPackages: Set<String> = emptySet()
    private var lastBlockedPkg = ""
    private var lastBlockTime = 0L

    override fun onCreate() {
        super.onCreate()

        // 포그라운드 서비스 등록 (알림 표시)
        startForeground(1, createNotification())


        // DB 변경 시 즉시 차단 목록 갱신
        val db = AppDatabase.getInstance(this@AppMonitorService)
        lifecycleScope.launch {
            db.blockedAppDao().getAll().collectLatest { list ->
                blockedPackages = list.filter { it.isEnabled }.map { it.packageName }.toSet()
            }
        }


        lifecycleScope.launch {
            while (true) {
                val topPkg = currentForegroundApp()
                val now = System.currentTimeMillis()
                if (topPkg != null
                    && topPkg != packageName
                    && blockedPackages.contains(topPkg)
                    && (topPkg != lastBlockedPkg || now - lastBlockTime > 1000)
                ) {
                    lastBlockedPkg = topPkg
                    lastBlockTime = now
                    val label: String? = try {
                        packageManager.getApplicationLabel(
                            packageManager.getApplicationInfo(topPkg, 0)
                        ).toString()
                    } catch (_: Exception) { null }
                    startActivity(Intent(this@AppMonitorService, BlockActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                        putExtra(BlockActivity.EXTRA_APP_NAME, label)
                    })

                }
                delay(500)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        return START_STICKY
    }

    private fun currentForegroundApp(): String? {
        val usm = getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val now = System.currentTimeMillis()
        val events = usm.queryEvents(now - 10_000, now)
        var foreground: String? = null
        val event = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            when (event.eventType) {
                UsageEvents.Event.ACTIVITY_RESUMED -> foreground = event.packageName
                UsageEvents.Event.ACTIVITY_PAUSED ->
                    if (event.packageName == foreground) foreground = null
            }
        }
        return foreground
    }

    private fun createNotification(): Notification {
        val channelId = "app_monitor"
        val channel = NotificationChannel(channelId, "앱 차단 서비스", NotificationManager.IMPORTANCE_LOW)
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(channel)

        return NotificationCompat.Builder(this, channelId)
            .setContentTitle("AppLocker 실행 중 ")
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .build()
    }
}
