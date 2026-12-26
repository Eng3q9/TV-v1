package com.custom.gtvlauncher

import android.graphics.drawable.Drawable

data class AppItem(
    val packageName: String,
    val label: String,
    val icon: Drawable?,
    val banner: Drawable?,
    val accentColor: Int,
    val isPinned: Boolean = false
)

data class MediaItem(
    val id: Int,
    val title: String,
    val overview: String,
    val rating: Double,
    val year: String,
    val posterUrl: String,
    val backdropUrl: String,
    val mediaType: String
)

enum class PrayerType(val key: String, val arabicName: String) {
    FAJR("Fajr", "الفجر"),
    DHUHR("Dhuhr", "الظهر"),
    ASR("Asr", "العصر"),
    MAGHRIB("Maghrib", "المغرب"),
    ISHA("Isha", "العشاء")
}

data class CityOption(
    val nameAr: String,
    val cityEn: String,
    val countryEn: String,
    val lat: Double,
    val lng: Double,
    val tzOffsetHours: Double
)

data class PrayerSchedule(
    val dateKey: String,
    val cityDisplay: String,
    val hijriDate: String,
    val fajr: String,
    val dhuhr: String,
    val asr: String,
    val maghrib: String,
    val isha: String
) {
    fun timeFor(type: PrayerType): String = when (type) {
        PrayerType.FAJR -> fajr
        PrayerType.DHUHR -> dhuhr
        PrayerType.ASR -> asr
        PrayerType.MAGHRIB -> maghrib
        PrayerType.ISHA -> isha
    }
}
