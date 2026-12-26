package com.custom.gtvlauncher

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private lateinit var prefs: PrefsManager
    private lateinit var appRepo: AppRepository
    private lateinit var adhanPlayer: AdhanPlayer

    private lateinit var rootFrame: FrameLayout
    private lateinit var tabSearch: TextView
    private lateinit var tabHome: TextView
    private lateinit var tabApps: TextView
    private lateinit var tabSettings: TextView
    private lateinit var tvClock: TextView
    private lateinit var tvWifiStatus: TextView

    private lateinit var viewHome: View
    private lateinit var viewApps: View
    private lateinit var viewSearch: View
    private lateinit var viewSettings: View

    // Prayer Bar Views
    private lateinit var prayerBarCard: LinearLayout
    private lateinit var tvPrayerLocation: TextView
    private lateinit var tvHijriDate: TextView
    private lateinit var tvAdhanBadge: TextView
    private lateinit var tvNextPrayerCountdown: TextView
    private lateinit var pillFajr: LinearLayout
    private lateinit var pillDhuhr: LinearLayout
    private lateinit var pillAsr: LinearLayout
    private lateinit var pillMaghrib: LinearLayout
    private lateinit var pillIsha: LinearLayout
    private lateinit var tvTimeFajr: TextView
    private lateinit var tvTimeDhuhr: TextView
    private lateinit var tvTimeAsr: TextView
    private lateinit var tvTimeMaghrib: TextView
    private lateinit var tvTimeIsha: TextView

    // Adhan Overlay Views
    private lateinit var adhanOverlay: FrameLayout
    private lateinit var tvAdhanOverlaySubtitle: TextView
    private lateinit var tvAdhanOverlayTitle: TextView
    private lateinit var tvAdhanOverlayCity: TextView
    private lateinit var btnStopAdhan: TextView

    // Hero Views
    private lateinit var heroCard: FrameLayout
    private lateinit var ivHeroBackdrop: ImageView
    private lateinit var tvHeroBadge: TextView
    private lateinit var tvHeroTitle: TextView
    private lateinit var tvHeroSubtitle: TextView
    private lateinit var btnHeroPrimary: TextView
    private lateinit var btnHeroSecondary: TextView

    // Apps & Media Views
    private lateinit var rvYourApps: RecyclerView
    private lateinit var sectionTrending: View
    private lateinit var rvTrending: RecyclerView
    private lateinit var sectionRecent: View
    private lateinit var rvRecentApps: RecyclerView
    private lateinit var tvAllAppsCount: TextView
    private lateinit var rvAllAppsGrid: RecyclerView

    // Search Views
    private lateinit var etSearch: EditText
    private lateinit var btnSearchYoutube: TextView
    private lateinit var rvSearchResults: RecyclerView

    // Settings Views
    private lateinit var btnSelectRegion: TextView
    private lateinit var btnToggleAutoBg: TextView
    private lateinit var btnPreviewPrayerBg: TextView
    private lateinit var btnAdhanMakkah: TextView
    private lateinit var btnAdhanMadinah: TextView
    private lateinit var btnAdhanOff: TextView
    private lateinit var btnTestAdhan: TextView
    private lateinit var etTmdbKey: EditText

    private lateinit var yourAppsAdapter: AppAdapter
    private lateinit var recentAppsAdapter: AppAdapter
    private lateinit var allAppsAdapter: AppAdapter
    private lateinit var searchAdapter: AppAdapter
    private lateinit var movieAdapter: MovieAdapter

    private var allApps: List<AppItem> = emptyList()
    private var currentTab = Tab.HOME
    private var activeHeroMedia: MediaItem? = null
    private var currentPrayerSchedule: PrayerSchedule? = null
    private var lastAppliedPrayerBg: PrayerType? = null
    private var previewBgIndex = 0

    private val tickerHandler = Handler(Looper.getMainLooper())
    private val tickerRunnable = object : Runnable {
        override fun run() {
            updateClockAndNetwork()
            updatePrayerStateAndCheckAdhan()
            tickerHandler.postDelayed(this, 10000)
        }
    }

    private val packageReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            refreshApps()
        }
    }

    enum class Tab { HOME, APPS, SEARCH, SETTINGS }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        prefs = PrefsManager(this)
        appRepo = AppRepository(this, prefs)
        adhanPlayer = AdhanPlayer(this)

        bindViews()
        heroCard.clipToOutline = true
        setupTabs()
        setupRecyclers()
        setupSearch()
        setupSettings()
        setupAdhanOverlay()
        applyBackgroundForCurrentMode()
        setupBackNavigation()

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_PACKAGE_ADDED)
            addAction(Intent.ACTION_PACKAGE_REMOVED)
            addAction(Intent.ACTION_PACKAGE_CHANGED)
            addDataScheme("package")
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(packageReceiver, filter, RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(packageReceiver, filter)
        }

        switchTab(Tab.HOME)
        refreshApps()
        loadPrayerTimes(forceRefresh = false)
        loadTrendingMedia()
        tabHome.requestFocus()
    }

    override fun onResume() {
        super.onResume()
        updateClockAndNetwork()
        tickerHandler.removeCallbacks(tickerRunnable)
        tickerHandler.post(tickerRunnable)
        refreshApps()
        if (currentPrayerSchedule?.dateKey != PrayerTimesManager.todayDateKey()) {
            loadPrayerTimes(forceRefresh = false)
        }
    }

    override fun onPause() {
        super.onPause()
        tickerHandler.removeCallbacks(tickerRunnable)
    }

    override fun onDestroy() {
        super.onDestroy()
        adhanPlayer.stop()
        try {
            unregisterReceiver(packageReceiver)
        } catch (_: Exception) {
        }
        scope.cancel()
    }

    private fun bindViews() {
        rootFrame = findViewById(R.id.rootFrame)
        tabSearch = findViewById(R.id.tabSearch)
        tabHome = findViewById(R.id.tabHome)
        tabApps = findViewById(R.id.tabApps)
        tabSettings = findViewById(R.id.tabSettings)
        tvClock = findViewById(R.id.tvClock)
        tvWifiStatus = findViewById(R.id.tvWifiStatus)

        viewHome = findViewById(R.id.viewHome)
        viewApps = findViewById(R.id.viewApps)
        viewSearch = findViewById(R.id.viewSearch)
        viewSettings = findViewById(R.id.viewSettings)

        prayerBarCard = findViewById(R.id.prayerBarCard)
        tvPrayerLocation = findViewById(R.id.tvPrayerLocation)
        tvHijriDate = findViewById(R.id.tvHijriDate)
        tvAdhanBadge = findViewById(R.id.tvAdhanBadge)
        tvNextPrayerCountdown = findViewById(R.id.tvNextPrayerCountdown)
        pillFajr = findViewById(R.id.pillFajr)
        pillDhuhr = findViewById(R.id.pillDhuhr)
        pillAsr = findViewById(R.id.pillAsr)
        pillMaghrib = findViewById(R.id.pillMaghrib)
        pillIsha = findViewById(R.id.pillIsha)
        tvTimeFajr = findViewById(R.id.tvTimeFajr)
        tvTimeDhuhr = findViewById(R.id.tvTimeDhuhr)
        tvTimeAsr = findViewById(R.id.tvTimeAsr)
        tvTimeMaghrib = findViewById(R.id.tvTimeMaghrib)
        tvTimeIsha = findViewById(R.id.tvTimeIsha)

        adhanOverlay = findViewById(R.id.adhanOverlay)
        tvAdhanOverlaySubtitle = findViewById(R.id.tvAdhanOverlaySubtitle)
        tvAdhanOverlayTitle = findViewById(R.id.tvAdhanOverlayTitle)
        tvAdhanOverlayCity = findViewById(R.id.tvAdhanOverlayCity)
        btnStopAdhan = findViewById(R.id.btnStopAdhan)

        heroCard = findViewById(R.id.heroCard)
        ivHeroBackdrop = findViewById(R.id.ivHeroBackdrop)
        tvHeroBadge = findViewById(R.id.tvHeroBadge)
        tvHeroTitle = findViewById(R.id.tvHeroTitle)
        tvHeroSubtitle = findViewById(R.id.tvHeroSubtitle)
        btnHeroPrimary = findViewById(R.id.btnHeroPrimary)
        btnHeroSecondary = findViewById(R.id.btnHeroSecondary)

        rvYourApps = findViewById(R.id.rvYourApps)
        sectionTrending = findViewById(R.id.sectionTrending)
        rvTrending = findViewById(R.id.rvTrending)
        sectionRecent = findViewById(R.id.sectionRecent)
        rvRecentApps = findViewById(R.id.rvRecentApps)
        tvAllAppsCount = findViewById(R.id.tvAllAppsCount)
        rvAllAppsGrid = findViewById(R.id.rvAllAppsGrid)

        etSearch = findViewById(R.id.etSearch)
        btnSearchYoutube = findViewById(R.id.btnSearchYoutube)
        rvSearchResults = findViewById(R.id.rvSearchResults)

        btnSelectRegion = findViewById(R.id.btnSelectRegion)
        btnToggleAutoBg = findViewById(R.id.btnToggleAutoBg)
        btnPreviewPrayerBg = findViewById(R.id.btnPreviewPrayerBg)
        btnAdhanMakkah = findViewById(R.id.btnAdhanMakkah)
        btnAdhanMadinah = findViewById(R.id.btnAdhanMadinah)
        btnAdhanOff = findViewById(R.id.btnAdhanOff)
        btnTestAdhan = findViewById(R.id.btnTestAdhan)
        etTmdbKey = findViewById(R.id.etTmdbKey)
    }

    private fun setupTabs() {
        val tabViews = listOf(
            tabSearch to Tab.SEARCH,
            tabHome to Tab.HOME,
            tabApps to Tab.APPS,
            tabSettings to Tab.SETTINGS
        )

        for ((view, tab) in tabViews) {
            view.setOnClickListener { switchTab(tab) }
            view.setOnFocusChangeListener { v, hasFocus ->
                val tv = v as TextView
                tv.setTextColor(if (hasFocus) Color.parseColor("#121417") else Color.parseColor("#E8EAED"))
                if (hasFocus && currentTab != tab) {
                    switchTab(tab)
                }
            }
        }

        val buttons = listOf(
            btnHeroPrimary,
            btnHeroSecondary,
            btnSearchYoutube,
            btnStopAdhan,
            findViewById<TextView>(R.id.btnSaveTmdb)
        )
        for (btn in buttons) {
            btn.setOnFocusChangeListener { v, hasFocus ->
                (v as TextView).setTextColor(if (hasFocus) Color.parseColor("#121417") else Color.WHITE)
            }
        }

        prayerBarCard.setOnClickListener {
            showRegionPickerDialog()
        }

        btnHeroPrimary.setOnClickListener {
            val media = activeHeroMedia
            if (media != null) {
                openYoutubeSearch("${media.title} official trailer")
            } else {
                switchTab(Tab.APPS)
                rvAllAppsGrid.requestFocus()
            }
        }

        btnHeroSecondary.setOnClickListener {
            if (activeHeroMedia != null) {
                switchTab(Tab.APPS)
                rvAllAppsGrid.requestFocus()
            } else {
                openSystemSettings()
            }
        }
    }

    private fun switchTab(tab: Tab) {
        currentTab = tab
        viewHome.visibility = if (tab == Tab.HOME) View.VISIBLE else View.GONE
        viewApps.visibility = if (tab == Tab.APPS) View.VISIBLE else View.GONE
        viewSearch.visibility = if (tab == Tab.SEARCH) View.VISIBLE else View.GONE
        viewSettings.visibility = if (tab == Tab.SETTINGS) View.VISIBLE else View.GONE

        tabHome.isSelected = (tab == Tab.HOME)
        tabApps.isSelected = (tab == Tab.APPS)
        tabSearch.isSelected = (tab == Tab.SEARCH)
        tabSettings.isSelected = (tab == Tab.SETTINGS)
    }

    private fun setupRecyclers() {
        yourAppsAdapter = AppAdapter(::launchApp, ::showAppOptionsDialog)
        recentAppsAdapter = AppAdapter(::launchApp, ::showAppOptionsDialog)
        allAppsAdapter = AppAdapter(::launchApp, ::showAppOptionsDialog)
        searchAdapter = AppAdapter(::launchApp, ::showAppOptionsDialog)

        rvYourApps.layoutManager = LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)
        rvYourApps.adapter = yourAppsAdapter

        rvRecentApps.layoutManager = LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)
        rvRecentApps.adapter = recentAppsAdapter

        rvAllAppsGrid.layoutManager = GridLayoutManager(this, 5)
        rvAllAppsGrid.adapter = allAppsAdapter

        rvSearchResults.layoutManager = GridLayoutManager(this, 5)
        rvSearchResults.adapter = searchAdapter

        movieAdapter = MovieAdapter(
            scope = scope,
            onFocused = { media -> updateHeroWithMedia(media) },
            onClick = { media -> openYoutubeSearch("${media.title} official trailer") }
        )
        rvTrending.layoutManager = LinearLayoutManager(this, LinearLayoutManager.HORIZONTAL, false)
        rvTrending.adapter = movieAdapter
    }

    private fun setupSearch() {
        etSearch.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                filterSearch(s?.toString().orEmpty())
            }
            override fun afterTextChanged(s: Editable?) {}
        })

        etSearch.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                val query = etSearch.text.toString().trim()
                if (query.isNotEmpty()) openYoutubeSearch(query)
                true
            } else false
        }

        btnSearchYoutube.setOnClickListener {
            val query = etSearch.text.toString().trim()
            if (query.isNotEmpty()) {
                openYoutubeSearch(query)
            } else {
                Toast.makeText(this, "اكتب كلمة للبحث في YouTube", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun filterSearch(query: String) {
        val q = query.trim().lowercase()
        val filtered = if (q.isEmpty()) allApps else {
            allApps.filter {
                it.label.lowercase().contains(q) || it.packageName.lowercase().contains(q)
            }
        }
        searchAdapter.submitList(filtered)
    }

    private fun setupSettings() {
        etTmdbKey.setText(prefs.getTmdbApiKey())
        refreshPrayerSettingsUi()

        btnSelectRegion.setOnClickListener { showRegionPickerDialog() }

        btnToggleAutoBg.setOnClickListener {
            val newState = !prefs.isAutoPrayerBgEnabled()
            prefs.setAutoPrayerBgEnabled(newState)
            refreshPrayerSettingsUi()
            lastAppliedPrayerBg = null
            applyBackgroundForCurrentMode()
            Toast.makeText(
                this,
                if (newState) "تم تفعيل تغيير الخلفية تلقائياً مع كل صلاة" else "تم إيقاف التغيير التلقائي للخلفية",
                Toast.LENGTH_SHORT
            ).show()
        }

        btnPreviewPrayerBg.setOnClickListener {
            val allTypes = PrayerType.values()
            val target = allTypes[previewBgIndex % allTypes.size]
            previewBgIndex++
            applyPrayerBackground(target)
            Toast.makeText(this, "معاينة خلفية وقت صلاة ${target.arabicName}", Toast.LENGTH_SHORT).show()
        }

        btnAdhanMakkah.setOnClickListener { selectAdhanMode("makkah") }
        btnAdhanMadinah.setOnClickListener { selectAdhanMode("madinah") }
        btnAdhanOff.setOnClickListener { selectAdhanMode("off") }

        btnTestAdhan.setOnClickListener {
            val mode = prefs.getAdhanMode()
            if (mode == "off") {
                Toast.makeText(this, "اختر أذان الحرم المكي أو المدني أولاً", Toast.LENGTH_SHORT).show()
            } else {
                val period = currentPrayerSchedule?.let {
                    PrayerTimesManager.getCurrentPrayerPeriod(it, PrayerTimesManager.nowMinutes())
                } ?: PrayerType.MAGHRIB
                triggerAdhanAlert(period, isTest = true)
            }
        }

        findViewById<View>(R.id.btnThemeClassic).setOnClickListener { saveManualTheme("classic") }
        findViewById<View>(R.id.btnThemeMidnight).setOnClickListener { saveManualTheme("midnight") }
        findViewById<View>(R.id.btnThemePurple).setOnClickListener { saveManualTheme("purple") }
        findViewById<View>(R.id.btnThemeCinema).setOnClickListener { saveManualTheme("cinema") }
        findViewById<View>(R.id.btnThemeAmoled).setOnClickListener { saveManualTheme("amoled") }

        findViewById<View>(R.id.btnSaveTmdb).setOnClickListener {
            val key = etTmdbKey.text.toString().trim()
            prefs.setTmdbApiKey(key)
            Toast.makeText(this, "تم الحفظ، جارٍ التحديث...", Toast.LENGTH_SHORT).show()
            loadTrendingMedia()
        }

        findViewById<View>(R.id.btnAndroidSettings).setOnClickListener { openSystemSettings() }
        findViewById<View>(R.id.btnWifiSettings).setOnClickListener {
            try {
                startActivity(Intent(Settings.ACTION_WIFI_SETTINGS))
            } catch (_: Exception) {
                openSystemSettings()
            }
        }
        findViewById<View>(R.id.btnDefaultHome).setOnClickListener {
            try {
                startActivity(Intent(Settings.ACTION_HOME_SETTINGS))
            } catch (_: Exception) {
                openSystemSettings()
            }
        }
        findViewById<View>(R.id.btnManageHidden).setOnClickListener {
            showHiddenAppsDialog()
        }
    }

    private fun setupAdhanOverlay() {
        btnStopAdhan.setOnClickListener { dismissAdhanOverlay() }
    }

    private fun selectAdhanMode(mode: String) {
        prefs.setAdhanMode(mode)
        refreshPrayerSettingsUi()
        val msg = when (mode) {
            "makkah" -> "تم اختيار أذان الحرم المكي"
            "madinah" -> "تم اختيار أذان الحرم المدني"
            else -> "تم إيقاف صوت الأذان"
        }
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
    }

    private fun refreshPrayerSettingsUi() {
        btnSelectRegion.text = "تحديد المنطقة: ${prefs.getCityAr()}"
        val autoBg = prefs.isAutoPrayerBgEnabled()
        btnToggleAutoBg.text = if (autoBg) "خلفية تلقائية للصلاة: مفعّل" else "خلفية تلقائية للصلاة: متوقف"
        btnToggleAutoBg.isSelected = autoBg

        val mode = prefs.getAdhanMode()
        btnAdhanMakkah.isSelected = (mode == "makkah")
        btnAdhanMadinah.isSelected = (mode == "madinah")
        btnAdhanOff.isSelected = (mode == "off")

        tvAdhanBadge.text = when (mode) {
            "makkah" -> "أذان الحرم المكي"
            "madinah" -> "أذان الحرم المدني"
            else -> "الأذان متوقف"
        }
    }

    private fun showRegionPickerDialog() {
        val presets = PrayerTimesManager.PRESET_CITIES
        val labels = presets.map { it.nameAr }.toMutableList()
        labels.add("+ إدخال مدينة ودولة أخرى يدوياً...")

        AlertDialog.Builder(this, R.style.GTVDialogTheme)
            .setTitle("اختر منطقتك لتحديث مواقيت الصلاة تلقائياً")
            .setItems(labels.toTypedArray()) { _, which ->
                if (which < presets.size) {
                    val chosen = presets[which]
                    prefs.setRegion(chosen.nameAr, chosen.cityEn, chosen.countryEn)
                    refreshPrayerSettingsUi()
                    loadPrayerTimes(forceRefresh = true)
                    Toast.makeText(this, "تم تحديث المنطقة إلى ${chosen.nameAr}", Toast.LENGTH_SHORT).show()
                } else {
                    showCustomCityDialog()
                }
            }
            .setNegativeButton("إلغاء", null)
            .show()
    }

    private fun showCustomCityDialog() {
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 24, 40, 12)
        }
        val etCity = EditText(this).apply {
            hint = "اسم المدينة بالإنجليزية (مثلاً: Al Ghat أو Abha)"
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#9AA5B4"))
            setText(prefs.getCityEn())
        }
        val etCountry = EditText(this).apply {
            hint = "اسم الدولة بالإنجليزية (مثلاً: Saudi Arabia)"
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#9AA5B4"))
            setText(prefs.getCountryEn())
        }
        val etDisplay = EditText(this).apply {
            hint = "الاسم الظاهر بالعربية (مثلاً: الغاط)"
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#9AA5B4"))
            setText(prefs.getCityAr())
        }
        layout.addView(etDisplay)
        layout.addView(etCity)
        layout.addView(etCountry)

        AlertDialog.Builder(this, R.style.GTVDialogTheme)
            .setTitle("إدخال منطقة مخصصة")
            .setView(layout)
            .setPositiveButton("حفظ وتحديث") { _, _ ->
                val cityEn = etCity.text.toString().trim()
                val countryEn = etCountry.text.toString().trim().ifEmpty { "Saudi Arabia" }
                val displayAr = etDisplay.text.toString().trim().ifEmpty { cityEn }
                if (cityEn.isNotEmpty()) {
                    prefs.setRegion(displayAr, cityEn, countryEn)
                    refreshPrayerSettingsUi()
                    loadPrayerTimes(forceRefresh = true)
                    Toast.makeText(this, "جارٍ جلب مواقيت $displayAr...", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("إلغاء", null)
            .show()
    }

    private fun loadPrayerTimes(forceRefresh: Boolean) {
        tvNextPrayerCountdown.text = "جارٍ تحديث المواقيت..."
        scope.launch {
            val schedule = PrayerTimesManager.getTodaySchedule(prefs, forceRefresh)
            currentPrayerSchedule = schedule
            renderPrayerTimesBar(schedule)
            lastAppliedPrayerBg = null
            updatePrayerStateAndCheckAdhan()
        }
    }

    private fun renderPrayerTimesBar(schedule: PrayerSchedule) {
        tvPrayerLocation.text = "مواقيت الصلاة • ${schedule.cityDisplay}"
        tvHijriDate.text = schedule.hijriDate
        tvTimeFajr.text = PrayerTimesManager.format12HourArabic(schedule.fajr)
        tvTimeDhuhr.text = PrayerTimesManager.format12HourArabic(schedule.dhuhr)
        tvTimeAsr.text = PrayerTimesManager.format12HourArabic(schedule.asr)
        tvTimeMaghrib.text = PrayerTimesManager.format12HourArabic(schedule.maghrib)
        tvTimeIsha.text = PrayerTimesManager.format12HourArabic(schedule.isha)
    }

    private fun updatePrayerStateAndCheckAdhan() {
        val schedule = currentPrayerSchedule ?: return

        // Midnight auto-refresh for new day
        if (schedule.dateKey != PrayerTimesManager.todayDateKey()) {
            loadPrayerTimes(forceRefresh = true)
            return
        }

        val nowMin = PrayerTimesManager.nowMinutes()
        val currentPeriod = PrayerTimesManager.getCurrentPrayerPeriod(schedule, nowMin)
        val (nextPrayer, remainingMin) = PrayerTimesManager.getNextPrayer(schedule, nowMin)

        tvNextPrayerCountdown.text =
            "الصلاة القادمة: ${nextPrayer.arabicName} (${PrayerTimesManager.formatCountdownArabic(remainingMin)})"

        // Highlight pills: next prayer gold, current prayer soft blue
        val pills = mapOf(
            PrayerType.FAJR to pillFajr,
            PrayerType.DHUHR to pillDhuhr,
            PrayerType.ASR to pillAsr,
            PrayerType.MAGHRIB to pillMaghrib,
            PrayerType.ISHA to pillIsha
        )
        for ((type, pill) in pills) {
            val bgRes = when {
                type == nextPrayer -> R.drawable.bg_prayer_pill_next
                type == currentPeriod -> R.drawable.bg_prayer_pill_current
                else -> R.drawable.bg_prayer_pill_normal
            }
            pill.setBackgroundResource(bgRes)
        }

        // Dynamic background update whenever a new prayer period starts
        if (prefs.isAutoPrayerBgEnabled() && lastAppliedPrayerBg != currentPeriod) {
            lastAppliedPrayerBg = currentPeriod
            applyPrayerBackground(currentPeriod)
        }

        // Check if a prayer time has just entered right now
        val exactNow = PrayerTimesManager.findExactPrayerNow(schedule, nowMin)
        if (exactNow != null) {
            val triggerKey = "${schedule.dateKey}_${exactNow.key}"
            if (prefs.getLastAdhanTriggered() != triggerKey) {
                prefs.setLastAdhanTriggered(triggerKey)
                if (prefs.isAutoPrayerBgEnabled()) {
                    lastAppliedPrayerBg = exactNow
                    applyPrayerBackground(exactNow)
                }
                if (prefs.getAdhanMode() != "off") {
                    triggerAdhanAlert(exactNow, isTest = false)
                }
            }
        }
    }

    private fun triggerAdhanAlert(prayer: PrayerType, isTest: Boolean) {
        val mode = prefs.getAdhanMode()
        val mosqueName = if (mode == "madinah") "أذان الحرم المدني" else "أذان الحرم المكي"
        tvAdhanOverlaySubtitle.text = if (isTest) "تجربة — $mosqueName" else mosqueName
        tvAdhanOverlayTitle.text = "حان الآن موعد أذان ${prayer.arabicName}"
        tvAdhanOverlayCity.text = "حسب التوقيت المحلي لمدينة ${prefs.getCityAr()}"
        adhanOverlay.visibility = View.VISIBLE
        btnStopAdhan.requestFocus()

        adhanPlayer.play(mode) {
            runOnUiThread {
                adhanOverlay.visibility = View.GONE
            }
        }
    }

    private fun dismissAdhanOverlay() {
        adhanPlayer.stop()
        adhanOverlay.visibility = View.GONE
        tabHome.requestFocus()
    }

    private fun saveManualTheme(name: String) {
        prefs.setAutoPrayerBgEnabled(false)
        prefs.setTheme(name)
        refreshPrayerSettingsUi()
        applyManualTheme(name)
        Toast.makeText(this, "تم تغيير المظهر وإيقاف التغيير التلقائي للخلفية", Toast.LENGTH_SHORT).show()
    }

    private fun applyBackgroundForCurrentMode() {
        if (prefs.isAutoPrayerBgEnabled()) {
            val schedule = currentPrayerSchedule
            val period = if (schedule != null) {
                PrayerTimesManager.getCurrentPrayerPeriod(schedule, PrayerTimesManager.nowMinutes())
            } else {
                val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
                when (h) {
                    in 4..11 -> PrayerType.FAJR
                    in 12..14 -> PrayerType.DHUHR
                    in 15..17 -> PrayerType.ASR
                    in 18..19 -> PrayerType.MAGHRIB
                    else -> PrayerType.ISHA
                }
            }
            lastAppliedPrayerBg = period
            applyPrayerBackground(period)
        } else {
            applyManualTheme(prefs.getTheme())
        }
    }

    private fun applyPrayerBackground(prayer: PrayerType) {
        val resId = when (prayer) {
            PrayerType.FAJR -> R.drawable.bg_prayer_fajr
            PrayerType.DHUHR -> R.drawable.bg_prayer_dhuhr
            PrayerType.ASR -> R.drawable.bg_prayer_asr
            PrayerType.MAGHRIB -> R.drawable.bg_prayer_maghrib
            PrayerType.ISHA -> R.drawable.bg_prayer_isha
        }
        rootFrame.setBackgroundResource(resId)
    }

    private fun applyManualTheme(name: String) {
        val resId = when (name) {
            "midnight" -> R.drawable.bg_theme_midnight
            "purple" -> R.drawable.bg_theme_purple
            "cinema" -> R.drawable.bg_theme_cinema
            "amoled" -> R.drawable.bg_theme_amoled
            else -> R.drawable.bg_theme_classic
        }
        rootFrame.setBackgroundResource(resId)
    }

    private fun setupBackNavigation() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (adhanOverlay.visibility == View.VISIBLE) {
                    dismissAdhanOverlay()
                } else if (currentTab != Tab.HOME) {
                    switchTab(Tab.HOME)
                    tabHome.requestFocus()
                }
            }
        })
    }

    private fun refreshApps() {
        scope.launch {
            val loaded = withContext(Dispatchers.IO) { appRepo.loadAllApps(false) }
            allApps = loaded
            yourAppsAdapter.submitList(loaded.take(18))
            allAppsAdapter.submitList(loaded)
            tvAllAppsCount.text = "جميع التطبيقات (${loaded.size})"
            filterSearch(etSearch.text?.toString().orEmpty())

            val recentPkgs = prefs.getRecentPackages()
            val recentList = recentPkgs.mapNotNull { pkg -> loaded.find { it.packageName == pkg } }
            if (recentList.isNotEmpty()) {
                sectionRecent.visibility = View.VISIBLE
                recentAppsAdapter.submitList(recentList)
            } else {
                sectionRecent.visibility = View.GONE
            }

            if (activeHeroMedia == null) {
                setDefaultHero()
            }
        }
    }

    private fun setDefaultHero() {
        val hour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        val greeting = when (hour) {
            in 5..11 -> "صباح الخير"
            in 12..17 -> "طاب يومك"
            else -> "مساء الخير"
        }
        val dateText = SimpleDateFormat("EEEE، d MMMM yyyy", Locale("ar")).format(Date())
        tvHeroBadge.text = "GTV HOME • ${allApps.size} تطبيق متاح"
        tvHeroTitle.text = "$greeting — $dateText"
        tvHeroSubtitle.text = getString(R.string.hero_default_subtitle)
        btnHeroPrimary.text = getString(R.string.open_all_apps)
        btnHeroSecondary.text = getString(R.string.open_settings)
        ivHeroBackdrop.setImageDrawable(null)
    }

    private fun loadTrendingMedia() {
        val key = prefs.getTmdbApiKey()
        if (key.isBlank()) {
            activeHeroMedia = null
            sectionTrending.visibility = View.GONE
            setDefaultHero()
            return
        }

        scope.launch {
            val trending = TmdbClient.fetchTrending(key)
            if (trending.isNotEmpty()) {
                sectionTrending.visibility = View.VISIBLE
                movieAdapter.submitList(trending)
                updateHeroWithMedia(trending.first())
            } else {
                activeHeroMedia = null
                sectionTrending.visibility = View.GONE
                setDefaultHero()
            }
        }
    }

    private fun updateHeroWithMedia(media: MediaItem) {
        activeHeroMedia = media
        val typeAr = if (media.mediaType == "tv") "مسلسل رائج" else "فيلم رائج"
        val ratingStr = String.format(Locale.US, "%.1f", media.rating)
        tvHeroBadge.text = "$typeAr • ★ $ratingStr ${if (media.year.isNotBlank()) "• ${media.year}" else ""}"
        tvHeroTitle.text = media.title
        tvHeroSubtitle.text = media.overview
        btnHeroPrimary.text = getString(R.string.watch_trailer)
        btnHeroSecondary.text = getString(R.string.open_all_apps)
        SimpleImageLoader.load(scope, media.backdropUrl, ivHeroBackdrop)
    }

    private fun launchApp(app: AppItem) {
        val intent = appRepo.getLaunchIntent(app.packageName)
        if (intent != null) {
            prefs.recordLaunch(app.packageName)
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            try {
                startActivity(intent)
            } catch (_: Exception) {
                Toast.makeText(this, "تعذّر فتح ${app.label}", Toast.LENGTH_SHORT).show()
            }
        } else {
            Toast.makeText(this, "التطبيق لا يدعم التشغيل المباشر", Toast.LENGTH_SHORT).show()
        }
    }

    private fun showAppOptionsDialog(app: AppItem) {
        val pinLabel = if (app.isPinned) "إزالة التثبيت من البداية" else "تثبيت في بداية صف تطبيقاتك"
        val options = arrayOf(
            "فتح التطبيق",
            pinLabel,
            "إخفاء التطبيق من الواجهة",
            "معلومات التطبيق",
            "إلغاء تثبيت التطبيق"
        )

        AlertDialog.Builder(this, R.style.GTVDialogTheme)
            .setTitle(app.label)
            .setItems(options) { _, which ->
                when (which) {
                    0 -> launchApp(app)
                    1 -> {
                        val pinned = prefs.togglePinned(app.packageName)
                        Toast.makeText(
                            this,
                            if (pinned) "تم تثبيت ${app.label}" else "تمت إزالة التثبيت",
                            Toast.LENGTH_SHORT
                        ).show()
                        refreshApps()
                    }
                    2 -> {
                        prefs.hidePackage(app.packageName)
                        Toast.makeText(this, "تم إخفاء ${app.label}", Toast.LENGTH_SHORT).show()
                        refreshApps()
                    }
                    3 -> {
                        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                            data = Uri.parse("package:${app.packageName}")
                        }
                        startActivity(intent)
                    }
                    4 -> {
                        val intent = Intent(Intent.ACTION_DELETE).apply {
                            data = Uri.parse("package:${app.packageName}")
                        }
                        startActivity(intent)
                    }
                }
            }
            .show()
    }

    private fun showHiddenAppsDialog() {
        val hiddenPkgs = prefs.getHiddenPackages()
        if (hiddenPkgs.isEmpty()) {
            Toast.makeText(this, "لا توجد تطبيقات مخفية حالياً", Toast.LENGTH_SHORT).show()
            return
        }
        val list = hiddenPkgs.toList()
        val pm = packageManager
        val labels = list.map { pkg ->
            try {
                pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
            } catch (_: Exception) {
                pkg
            }
        }.toTypedArray()

        AlertDialog.Builder(this, R.style.GTVDialogTheme)
            .setTitle("اضغط على التطبيق لإظهاره مجدداً")
            .setItems(labels) { _, which ->
                prefs.unhidePackage(list[which])
                Toast.makeText(this, "تمت استعادة ${labels[which]}", Toast.LENGTH_SHORT).show()
                refreshApps()
            }
            .setPositiveButton("إظهار الكل") { _, _ ->
                prefs.clearHiddenPackages()
                refreshApps()
            }
            .setNegativeButton("إغلاق", null)
            .show()
    }

    private fun openYoutubeSearch(query: String) {
        val uri = Uri.parse("https://www.youtube.com/results?search_query=${Uri.encode(query)}")
        val intent = Intent(Intent.ACTION_VIEW, uri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            startActivity(intent)
        } catch (_: Exception) {
            Toast.makeText(this, "تعذّر فتح YouTube", Toast.LENGTH_SHORT).show()
        }
    }

    private fun openSystemSettings() {
        try {
            startActivity(Intent(Settings.ACTION_SETTINGS))
        } catch (_: Exception) {
            Toast.makeText(this, "تعذّر فتح إعدادات النظام", Toast.LENGTH_SHORT).show()
        }
    }

    private fun updateClockAndNetwork() {
        tvClock.text = SimpleDateFormat("hh:mm a", Locale("ar")).format(Date())
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val connected = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            val caps = cm.getNetworkCapabilities(cm.activeNetwork)
            caps != null && (
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                    caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
                )
        } else {
            @Suppress("DEPRECATION")
            cm.activeNetworkInfo?.isConnected == true
        }
        tvWifiStatus.text = if (connected) "متصل بالشبكة" else "غير متصل"
        tvWifiStatus.setTextColor(
            if (connected) Color.parseColor("#81C995") else Color.parseColor("#F28B82")
        )
    }
}
