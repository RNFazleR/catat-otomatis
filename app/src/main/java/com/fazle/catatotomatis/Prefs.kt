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
    var setupSeen: Boolean get() = bool("setup_seen", false); set(v) = put("setup_seen", v)

    /** Nama parser (mis. "dana") yang notifikasinya tidak dibaca. */
    var disabledSources: Set<String>
        get() = sp.getStringSet("disabled_sources", emptySet())!!.toSet()
        set(v) = sp.edit().putStringSet("disabled_sources", v).apply()
}
