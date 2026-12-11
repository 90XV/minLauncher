package com.minlauncher.app.data

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Process
import android.os.UserHandle
import android.provider.Settings
import com.minlauncher.app.model.AppEntry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Discovers installed launchable apps, observes install/uninstall changes, and handles app launching.
 */
class AppRepository(private val context: Context) {

    private val launcherApps = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as? LauncherApps
    private val packageManager = context.packageManager

    private val _apps = MutableStateFlow<List<AppEntry>>(emptyList())
    val apps: StateFlow<List<AppEntry>> = _apps.asStateFlow()

    private val launcherCallback = object : LauncherApps.Callback() {
        override fun onPackageRemoved(packageName: String, user: UserHandle) = refreshApps()
        override fun onPackageAdded(packageName: String, user: UserHandle) = refreshApps()
        override fun onPackageChanged(packageName: String, user: UserHandle) = refreshApps()
        override fun onPackagesAvailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) =
            refreshApps()

        override fun onPackagesUnavailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) =
            refreshApps()
    }

    private val packageReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            refreshApps()
        }
    }

    private var registered = false

    fun startObserving() {
        if (registered) return
        registered = true
        refreshApps()
        launcherApps?.registerCallback(launcherCallback)
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addAction(Intent.ACTION_PACKAGE_REPLACED)
            addDataScheme("package")
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.registerReceiver(packageReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            context.registerReceiver(packageReceiver, filter)
        }
    }

    fun stopObserving() {
        if (!registered) return
        registered = false
        launcherApps?.unregisterCallback(launcherCallback)
        runCatching { context.unregisterReceiver(packageReceiver) }
    }

    fun refreshApps() {
        val ownPackage = context.packageName
        val discovered = mutableListOf<AppEntry>()

        val activities = runCatching {
            launcherApps?.getActivityList(null, Process.myUserHandle()).orEmpty()
        }.getOrDefault(emptyList())

        if (activities.isNotEmpty()) {
            for (info in activities) {
                val component = info.componentName
                if (component.packageName == ownPackage) continue
                val label = info.label?.toString()?.trim().orEmpty()
                if (label.isEmpty()) continue
                discovered.add(
                    AppEntry(
                        componentKey = "${component.packageName}/${component.className}",
                        packageName = component.packageName,
                        activityName = component.className,
                        label = label
                    )
                )
            }
        } else {
            val mainIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                packageManager.queryIntentActivities(
                    mainIntent,
                    PackageManager.ResolveInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                packageManager.queryIntentActivities(mainIntent, 0)
            }
            for (info in resolved) {
                val activityInfo = info.activityInfo ?: continue
                if (activityInfo.packageName == ownPackage) continue
                val label = info.loadLabel(packageManager).toString().trim()
                if (label.isEmpty()) continue
                discovered.add(
                    AppEntry(
                        componentKey = "${activityInfo.packageName}/${activityInfo.name}",
                        packageName = activityInfo.packageName,
                        activityName = activityInfo.name,
                        label = label
                    )
                )
            }
        }

        _apps.value = discovered
            .distinctBy { it.componentKey }
            .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.label })
    }

    fun launchApp(app: AppEntry): Boolean {
        val component = ComponentName(app.packageName, app.activityName)
        val startedViaLauncherApps = runCatching {
            launcherApps?.startMainActivity(component, Process.myUserHandle(), null, null)
            launcherApps != null
        }.getOrDefault(false)

        if (startedViaLauncherApps) return true

        return runCatching {
            val intent = Intent.makeMainActivity(component).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
    }

    fun openAppInfo(packageName: String) {
        runCatching {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", packageName, null)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }

    fun requestUninstall(packageName: String) {
        runCatching {
            val intent = Intent(Intent.ACTION_DELETE).apply {
                data = Uri.fromParts("package", packageName, null)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        }
    }
}
