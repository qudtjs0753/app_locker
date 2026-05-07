package com.kbs.applocker.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.lifecycleScope
import com.kbs.applocker.data.AppDatabase
import com.kbs.applocker.ui.BlockActivity
import kotlinx.coroutines.delay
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


        //
        // 5초마다 DB에서 차단 목록 갱신
        val db = AppDatabase.getInstance(this@AppMonitorService)
        lifecycleScope.launch {
            while(true) {
                blockedPackages = db.blockedAppDao().getAllEnabled()
                    .map { it.packageName }
                    .toSet()
                delay(5000)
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
                    // BlockActivity 실행
                    startActivity(Intent(this@AppMonitorService, BlockActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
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
        val stats = usm.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, now - 2000, now)
        return stats?.maxByOrNull { it.lastTimeUsed }?.packageName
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
