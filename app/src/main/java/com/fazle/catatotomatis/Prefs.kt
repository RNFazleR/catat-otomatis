package com.fazle.catatotomatis

import android.content.Context

/** Pengaturan kecil di SharedPreferences (tetap di HP). */
class Prefs(ctx: Context) {
    private val sp = ctx.applicationContext.getSharedPreferences("catat", Context.MODE_PRIVATE)

    private fun bool(key: String, def: Boolean) = sp.getBoolean(key, def)
    private fun put(key: String, v: Boolean) = sp.edit().putBoolean(key, v).apply()

    var lock: Boolean get() = bool("lock", false); set(v) = put("lock", v)
    var hideAmounts: Boolean get() = bool("hide", false); set(v) = put("hide", v)
    var alerts: Boolean get() = bool("alerts", true); set(v) = put("alerts", v)
    /** Kabari setiap transaksi tercatat otomatis atau masuk "Perlu dicek". */
    var txNotif: Boolean get() = bool("tx_notif", true); set(v) = put("tx_notif", v)
    var setupSeen: Boolean get() = bool("setup_seen", false); set(v) = put("setup_seen", v)

    /** Tempat uang yang terakhir dipilih saat mencatat manual. */
    var lastAccount: String?
        get() = sp.getString("last_account", null)
        set(v) = sp.edit().putString("last_account", v).apply()

    /** Nama parser (mis. "dana") yang notifikasinya tidak dibaca. */
    var disabledSources: Set<String>
        get() = sp.getStringSet("disabled_sources", emptySet())!!.toSet()
        set(v) = sp.edit().putStringSet("disabled_sources", v).apply()

    /** Kapan & dari app mana notifikasi keuangan terakhir terbaca (untuk cek layanan masih jalan). */
    val lastReadMs: Long get() = sp.getLong("last_read_ms", 0)
    val lastReadPkg: String? get() = sp.getString("last_read_pkg", null)
    fun markRead(pkg: String) = sp.edit().putLong("last_read_ms", System.currentTimeMillis()).putString("last_read_pkg", pkg).apply()
}
