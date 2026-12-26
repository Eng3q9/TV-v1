package com.custom.gtvlauncher

import android.content.Context

class PrefsManager(context: Context) {
    private val prefs = context.getSharedPreferences("gtv_launcher_prefs", Context.MODE_PRIVATE)

    fun getPinnedPackages(): MutableList<String> {
        val raw = prefs.getString("pinned_apps", "") ?: ""
        return raw.split(",").filter { it.isNotBlank() }.toMutableList()
    }

    fun togglePinned(packageName: String): Boolean {
        val list = getPinnedPackages()
        val nowPinned = if (list.contains(packageName)) {
            list.remove(packageName)
            false
        } else {
            list.add(0, packageName)
            true
        }
        prefs.edit().putString("pinned_apps", list.joinToString(",")).apply()
        return nowPinned
    }

    fun getHiddenPackages(): MutableSet<String> {
        val raw = prefs.getString("hidden_apps", "") ?: ""
        return raw.split(",").filter { it.isNotBlank() }.toMutableSet()
    }

    fun hidePackage(packageName: String) {
        val set = getHiddenPackages()
        set.add(packageName)
        prefs.edit().putString("hidden_apps", set.joinToString(",")).apply()
    }

    fun unhidePackage(packageName: String) {
        val set = getHiddenPackages()
        set.remove(packageName)
        prefs.edit().putString("hidden_apps", set.joinToString(",")).apply()
    }

    fun clearHiddenPackages() {
        prefs.edit().putString("hidden_apps", "").apply()
    }

    fun getRecentPackages(): MutableList<String> {
        val raw = prefs.getString("recent_apps", "") ?: ""
        return raw.split(",").filter { it.isNotBlank() }.toMutableList()
    }

    fun recordLaunch(packageName: String) {
        val list = getRecentPackages()
        list.remove(packageName)
        list.add(0, packageName)
        val trimmed = list.take(10)
        prefs.edit().putString("recent_apps", trimmed.joinToString(",")).apply()
    }

    fun getTheme(): String = prefs.getString("theme_name", "classic") ?: "classic"

    fun setTheme(themeName: String) {
        prefs.edit().putString("theme_name", themeName).apply()
    }

    fun getTmdbApiKey(): String = prefs.getString("tmdb_api_key", "") ?: ""

    fun setTmdbApiKey(key: String) {
        prefs.edit().putString("tmdb_api_key", key.trim()).apply()
    }

    // --- Prayer & Adhan Preferences ---
    fun getCityAr(): String = prefs.getString("prayer_city_ar", "الرياض") ?: "الرياض"
    fun getCityEn(): String = prefs.getString("prayer_city_en", "Riyadh") ?: "Riyadh"
    fun getCountryEn(): String = prefs.getString("prayer_country_en", "Saudi Arabia") ?: "Saudi Arabia"

    fun setRegion(nameAr: String, cityEn: String, countryEn: String) {
        prefs.edit()
            .putString("prayer_city_ar", nameAr.trim())
            .putString("prayer_city_en", cityEn.trim())
            .putString("prayer_country_en", countryEn.trim())
            .remove("prayer_cache_key")
            .apply()
    }

    fun isAutoPrayerBgEnabled(): Boolean = prefs.getBoolean("auto_prayer_bg", true)

    fun setAutoPrayerBgEnabled(enabled: Boolean) {
        prefs.edit().putBoolean("auto_prayer_bg", enabled).apply()
    }

    // "makkah", "madinah", "off"
    fun getAdhanMode(): String = prefs.getString("adhan_mode", "makkah") ?: "makkah"

    fun setAdhanMode(mode: String) {
        prefs.edit().putString("adhan_mode", mode).apply()
    }

    fun getLastAdhanTriggered(): String = prefs.getString("last_adhan_triggered", "") ?: ""

    fun setLastAdhanTriggered(tag: String) {
        prefs.edit().putString("last_adhan_triggered", tag).apply()
    }

    fun saveCachedSchedule(cacheKey: String, schedule: PrayerSchedule) {
        prefs.edit()
            .putString("prayer_cache_key", cacheKey)
            .putString("prayer_hijri", schedule.hijriDate)
            .putString("prayer_fajr", schedule.fajr)
            .putString("prayer_dhuhr", schedule.dhuhr)
            .putString("prayer_asr", schedule.asr)
            .putString("prayer_maghrib", schedule.maghrib)
            .putString("prayer_isha", schedule.isha)
            .apply()
    }

    fun getCachedSchedule(expectedKey: String, dateKey: String, cityDisplay: String): PrayerSchedule? {
        if (prefs.getString("prayer_cache_key", "") != expectedKey) return null
        val fajr = prefs.getString("prayer_fajr", "") ?: ""
        val dhuhr = prefs.getString("prayer_dhuhr", "") ?: ""
        val asr = prefs.getString("prayer_asr", "") ?: ""
        val maghrib = prefs.getString("prayer_maghrib", "") ?: ""
        val isha = prefs.getString("prayer_isha", "") ?: ""
        if (fajr.isBlank() || maghrib.isBlank()) return null
        val hijri = prefs.getString("prayer_hijri", "") ?: ""
        return PrayerSchedule(dateKey, cityDisplay, hijri, fajr, dhuhr, asr, maghrib, isha)
    }
}
