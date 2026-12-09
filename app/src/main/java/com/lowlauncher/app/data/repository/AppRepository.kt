package com.lowlauncher.app.data.repository

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import com.lowlauncher.app.data.model.AppItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class AppRepository(private val context: Context) {

    suspend fun getInstalledApps(
        favorites: Set<String>,
        frictionApps: Set<String>
    ): List<AppItem> = withContext(Dispatchers.IO) {
        val packageManager = context.packageManager
        val intent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }

        val resolveInfos = packageManager.queryIntentActivities(
            intent,
            PackageManager.MATCH_ALL
        )

        val selfPackage = context.packageName

        resolveInfos
            .filter { it.activityInfo.packageName != selfPackage }
            .map { resolveInfo ->
                val activityInfo = resolveInfo.activityInfo
                val pkgName = activityInfo.packageName
                val actName = activityInfo.name
                val appLabel = resolveInfo.loadLabel(packageManager).toString()
                val flags = activityInfo.applicationInfo?.flags ?: 0
                val isSystem = (flags and ApplicationInfo.FLAG_SYSTEM) != 0

                AppItem(
                    packageName = pkgName,
                    activityName = actName,
                    label = appLabel,
                    isFavorite = favorites.contains(pkgName),
                    hasFrictionDelay = frictionApps.contains(pkgName),
                    isSystemApp = isSystem
                )
            }
            .distinctBy { it.id }
            .sortedBy { it.label.lowercase() }
    }

    fun launchApp(appItem: AppItem): Boolean {
        return try {
            val intent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
                component = ComponentName(appItem.packageName, appItem.activityName)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun uninstallApp(packageName: String) {
        try {
            val intent = Intent(Intent.ACTION_DELETE).apply {
                data = Uri.parse("package:$packageName")
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(intent)
        } catch (_: Exception) {
            openAppInfo(packageName)
        }
    }

    fun openAppInfo(packageName: String) {
        try {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.parse("package:$packageName")
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            context.startActivity(intent)
        } catch (_: Exception) {
            // Ignore if settings activity cannot be resolved
        }
    }
}
