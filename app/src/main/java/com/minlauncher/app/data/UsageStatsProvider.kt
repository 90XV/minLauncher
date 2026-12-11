package com.minlauncher.app.data

import android.app.AppOpsManager
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Build
import android.os.Process
import java.util.concurrent.TimeUnit

/**
 * Reads system foreground app usage over the last 7 days when Usage Access is granted.
 */
class UsageStatsProvider(private val context: Context) {

    fun hasUsageAccess(): Boolean {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as? AppOpsManager ?: return false
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName
            )
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    fun getRankedPackagesLast7Days(): List<String> {
        if (!hasUsageAccess()) return emptyList()
        val usageStatsManager =
            context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager ?: return emptyList()

        val endTime = System.currentTimeMillis()
        val startTime = endTime - TimeUnit.DAYS.toMillis(7)
        val stats = runCatching {
            usageStatsManager.queryUsageStats(UsageStatsManager.INTERVAL_WEEKLY, startTime, endTime)
        }.getOrNull().orEmpty()

        val aggregated = mutableMapOf<String, Long>()
        for (item in stats) {
            if (item.packageName == context.packageName) continue
            val fgTime = item.totalTimeInForeground
            if (fgTime > 0L) {
                aggregated[item.packageName] = (aggregated[item.packageName] ?: 0L) + fgTime
            }
        }

        return aggregated.entries
            .sortedByDescending { it.value }
            .map { it.key }
    }
}
