package com.custom.gtvlauncher

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.Drawable
import kotlin.math.abs

class AppRepository(private val context: Context, private val prefs: PrefsManager) {

    private val palette = listOf(
        Color.parseColor("#1F3A5F"),
        Color.parseColor("#2A2F4F"),
        Color.parseColor("#1D4E4F"),
        Color.parseColor("#4A2545"),
        Color.parseColor("#3B3355"),
        Color.parseColor("#2C3E50"),
        Color.parseColor("#3D2C2E"),
        Color.parseColor("#1E3F20"),
        Color.parseColor("#283747")
    )

    private val priorityHints = listOf(
        "youtube", "netflix", "shahid", "iptv", "smarters", "downloader",
        "prime", "disney", "plex", "kodi", "spotify", "aptoide", "smarttube", "stremio"
    )

    fun loadAllApps(includeHidden: Boolean = false): List<AppItem> {
        val pm = context.packageManager
        val selfPkg = context.packageName
        val hidden = prefs.getHiddenPackages()
        val pinned = prefs.getPinnedPackages()

        val foundMap = LinkedHashMap<String, AppItem>()

        fun scanIntent(category: String) {
            val intent = Intent(Intent.ACTION_MAIN, null).addCategory(category)
            val resolved = pm.queryIntentActivities(intent, 0)
            for (ri in resolved) {
                val pkg = ri.activityInfo?.packageName ?: continue
                if (pkg == selfPkg) continue
                if (!includeHidden && hidden.contains(pkg)) continue
                if (foundMap.containsKey(pkg)) continue

                val label = ri.loadLabel(pm)?.toString()?.trim().orEmpty().ifEmpty { pkg }
                val icon: Drawable? = try {
                    ri.loadIcon(pm)
                } catch (_: Exception) {
                    null
                }
                val banner: Drawable? = try {
                    ri.activityInfo.loadBanner(pm) ?: pm.getApplicationBanner(pkg)
                } catch (_: Exception) {
                    null
                }

                val color = palette[abs(pkg.hashCode()) % palette.size]
                foundMap[pkg] = AppItem(
                    packageName = pkg,
                    label = label,
                    icon = icon,
                    banner = banner,
                    accentColor = color,
                    isPinned = pinned.contains(pkg)
                )
            }
        }

        scanIntent(Intent.CATEGORY_LEANBACK_LAUNCHER)
        scanIntent(Intent.CATEGORY_LAUNCHER)

        return foundMap.values.sortedWith(
            compareBy<AppItem>(
                { if (it.isPinned) 0 else 1 },
                { if (it.isPinned) pinned.indexOf(it.packageName) else 0 },
                { app ->
                    val lower = app.packageName.lowercase() + " " + app.label.lowercase()
                    val idx = priorityHints.indexOfFirst { lower.contains(it) }
                    if (idx >= 0) idx else 999
                },
                { it.label.lowercase() }
            )
        )
    }

    fun getLaunchIntent(packageName: String): Intent? {
        val pm = context.packageManager
        return pm.getLeanbackLaunchIntentForPackage(packageName)
            ?: pm.getLaunchIntentForPackage(packageName)
    }
}
