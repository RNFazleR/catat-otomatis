package com.fazle.catatotomatis

import android.app.AlertDialog
import android.app.Dialog
import android.graphics.drawable.ColorDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.TextView

// ===================================================================== Anggaran

fun MainActivity.budgetScreen(): View {
    val m = month.toString()
    val usages = db.budgetUsage(m)
    val total = usages.firstOrNull { it.categoryId == null }
    val col = vbox(14) { pad(20, 16, 20, 110) }
    col.addView(vbox(2) {
        addView(text(monthTitle(month), 13f, 500, C.MUTED))
        addView(text("Anggaran", 22f, 800))
    })

    col.addView(hbox(18) {
        background = round(C.SURFACE, 22)
        pad(18)
        val frac = total?.let { (it.percent / 100).toFloat() } ?: 0f
        val ringColor = when { frac >= 1f -> C.DANGER; frac >= 0.8f -> C.AMBER_BAR; else -> C.PRIMARY }
        addView(FrameLayout(context).apply {
            addView(RingView(context, frac, ringColor, C.PRIMARY_SOFT), FrameLayout.LayoutParams(MATCH, MATCH))
            addView(vbox {
                gravity = Gravity.CENTER
                addView(text(if (total == null) "–" else "${total.percent.toInt()}%", 22f, 800).apply { gravity = Gravity.CENTER })
                addView(text("terpakai", 11f, 400, C.MUTED).apply { gravity = Gravity.CENTER })
            }.flp(MATCH, MATCH, Gravity.CENTER))
        }.lp(dp(112), dp(112)))
        addView(vbox(6) {
            addView(text("Total sebulan", 13f, 400, C.MUTED))
            if (total == null) {
                addView(text("Belum diatur", 20f, 800))
                addView(text("Atur batas supaya ada sisa & jatah harian.", 13f, 400, C.MUTED2))
            } else {
                addView(text(money(total.limit), 22f, 800, lines = 1))
                addView(text((if (total.remaining < 0) "Melebihi batas " else "Sisa ") + money(kotlin.math.abs(total.remaining)), 13f, 600, if (total.remaining < 0) C.DANGER else C.PRIMARY))
            }
            addView(text(if (total == null) "Atur batas" else "Ubah batas", 13f, 600).apply {
                gravity = Gravity.CENTER
                background = round(C.SURFACE, 10, C.FIELD, 1)
                pad(12, 0)
                onTap(10) { budgetDialog(m, null, total?.limit) }
            }.lp(WRAP, dp(40)))
        }.lp(0, WRAP, 1f))
    })

    col.addView(hbox {
        addView(text("Per kategori", 16f, 700).lp(0, WRAP, 1f))
        addView(text("Pengingat di 80% & 100%", 12f, 400, C.MUTED))
    })

    val perCat = usages.filter { it.categoryId != null }
    if (perCat.isEmpty()) col.addView(text("Belum ada anggaran per kategori.", 14f, 400, C.MUTED))
    for (u in perCat) {
        val st = Style.cat(u.categoryName)
        val p = u.percent
        val (status, fg, bg, barColor) = when {
            p >= 100 -> Quad("Lewat batas", C.DANGER, C.DANGER_SOFT, C.DANGER)
            p >= 80 -> Quad("${p.toInt()}% terpakai", C.WARN_FG, C.WARN_BG, C.AMBER_BAR)
            else -> Quad("Aman", C.PRIMARY_DARK, C.PRIMARY_SOFT, C.PRIMARY)
        }
        col.addView(card(padDp = 14, radiusDp = 18, gapDp = 10) {
            addView(hbox(12) {
                addView(badge(st.ini, st.bg, st.fg, 36, 12))
                addView(vbox(2) {
                    addView(text(Style.title(u.categoryName), 15f, 700))
                    addView(text("${money(u.spent)} dari ${money(u.limit)}", 12f, 400, C.MUTED))
                }.lp(0, WRAP, 1f))
                addView(pill(status, bg, fg))
            })
            addView(bar((p / 100).toFloat(), barColor, C.DIVIDER, 8))
            val days = Calc.daysLeft(month, java.time.LocalDate.now())
            val left = when {
                u.remaining < 0 -> "Melebihi batas ${money(-u.remaining)}"
                days > 0 && month == java.time.YearMonth.now() -> "Sisa ${money(u.remaining)} · ${money(Calc.perDay(u.remaining, days))}/hari"
                else -> "Sisa ${money(u.remaining)}"
            }
            addView(text(left, 13f, 400, C.MUTED2))
            onTap(18) {
                AlertDialog.Builder(this@budgetScreen)
                    .setTitle("Anggaran ${Style.title(u.categoryName)}")
                    .setItems(arrayOf("Ubah batas", "Hapus anggaran")) { _, which ->
                        if (which == 0) budgetDialog(m, u.categoryId, u.limit) else {
                            db.deleteBudget(u.budgetId); snack("Anggaran ${Style.title(u.categoryName)} dihapus")
                        }
                    }.show()
            }
        })
    }

    col.addView(button("Tambah anggaran kategori", Btn.DASHED, R.drawable.ic_plus, 52) {
        val used = perCat.mapNotNull { it.categoryId }.toSet()
        val next = db.categories().firstOrNull { it.id !in used }?.id
        budgetDialog(m, next ?: db.categories().first().id, null)
    })
    col.addView(text("Kategori tanpa anggaran tetap dihitung di total.", 12f, 400, C.MUTED).apply { gravity = Gravity.CENTER })
    return scroller(col)
}

data class Quad(val a: String, val b: Int, val c: Int, val d: Int)

/** Dialog atur anggaran: pilih Total atau kategori, isi batas. */
fun MainActivity.budgetDialog(m: String, initialCat: Long?, initialLimit: Long?) {
    val cats = db.categories()
    var selected: Long? = initialCat
    val dialog = Dialog(this)
    val chips = ArrayList<Pair<Long?, TextView>>()
    val (amountBox, amount) = field("Batas per bulan (Rp)", initialLimit?.toString() ?: "", "Mis. 2000000", numeric = true)
    val content = vbox(16) {
        background = round(C.SURFACE, 24)
        pad(20)
        addView(text("Anggaran ${monthTitle(java.time.YearMonth.parse(m))}", 18f, 800))
        addView(text("Untuk", 13f, 600))
        val row = hbox(8) { pad(0, 2) }
        val options = listOf<Pair<Long?, String>>(null to "Total") + cats.map { it.id to Style.title(it.name) }
        for ((id, label) in options) {
            val c = chip(label, id == selected) {}
            c.setOnClickListener {
                selected = id
                chips.forEach { (cid, v) -> styleChip(v, cid == selected) }
            }
            chips += id to c
            row.addView(c)
        }
        addView(HorizontalScrollView(context).apply { isHorizontalScrollBarEnabled = false; addView(row) })
        addView(amountBox)
        addView(hbox(10) {
            addView(button("Batal", Btn.SECONDARY) { dialog.dismiss() }.lp(0, dp(48), 1f))
            addView(button("Simpan", Btn.PRIMARY) {
                val limit = amount.text.toString().filter { it.isDigit() }.toLongOrNull()
                if (limit == null || limit <= 0) { amount.error = "Isi nominal lebih dari 0"; return@button }
                db.upsertBudget(m, selected, limit)
                dialog.dismiss()
                snack("Anggaran disimpan")
            }.lp(0, dp(48), 1f))
        })
    }
    dialog.setContentView(content)
    dialog.window?.apply {
        setBackgroundDrawable(ColorDrawable(0))
        setLayout(resources.displayMetrics.widthPixels - dp(32), ViewGroup.LayoutParams.WRAP_CONTENT)
        setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE)
    }
    dialog.show()
    amount.requestFocus()
}

// ===================================================================== Lainnya

fun MainActivity.moreScreen(): View {
    val col = vbox(10) { pad(20, 20, 20, 110) }
    col.addView(text("Pengaturan", 22f, 800).apply { pad(0, 0, 0, 6) })

    fun section(title: String) = col.addView(text(title, 13f, 700, C.MUTED).apply { pad(4, 10, 4, 0) })
    fun switchRow(parent: android.widget.LinearLayout, label: String, desc: String?, on: Boolean, last: Boolean, change: (Boolean) -> Unit) {
        parent.addView(hbox(12) {
            pad(0, 8)
            minimumHeight = dp(56)
            addView(vbox(2) {
                addView(text(label, 15f, 600))
                desc?.let { addView(text(it, 12f, 400, C.MUTED)) }
            }.lp(0, WRAP, 1f))
            addView(switchView(on, label, change))
        })
        if (!last) parent.addView(divider())
    }

    section("Keamanan")
    col.addView(vbox {
        background = round(C.SURFACE, 18)
        pad(14, 0, 8, 0)
        switchRow(this, "Kunci dengan sidik jari", "Minta sidik jari atau PIN jika app ditinggal lebih dari 1 menit", prefs.lock, false) { v ->
            if (v && !canUseBiometric()) {
                toast("Atur sidik jari atau kunci layar di pengaturan HP dulu")
                render()
            } else {
                prefs.lock = v
                markUnlocked()
                snack(if (v) "Kunci sidik jari aktif" else "Kunci sidik jari mati")
            }
        }
        switchRow(this, "Sembunyikan nominal", "Nominal disembunyikan saat app dibuka", prefs.hideAmounts, false) { v ->
            prefs.hideAmounts = v; hidden = v
        }
        switchRow(this, "Pengingat anggaran", "Beri tahu saat terpakai 80% dan 100%", prefs.alerts, false) { v -> prefs.alerts = v }
        switchRow(this, "Beri tahu saat transaksi dicatat", "Juga saat ada transaksi yang perlu dicek", prefs.txNotif, true) { v -> prefs.txNotif = v }
    })

    section("Notifikasi")
    val enabled = listenerEnabled()
    col.addView(vbox {
        background = round(C.SURFACE, 18)
        pad(14, 0, 8, 0)
        addView(hbox(12) {
            minimumHeight = dp(56)
            addView(text("Akses baca notifikasi", 15f, 600).lp(0, WRAP, 1f))
            addView(if (enabled) pill("Aktif", C.PRIMARY_SOFT, C.PRIMARY_DARK) else pill("Belum aktif", C.DANGER_SOFT, C.DANGER))
            addView(icon(R.drawable.ic_chevron_right, C.MUTED, 18))
            onTap(12) { open(MainActivity.Sub.Setup) }
        })
        if (enabled) {
            addView(divider())
            val stopped = listenerStopped()
            addView(hbox(12) {
                pad(0, 10)
                minimumHeight = dp(56)
                addView(vbox(2) {
                    addView(text("Status pembacaan", 15f, 600))
                    val last = prefs.lastReadMs
                    val desc = when {
                        stopped -> "Terhenti. Ketuk untuk memperbaiki."
                        last == 0L -> "Belum ada notifikasi dari app keuangan sejak dipasang."
                        else -> "Terakhir membaca ${Sources.label(prefs.lastReadPkg)}, ${ago(last)}."
                    }
                    addView(text(desc, 12f, 400, if (stopped) C.DANGER else C.MUTED))
                }.lp(0, WRAP, 1f))
                addView(if (stopped) pill("Terhenti", C.DANGER_SOFT, C.DANGER) else pill("Berjalan", C.PRIMARY_SOFT, C.PRIMARY_DARK))
                if (stopped) onTap(12) { fixListener() }
            })
            if (!ignoringBattery()) {
                addView(divider())
                addView(hbox(12) {
                    pad(0, 10)
                    minimumHeight = dp(56)
                    addView(vbox(2) {
                        addView(text("Izinkan jalan di latar belakang", 15f, 600))
                        addView(text("Supaya penghemat baterai tidak menghentikan pembacaan notifikasi. Di Samsung, pastikan juga app ini tidak masuk daftar \"app tidur\".", 12f, 400, C.MUTED))
                    }.lp(0, WRAP, 1f))
                    addView(icon(R.drawable.ic_chevron_right, C.MUTED, 18))
                    onTap(12) { requestBatteryExemption() }
                })
            }
        }
        addView(divider())
        val disabled = prefs.disabledSources
        val on = Sources.LABELS.keys.count { it !in disabled }
        addView(vbox(2) {
            pad(0, 12, 0, 4)
            addView(text("App yang dibaca", 15f, 600))
            addView(text(if (on == Sources.LABELS.size) "Semua app keuangan dibaca." else "$on dari ${Sources.LABELS.size} app dibaca. Matikan app yang notifikasinya tidak ingin dicatat.", 12f, 400, C.MUTED))
        })
        for ((src, label) in Sources.LABELS) {
            addView(divider())
            val isOn = src !in disabled
            addView(hbox(12) {
                minimumHeight = dp(52)
                addView(badge(Sources.initials(src), C.CHIP_BG, C.MUTED2, 32, 9).apply { textSize = 11f })
                addView(text(label, 14f, 600, if (isOn) C.INK else C.MUTED).lp(0, WRAP, 1f))
                if (!isOn) addView(text("Tidak dibaca", 12f, 400, C.MUTED))
                addView(switchView(isOn, "Baca notifikasi $label") { v ->
                    prefs.disabledSources = if (v) prefs.disabledSources - src else prefs.disabledSources + src
                    render()
                })
            })
        }
    })

    section("Data")
    col.addView(vbox {
        background = round(C.SURFACE, 18)
        pad(14, 0)
        val learned = db.learnedRules()
        addView(hbox(12) {
            minimumHeight = dp(60)
            addView(vbox(2) {
                addView(text("Kategori per toko", 15f, 600))
                addView(text(if (learned.isEmpty()) "Belum ada koreksi kategori" else "Kategori ${learned.size} toko sudah diingat", 12f, 400, C.MUTED))
            }.lp(0, WRAP, 1f))
            addView(icon(R.drawable.ic_chevron_right, C.MUTED, 18))
            onTap(12) { rulesDialog() }
        })
        addView(divider())
        addView(hbox(12) {
            minimumHeight = dp(60)
            addView(vbox(2) {
                addView(text("Ekspor CSV", 15f, 600))
                addView(text("Disimpan ke folder Download", 12f, 400, C.MUTED))
            }.lp(0, WRAP, 1f))
            addView(icon(R.drawable.ic_download, C.MUTED, 18))
            onTap(12) { exportCsv() }
        })
    })

    col.addView(hbox(6, Gravity.CENTER) {
        pad(0, 8)
        addView(icon(R.drawable.ic_lock, C.MUTED, 14))
        addView(text("Semua data tersimpan di HP ini", 12f, 400, C.MUTED))
    })
    return scroller(col)
}

private fun MainActivity.rulesDialog() {
    val rules = db.learnedRules()
    if (rules.isEmpty()) {
        AlertDialog.Builder(this).setTitle("Kategori per toko")
            .setMessage("Belum ada. Saat kamu mengubah kategori transaksi, kategori untuk toko itu diingat di sini.")
            .setPositiveButton("Oke", null).show()
        return
    }
    AlertDialog.Builder(this).setTitle("Ketuk toko untuk menghapusnya")
        .setItems(rules.map { "${it.second}  →  ${Style.title(it.third)}" }.toTypedArray()) { _, i ->
            db.deleteRule(rules[i].first)
            snack("Kategori untuk \"${rules[i].second}\" tidak diingat lagi")
        }
        .setNegativeButton("Tutup", null).show()
}
