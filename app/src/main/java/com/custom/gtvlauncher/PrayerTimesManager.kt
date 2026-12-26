package com.custom.gtvlauncher

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.tan

object PrayerTimesManager {

    val PRESET_CITIES: List<CityOption> = listOf(
        CityOption("الرياض", "Riyadh", "Saudi Arabia", 24.7136, 46.6753, 3.0),
        CityOption("مكة المكرمة", "Makkah", "Saudi Arabia", 21.3891, 39.8579, 3.0),
        CityOption("المدينة المنورة", "Madinah", "Saudi Arabia", 24.5247, 39.5692, 3.0),
        CityOption("جدة", "Jeddah", "Saudi Arabia", 21.4858, 39.1925, 3.0),
        CityOption("الدمام", "Dammam", "Saudi Arabia", 26.4207, 50.0888, 3.0),
        CityOption("الخبر", "Khobar", "Saudi Arabia", 26.2172, 50.1971, 3.0),
        CityOption("الغاط", "Al Ghat", "Saudi Arabia", 26.0268, 44.9619, 3.0),
        CityOption("بريدة", "Buraydah", "Saudi Arabia", 26.3260, 43.9750, 3.0),
        CityOption("الطائف", "Taif", "Saudi Arabia", 21.2703, 40.4158, 3.0),
        CityOption("أبها", "Abha", "Saudi Arabia", 18.2164, 42.5053, 3.0),
        CityOption("تبوك", "Tabuk", "Saudi Arabia", 28.3838, 36.5550, 3.0),
        CityOption("حائل", "Hail", "Saudi Arabia", 27.5114, 41.7208, 3.0),
        CityOption("دبي", "Dubai", "United Arab Emirates", 25.2048, 55.2708, 4.0),
        CityOption("الكويت", "Kuwait City", "Kuwait", 29.3759, 47.9774, 3.0),
        CityOption("الدوحة", "Doha", "Qatar", 25.2854, 51.5310, 3.0),
        CityOption("المنامة", "Manama", "Bahrain", 26.2285, 50.5860, 3.0),
        CityOption("مسقط", "Muscat", "Oman", 23.5880, 58.3829, 4.0),
        CityOption("القاهرة", "Cairo", "Egypt", 30.0444, 31.2357, 2.0),
        CityOption("عمّان", "Amman", "Jordan", 31.9454, 35.9284, 3.0)
    )

    fun todayDateKey(): String = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())

    suspend fun getTodaySchedule(prefs: PrefsManager, forceRefresh: Boolean = false): PrayerSchedule =
        withContext(Dispatchers.IO) {
            val dateKey = todayDateKey()
            val cityAr = prefs.getCityAr()
            val cityEn = prefs.getCityEn()
            val countryEn = prefs.getCountryEn()
            val cacheKey = "$dateKey|$cityEn|$countryEn"

            if (!forceRefresh) {
                prefs.getCachedSchedule(cacheKey, dateKey, cityAr)?.let { return@withContext it }
            }

            // 1. Try live Umm al-Qura timings from Aladhan API (method=4)
            val fetched = fetchFromAladhan(dateKey, cityAr, cityEn, countryEn)
            if (fetched != null) {
                prefs.saveCachedSchedule(cacheKey, fetched)
                return@withContext fetched
            }

            // 2. Offline astronomical fallback using Umm al-Qura parameters
            val preset = PRESET_CITIES.find { it.cityEn.equals(cityEn, ignoreCase = true) }
                ?: PRESET_CITIES.first()
            calculateOfflineUmmAlQura(dateKey, cityAr, preset.lat, preset.lng, preset.tzOffsetHours)
        }

    private fun fetchFromAladhan(
        dateKey: String,
        cityAr: String,
        cityEn: String,
        countryEn: String
    ): PrayerSchedule? {
        return try {
            val cEnc = URLEncoder.encode(cityEn, "UTF-8")
            val coEnc = URLEncoder.encode(countryEn, "UTF-8")
            val urlStr = "https://api.aladhan.com/v1/timingsByCity?city=$cEnc&country=$coEnc&method=4"
            val conn = URL(urlStr).openConnection() as HttpURLConnection
            conn.connectTimeout = 8000
            conn.readTimeout = 8000
            conn.requestMethod = "GET"
            if (conn.responseCode != 200) return null

            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val root = JSONObject(body)
            val data = root.optJSONObject("data") ?: return null
            val timings = data.optJSONObject("timings") ?: return null

            fun cleanTime(raw: String): String {
                val part = raw.trim().split(" ").firstOrNull().orEmpty()
                return if (part.matches(Regex("\\d{1,2}:\\d{2}"))) {
                    val split = part.split(":")
                    String.format(Locale.US, "%02d:%02d", split[0].toInt(), split[1].toInt())
                } else "00:00"
            }

            val hijriObj = data.optJSONObject("date")?.optJSONObject("hijri")
            val hijriDay = hijriObj?.optString("day").orEmpty()
            val hijriMonthAr = hijriObj?.optJSONObject("month")?.optString("ar").orEmpty()
            val hijriYear = hijriObj?.optString("year").orEmpty()
            val hijriStr = if (hijriDay.isNotBlank() && hijriMonthAr.isNotBlank()) {
                "$hijriDay $hijriMonthAr $hijriYear هـ"
            } else ""

            PrayerSchedule(
                dateKey = dateKey,
                cityDisplay = cityAr,
                hijriDate = hijriStr,
                fajr = cleanTime(timings.optString("Fajr")),
                dhuhr = cleanTime(timings.optString("Dhuhr")),
                asr = cleanTime(timings.optString("Asr")),
                maghrib = cleanTime(timings.optString("Maghrib")),
                isha = cleanTime(timings.optString("Isha"))
            )
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Pure Kotlin offline solar calculation (Umm al-Qura: Fajr 18.5 deg, Asr Shafi'i, Isha Maghrib+90m)
     */
    private fun calculateOfflineUmmAlQura(
        dateKey: String,
        cityDisplay: String,
        lat: Double,
        lng: Double,
        tz: Double
    ): PrayerSchedule {
        val cal = Calendar.getInstance()
        val year = cal.get(Calendar.YEAR)
        val month = cal.get(Calendar.MONTH) + 1
        val day = cal.get(Calendar.DAY_OF_MONTH)

        var y = year
        var m = month
        if (m <= 2) {
            y -= 1
            m += 12
        }
        val a = floor(y / 100.0)
        val b = 2.0 - a + floor(a / 4.0)
        val jd = floor(365.25 * (y + 4716)) + floor(30.6001 * (m + 1)) + day + b - 1524.5 - lng / 360.0

        val d = jd - 2451545.0
        val g = fixAngle(357.529 + 0.98560028 * d)
        val q = fixAngle(280.459 + 0.98564736 * d)
        val l = fixAngle(q + 1.915 * sinDeg(g) + 0.020 * sinDeg(2.0 * g))
        val e = 23.439 - 0.00000036 * d
        val ra = atan2Deg(cosDeg(e) * sinDeg(l), cosDeg(l)) / 15.0
        val decl = asinDeg(sinDeg(e) * sinDeg(l))
        val eqTime = (q / 15.0) - fixHour(ra)

        val dhuhr = fixHour(12.0 + tz - lng / 15.0 - eqTime)

        fun sunAngleTime(angle: Double, isMorning: Boolean): Double {
            val numerator = -sinDeg(angle) - sinDeg(lat) * sinDeg(decl)
            val denom = cosDeg(lat) * cosDeg(decl)
            val ratio = (numerator / denom).coerceIn(-1.0, 1.0)
            val t = acosDeg(ratio) / 15.0
            return if (isMorning) dhuhr - t else dhuhr + t
        }

        val fajr = sunAngleTime(18.5, true)
        val maghrib = sunAngleTime(0.833, false)
        val asrAngle = -atanDeg(1.0 / (1.0 + tanDeg(kotlin.math.abs(lat - decl))))
        val asr = sunAngleTime(asrAngle, false)
        val isha = maghrib + 1.5 // 90 minutes after Maghrib (Umm al-Qura)

        return PrayerSchedule(
            dateKey = dateKey,
            cityDisplay = cityDisplay,
            hijriDate = "",
            fajr = formatHoursToHHmm(fajr),
            dhuhr = formatHoursToHHmm(dhuhr),
            asr = formatHoursToHHmm(asr),
            maghrib = formatHoursToHHmm(maghrib),
            isha = formatHoursToHHmm(isha)
        )
    }

    private fun formatHoursToHHmm(hours: Double): String {
        val hFixed = fixHour(hours + 0.5 / 60.0)
        val h = floor(hFixed).toInt()
        val m = floor((hFixed - h) * 60.0).toInt()
        return String.format(Locale.US, "%02d:%02d", h % 24, m % 60)
    }

    private fun fixAngle(a: Double): Double = ((a % 360.0) + 360.0) % 360.0
    private fun fixHour(a: Double): Double = ((a % 24.0) + 24.0) % 24.0
    private fun deg2rad(d: Double): Double = d * PI / 180.0
    private fun rad2deg(r: Double): Double = r * 180.0 / PI
    private fun sinDeg(d: Double): Double = sin(deg2rad(d))
    private fun cosDeg(d: Double): Double = cos(deg2rad(d))
    private fun tanDeg(d: Double): Double = tan(deg2rad(d))
    private fun asinDeg(x: Double): Double = rad2deg(asin(x))
    private fun acosDeg(x: Double): Double = rad2deg(acos(x))
    private fun atanDeg(x: Double): Double = rad2deg(atan(x))
    private fun atan2Deg(y: Double, x: Double): Double = rad2deg(atan2(y, x))

    fun parseMinutes(hhmm: String): Int {
        val parts = hhmm.split(":")
        if (parts.size != 2) return 0
        val h = parts[0].toIntOrNull() ?: 0
        val m = parts[1].toIntOrNull() ?: 0
        return h * 60 + m
    }

    fun nowMinutes(): Int {
        val cal = Calendar.getInstance()
        return cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
    }

    fun format12HourArabic(hhmm: String): String {
        val parts = hhmm.split(":")
        if (parts.size != 2) return hhmm
        val h24 = parts[0].toIntOrNull() ?: return hhmm
        val m = parts[1].toIntOrNull() ?: return hhmm
        val suffix = if (h24 < 12) "ص" else "م"
        val h12 = when {
            h24 == 0 -> 12
            h24 > 12 -> h24 - 12
            else -> h24
        }
        return String.format(Locale.US, "%d:%02d %s", h12, m, suffix)
    }

    fun getCurrentPrayerPeriod(schedule: PrayerSchedule, nowMin: Int): PrayerType {
        val fajr = parseMinutes(schedule.fajr)
        val dhuhr = parseMinutes(schedule.dhuhr)
        val asr = parseMinutes(schedule.asr)
        val maghrib = parseMinutes(schedule.maghrib)
        val isha = parseMinutes(schedule.isha)

        return when {
            nowMin < fajr -> PrayerType.ISHA
            nowMin < dhuhr -> PrayerType.FAJR
            nowMin < asr -> PrayerType.DHUHR
            nowMin < maghrib -> PrayerType.ASR
            nowMin < isha -> PrayerType.MAGHRIB
            else -> PrayerType.ISHA
        }
    }

    fun getNextPrayer(schedule: PrayerSchedule, nowMin: Int): Pair<PrayerType, Int> {
        val ordered = listOf(
            PrayerType.FAJR to parseMinutes(schedule.fajr),
            PrayerType.DHUHR to parseMinutes(schedule.dhuhr),
            PrayerType.ASR to parseMinutes(schedule.asr),
            PrayerType.MAGHRIB to parseMinutes(schedule.maghrib),
            PrayerType.ISHA to parseMinutes(schedule.isha)
        )
        for ((type, mins) in ordered) {
            if (mins > nowMin) {
                return type to (mins - nowMin)
            }
        }
        // After Isha -> next is tomorrow's Fajr
        val fajrMin = parseMinutes(schedule.fajr)
        return PrayerType.FAJR to ((24 * 60 - nowMin) + fajrMin)
    }

    fun findExactPrayerNow(schedule: PrayerSchedule, nowMin: Int): PrayerType? {
        val ordered = listOf(
            PrayerType.FAJR to parseMinutes(schedule.fajr),
            PrayerType.DHUHR to parseMinutes(schedule.dhuhr),
            PrayerType.ASR to parseMinutes(schedule.asr),
            PrayerType.MAGHRIB to parseMinutes(schedule.maghrib),
            PrayerType.ISHA to parseMinutes(schedule.isha)
        )
        return ordered.firstOrNull { (_, mins) -> nowMin == mins }?.first
    }

    fun formatCountdownArabic(minutes: Int): String {
        if (minutes <= 0) return "الآن"
        val h = minutes / 60
        val m = minutes % 60
        return when {
            h > 0 && m > 0 -> "بعد $h س و $m د"
            h > 0 -> "بعد $h ساعة"
            else -> "بعد $m دقيقة"
        }
    }
}
