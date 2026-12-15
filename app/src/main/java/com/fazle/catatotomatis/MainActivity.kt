package com.fazle.catatotomatis

import android.Manifest
import android.app.Activity
import android.content.ContentValues
import android.content.pm.PackageManager
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.provider.Settings
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Toast
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import kotlin.math.abs

class MainActivity : Activity() {

    enum class Tab { HOME, TX, BUDGET, ASSET, MORE }

    sealed class Sub {
        object Pending : Sub()
        object Calendar : Sub()
        object Setup : Sub()
        data class Detail(val id: Long) : Sub()
        data class DebtDetail(val id: Long) : Sub()
        data class AssetDetail(val id: Long) : Sub()
    }

    lateinit var db: Db
    lateinit var prefs: Prefs

    // ---- state layar ----
    var tab = Tab.HOME
    val stack = ArrayList<Sub>()
    var month: YearMonth = YearMonth.now()
    var hidden = false
    var txFilter = "semua"
    var txQuery = ""
    var calDay: LocalDate = LocalDate.now()
    val pendingSel = LinkedHashSet<Long>()
    var pendingMenu: Long? = null
    var detailRawOpen = false
    var assetTab = "aset" // aset | hutang
    var payOpen = false

    private lateinit var screenHost: FrameLayout
    private lateinit var snackHost: FrameLayout
    private val scrolls = HashMap<String, Int>()
    private var currentKey = ""
    var currentScroll: ScrollView? = null
    val handler = Handler(Looper.getMainLooper())

    private var unlocked = false
    private var prompting = false
    private var stoppedAt = 0L

    private val months = listOf("Januari", "Februari", "Maret", "April", "Mei", "Juni", "Juli", "Agustus", "September", "Oktober", "November", "Desember")
    private val monthsShort = listOf("Jan", "Feb", "Mar", "Apr", "Mei", "Jun", "Jul", "Agu", "Sep", "Okt", "Nov", "Des")
    private val dayNames = listOf("Senin", "Selasa", "Rabu", "Kamis", "Jumat", "Sabtu", "Minggu")

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        db = Db.get(this)
        prefs = Prefs(this)
        hidden = prefs.hideAmounts
        window.statusBarColor = C.BG
        window.navigationBarColor = C.SURFACE
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        screenHost = FrameLayout(this)
        snackHost = FrameLayout(this)
        setContentView(FrameLayout(this).apply {
            setBackgroundColor(C.BG)
            addView(screenHost, FrameLayout.LayoutParams(MATCH, MATCH))
            addView(snackHost, FrameLayout.LayoutParams(MATCH, MATCH))
        })
        snackHost.isClickable = false
        if (!listenerEnabled() && !prefs.setupSeen) stack.add(Sub.Setup)
        handleIntent(intent)
        Reminders.schedule(this)
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIntent(intent)
    }

    /** Dibuka dari notifikasi: pengingat → tab Aset (hutang), transaksi → detailnya, "perlu dicek" → antreannya. */
    private fun handleIntent(i: android.content.Intent?) {
        i ?: return
        val txId = i.getStringExtra(EXTRA_TX)?.toLongOrNull()
        when {
            i.getStringExtra(EXTRA_TAB) == "ASSET" -> {
                stack.removeAll { it != Sub.Setup }
                tab = Tab.ASSET
                assetTab = "hutang"
            }
            i.getStringExtra(EXTRA_TAB) == "PENDING" -> {
                stack.clear(); tab = Tab.HOME; stack.add(Sub.Pending)
            }
            txId != null && db.transaction(txId) != null -> {
                stack.clear(); tab = Tab.HOME; stack.add(Sub.Detail(txId))
            }
        }
        i.removeExtra(EXTRA_TAB); i.removeExtra(EXTRA_TX) // jangan diulang saat layar diputar
    }

    override fun onStart() {
        super.onStart()
        if (stoppedAt > 0 && System.currentTimeMillis() - stoppedAt > 60_000) unlocked = false
    }

    override fun onResume() {
        super.onResume()
        Db.onChange = { render() }
        ensureListener()
        render()
    }

    override fun onPause() {
        super.onPause()
        Db.onChange = null
    }

    override fun onStop() {
        super.onStop()
        stoppedAt = System.currentTimeMillis()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        render()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        when {
            stack.isNotEmpty() -> back()
            tab != Tab.HOME -> { tab = Tab.HOME; render() }
            else -> @Suppress("DEPRECATION") super.onBackPressed()
        }
    }

    // ------------------------------------------------------------------ navigasi
    fun open(s: Sub) {
        stack.add(s)
        scrolls.remove(keyOf(s))
        detailRawOpen = false
        payOpen = false
        render()
    }

    fun back() {
        if (stack.isNotEmpty()) stack.removeAt(stack.size - 1)
        render()
    }

    fun goTab(t: Tab) {
        stack.clear()
        tab = t
        render()
    }

    private fun keyOf(s: Sub?): String = when (s) {
        null -> "tab-$tab"
        is Sub.Detail -> "detail-${s.id}"
        is Sub.DebtDetail -> "debt-${s.id}"
        is Sub.AssetDetail -> "asset-${s.id}"
        else -> s.javaClass.simpleName
    }

    fun render() {
        if (prefs.lock && !unlocked) { showLock(); return }
        currentScroll?.let { scrolls[currentKey] = it.scrollY }
        currentScroll = null
        screenHost.removeAllViews()
        val sub = stack.lastOrNull()
        val view = when (sub) {
            Sub.Pending -> pendingScreen()
            Sub.Calendar -> calendarScreen()
            Sub.Setup -> setupScreen()
            is Sub.Detail -> detailScreen(sub.id)
            is Sub.DebtDetail -> debtDetailScreen(sub.id)
            is Sub.AssetDetail -> assetDetailScreen(sub.id)
            null -> when (tab) {
                Tab.HOME -> tabFrame(homeScreen(), fab = true)
                Tab.TX -> tabFrame(txScreen(), fab = true)
                Tab.BUDGET -> tabFrame(budgetScreen(), fab = false)
                Tab.ASSET -> tabFrame(assetScreen(), fab = false, extFab = if (assetTab == "aset") "Tambah aset" else "Catat hutang")
                Tab.MORE -> tabFrame(moreScreen(), fab = false)
            }
        }
        currentKey = keyOf(sub)
        screenHost.addView(view, FrameLayout.LayoutParams(MATCH, MATCH))
        val y = scrolls[currentKey] ?: 0
        currentScroll?.let { sv -> if (y > 0) sv.post { sv.scrollTo(0, y) } }
    }

    /** ScrollView yang posisi gulirnya diingat saat layar dirender ulang. */
    fun scroller(content: View): ScrollView = ScrollView(this).apply {
        isFillViewport = true
        addView(content)
        currentScroll = this
    }

    private fun tabFrame(content: View, fab: Boolean, extFab: String? = null): View = FrameLayout(this).apply {
        addView(content, FrameLayout.LayoutParams(MATCH, MATCH))
        if (extFab != null) {
            addView(hbox(8, Gravity.CENTER) {
                background = round(C.PRIMARY, 18)
                elevation = dp(6).toFloat()
                pad(14, 0, 18, 0)
                addView(icon(R.drawable.ic_plus, C.SURFACE, 20))
                addView(text(extFab, 14f, 700, C.SURFACE))
                onTap(18, light = true) { if (assetTab == "aset") showAssetSheet(null) else showDebtSheet(null) }
            }.flp(WRAP, dp(52), Gravity.BOTTOM or Gravity.END, r = dp(20), b = dp(92)))
        }
        if (fab) {
            addView(FrameLayout(context).apply {
                background = round(C.PRIMARY, 18)
                elevation = dp(6).toFloat()
                contentDescription = "Tambah transaksi manual"
                addView(icon(R.drawable.ic_plus, C.SURFACE, 24).flp(dp(24), dp(24), Gravity.CENTER))
                onTap(18, light = true) { showAddSheet() }
            }.flp(dp(56), dp(56), Gravity.BOTTOM or Gravity.END, r = dp(20), b = dp(92)))
        }
        addView(bottomNav().flp(MATCH, dp(76), Gravity.BOTTOM))
    }

    private fun bottomNav(): View = LinearLayout(this).apply {
        setBackgroundColor(C.SURFACE)
        elevation = dp(2).toFloat()
        val items = listOf(
            Triple(Tab.HOME, "Beranda", R.drawable.ic_home), Triple(Tab.TX, "Transaksi", R.drawable.ic_list),
            Triple(Tab.BUDGET, "Anggaran", R.drawable.ic_wallet), Triple(Tab.ASSET, "Aset", R.drawable.ic_pie),
            Triple(Tab.MORE, "Lainnya", R.drawable.ic_settings),
        )
        for ((t, label, res) in items) {
            val on = t == tab
            val color = if (on) C.PRIMARY else C.MUTED
            addView(vbox(4) {
                gravity = Gravity.CENTER
                addView(FrameLayout(context).apply {
                    if (on) background = round(C.PRIMARY_SOFT, 999)
                    addView(icon(res, color, 22).flp(dp(22), dp(22), Gravity.CENTER))
                }.lp(dp(56), dp(30)))
                addView(text(label, 12f, if (on) 700 else 500, color).apply { gravity = Gravity.CENTER })
                contentDescription = label + if (on) ", halaman aktif" else ""
                onTap(0) { goTab(t) }
            }.lp(0, MATCH, 1f))
        }
    }

    // ------------------------------------------------------------------ geser ganti bulan
    private val swipe by lazy { GestureDetector(this, object : GestureDetector.SimpleOnGestureListener() {
        override fun onFling(e1: MotionEvent?, e2: MotionEvent, vx: Float, vy: Float): Boolean {
            if (stack.isNotEmpty() || (tab != Tab.HOME && tab != Tab.TX)) return false
            if (abs(vx) < 1200 || abs(vx) < abs(vy) * 1.8f) return false
            month = if (vx < 0) month.plusMonths(1) else month.minusMonths(1)
            render()
            return true
        }
    }) }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        swipe.onTouchEvent(ev)
        return super.dispatchTouchEvent(ev)
    }

    // ------------------------------------------------------------------ snackbar
    fun snack(msg: String, undo: (() -> Unit)? = null) {
        snackHost.removeAllViews()
        val bottom = if (stack.isEmpty()) 92 else if (stack.lastOrNull() == Sub.Pending) 84 else 16
        val bar = hbox(8) {
            background = round(C.INK, 14)
            elevation = dp(8).toFloat()
            pad(16, 4, 6, 4)
            minimumHeight = dp(52)
            addView(text(msg, 14f, 500, C.SURFACE).lp(0, WRAP, 1f))
            if (undo != null) addView(text("Batalkan", 14f, 700, C.MINT).apply {
                gravity = Gravity.CENTER
                pad(12, 0)
                onTap(10, light = true) { snackHost.removeAllViews(); undo() }
            }.lp(WRAP, dp(44)))
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        }
        snackHost.addView(bar, FrameLayout.LayoutParams(MATCH, WRAP, Gravity.BOTTOM).apply { setMargins(dp(16), 0, dp(16), dp(bottom)) })
        handler.removeCallbacksAndMessages("snack")
        handler.postAtTime({ snackHost.removeView(bar) }, "snack", android.os.SystemClock.uptimeMillis() + 5000)
    }

    // ------------------------------------------------------------------ kunci sidik jari
    fun canUseBiometric(): Boolean {
        val bm = getSystemService(BiometricManager::class.java) ?: return false
        return if (Build.VERSION.SDK_INT >= 30) {
            bm.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL) == BiometricManager.BIOMETRIC_SUCCESS
        } else {
            @Suppress("DEPRECATION")
            bm.canAuthenticate() == BiometricManager.BIOMETRIC_SUCCESS
        }
    }

    private fun showLock() {
        currentScroll = null
        screenHost.removeAllViews()
        screenHost.addView(vbox(16) {
            gravity = Gravity.CENTER
            pad(32)
            addView(FrameLayout(context).apply {
                background = round(C.HERO, 20)
                addView(icon(R.drawable.ic_lock, C.MINT, 30).flp(dp(30), dp(30), Gravity.CENTER))
            }.lp(dp(64), dp(64), gravity = Gravity.CENTER_HORIZONTAL))
            addView(text("CatatOtomatis terkunci", 20f, 800).apply { gravity = Gravity.CENTER })
            addView(text("Buka dengan sidik jari atau kunci layar HP.", 14f, 400, C.MUTED2).apply { gravity = Gravity.CENTER })
            addView(button("Buka kunci", Btn.PRIMARY, R.drawable.ic_fingerprint) { promptUnlock() }.lp(MATCH, dp(52)))
        }, FrameLayout.LayoutParams(MATCH, MATCH))
        promptUnlock()
    }

    private fun promptUnlock() {
        if (prompting) return
        if (!canUseBiometric()) { unlocked = true; render(); return } // tidak ada kunci layar: jangan sampai terkunci selamanya
        prompting = true
        val builder = BiometricPrompt.Builder(this).setTitle("Buka CatatOtomatis").setSubtitle("Data keuanganmu terkunci")
        if (Build.VERSION.SDK_INT >= 30) {
            builder.setAllowedAuthenticators(BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL)
        } else {
            @Suppress("DEPRECATION")
            builder.setDeviceCredentialAllowed(true)
        }
        builder.build().authenticate(CancellationSignal(), mainExecutor, object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
                prompting = false
                unlocked = true
                render()
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                prompting = false
            }
        })
    }

    fun markUnlocked() { unlocked = true }

    // ------------------------------------------------------------------ util
    fun listenerEnabled(): Boolean {
        val flat = Settings.Secure.getString(contentResolver, "enabled_notification_listeners") ?: return false
        return flat.split(":").any { it.startsWith("$packageName/") }
    }

    // ---- kesehatan layanan baca notifikasi ----
    private var rebindAt = 0L

    /** Akses aktif tapi layanannya tidak tersambung (mis. dimatikan penghemat baterai): minta sistem menyambungkan lagi. */
    private fun ensureListener() {
        if (!listenerEnabled() || NotifListener.instance != null) return
        rebindAt = System.currentTimeMillis()
        try {
            android.service.notification.NotificationListenerService.requestRebind(android.content.ComponentName(this, NotifListener::class.java))
        } catch (e: Exception) { /* sistem menolak; status "terhenti" akan tampil */ }
        handler.postDelayed({ render() }, 3000)
    }

    /** Akses aktif, sudah dicoba disambung ulang, tapi layanan tetap mati. */
    fun listenerStopped() = listenerEnabled() && NotifListener.instance == null && rebindAt > 0 &&
        System.currentTimeMillis() - rebindAt > 2500

    fun ignoringBattery() = getSystemService(android.os.PowerManager::class.java).isIgnoringBatteryOptimizations(packageName)

    /** Dialog sistem "izinkan jalan di latar belakang"; user yang memilih. */
    fun requestBatteryExemption() {
        try {
            startActivity(android.content.Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, android.net.Uri.parse("package:$packageName")))
        } catch (e: Exception) {
            startActivity(android.content.Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
        }
    }

    /** Perbaikan saat layanan terhenti: baterai dulu, lalu matikan-nyalakan akses. */
    fun fixListener() {
        if (!ignoringBattery()) { requestBatteryExemption(); return }
        toast("Matikan lalu nyalakan lagi akses untuk CatatOtomatis")
        startActivity(android.content.Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
    }

    /** "5 menit lalu", "3 jam lalu", "2 hari lalu". */
    fun ago(ms: Long): String {
        val min = (System.currentTimeMillis() - ms) / 60_000
        return when {
            min < 1 -> "baru saja"
            min < 60 -> "$min menit lalu"
            min < 60 * 24 -> "${min / 60} jam lalu"
            else -> "${min / (60 * 24)} hari lalu"
        }
    }

    fun notifPermissionGranted() = checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    /** Nominal dengan tanda; tertutup bila mode sembunyi aktif. */
    fun money(v: Long, sign: String = ""): String = if (hidden) "${sign}Rp•••••" else sign + Calc.rupiah(abs(v))

    fun signed(v: Long): String = money(v, if (v > 0) "+" else if (v < 0) "−" else "")

    fun monthTitle(m: YearMonth) = "${months[m.monthValue - 1]} ${m.year}"
    fun monthShort(m: YearMonth) = "${monthsShort[m.monthValue - 1]} ${m.year}"

    fun dayTitle(d: LocalDate): String {
        val today = LocalDate.now()
        val base = "${dayNames[d.dayOfWeek.value - 1]}, ${d.dayOfMonth} ${monthsShort[d.monthValue - 1]}"
        return when (d) {
            today -> "Hari ini, $base"
            today.minusDays(1) -> "Kemarin, $base"
            else -> base
        }
    }

    fun parseTime(iso: String): LocalDateTime? = try { LocalDateTime.parse(iso.take(19)) } catch (e: Exception) { null }

    fun hhmm(iso: String) = parseTime(iso)?.let { "%02d:%02d".format(it.hour, it.minute) } ?: ""

    fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_LONG).show()

    fun notifyAlerts(alerts: List<Alert>) = alerts.forEach { Notifier.budgetAlert(this, it) }

    fun exportCsv() {
        val name = "CatatOtomatis-${LocalDate.now()}.csv"
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, name)
            put(MediaStore.Downloads.MIME_TYPE, "text/csv")
            put(MediaStore.Downloads.RELATIVE_PATH, "Download/")
        }
        try {
            val uri = contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values) ?: error("gagal membuat file")
            contentResolver.openOutputStream(uri)!!.use { it.write(("﻿" + db.exportCsv()).toByteArray()) }
            snack("Tersimpan di Download/$name")
        } catch (e: Exception) {
            toast("Ekspor gagal: ${e.message}")
        }
    }

    companion object {
        const val EXTRA_TAB = "tab"
        const val EXTRA_TX = "tx"
    }
}
