package com.example.addictionreductionapp

import android.accessibilityservice.AccessibilityService
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import java.util.*

class AppBlockService : AccessibilityService() {

    private val handler = Handler(Looper.getMainLooper())
    private var lastActivePackage: String? = null
    
    private val checkRunnable = object : Runnable {
        override fun run() {
            checkCurrentAppUsage()
            handler.postDelayed(this, 500) // check every 0.5 seconds for instant response
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        MockData.loadFromPrefs(this)
        handler.post(checkRunnable)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            val packageName = event.packageName?.toString()
            if (packageName != null && packageName != this.packageName) {
                lastActivePackage = packageName
                checkCurrentAppUsage()
            }
        }
    }

    private fun checkCurrentAppUsage() {
        val packageName = lastActivePackage ?: return
        
        // Don't block our own app or system UI
        if (packageName == this.packageName || packageName == "com.android.systemui" || packageName == "com.android.launcher") return
        
        MockData.loadFromPrefs(this)
        
        val targetApp = MockData.apps.find { it.packageName == packageName && it.isSelected }
        if (targetApp != null && isLimitExceeded(targetApp)) {
            blockApp()
        }
    }

    private fun isLimitExceeded(app: AppTarget): Boolean {
        val usageStatsManager = getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val calendar = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val startTime = calendar.timeInMillis
        val endTime = System.currentTimeMillis()

        val stats = usageStatsManager.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, startTime, endTime)
        val totalTime = stats.filter { it.packageName == app.packageName }
                            .sumOf { it.totalTimeInForeground }
        
        val limitInMillis = app.limitMinutes * 60 * 1000L
        return totalTime >= limitInMillis
    }

    private fun blockApp() {
        // First, minimize the other app by going home
        val homeIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        startActivity(homeIntent)

        // Then immediately open our app
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or 
                     Intent.FLAG_ACTIVITY_CLEAR_TOP or 
                     Intent.FLAG_ACTIVITY_SINGLE_TOP or
                     Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
            putExtra("show_block_screen", true)
        }
        startActivity(intent)
    }

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacks(checkRunnable)
    }

    override fun onInterrupt() {}
}
