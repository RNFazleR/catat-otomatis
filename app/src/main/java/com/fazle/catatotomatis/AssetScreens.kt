package com.fazle.catatotomatis

import android.app.AlertDialog
import android.app.DatePickerDialog
import android.app.Dialog
import android.content.res.ColorStateList
import android.graphics.drawable.ColorDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.CheckBox
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import java.time.LocalDate

// ===================================================================== gaya & util

data class AssetKind(val id: String, val ini: String, val label: String, val bg: Int, val fg: Int, val hint: String, val tip: String)

object AssetKinds {
    val ALL = listOf(
        AssetKind("tabungan", "Tb", "Tabungan", 0xFFE0ECFB.toInt(), 0xFF1D4F91.toInt(), "Mis. Tabungan BCA", "Isi saldo yang terlihat di app bank."),
        AssetKind("ewallet", "EW", "E-wallet", 0xFFECE6FA.toInt(), 0xFF5B3BA6.toInt(), "Mis. GoPay", "Isi saldo yang terlihat di app e-wallet."),
        AssetKind("tunai", "Tn", "Tunai", C.PRIMARY_SOFT, C.PRIMARY_DARK, "Mis. Uang di dompet", "Isi uang tunai yang kamu pegang. Berubah saat kamu mencatat tarik tunai atau belanja tunai."),
        AssetKind("reksa", "RD", "Reksa dana", C.PRIMARY_SOFT, C.PRIMARY_DARK, "Mis. Reksa dana pasar uang", "Isi nilai portofolio di app investasimu, bukan modal awal, supaya untung-ruginya kelihatan."),
        AssetKind("saham", "Sh", "Saham", 0xFFFDEBD8.toInt(), 0xFF9A4A08.toInt(), "Mis. Portofolio saham", "Isi total nilai portofolio hari ini dari app sekuritas."),
        AssetKind("emas", "Em", "Emas", 0xFFFBF1C9.toInt(), 0xFF7A5A00.toInt(), "Mis. Emas 3 gram", "Isi nilai jual kembali per hari ini, bukan harga beli."),
        AssetKind("kripto", "Kr", "Kripto", 0xFFE0ECFB.toInt(), 0xFF1D4F91.toInt(), "Mis. Dompet kripto", "Isi nilai dalam rupiah dari app exchange. Harganya cepat berubah, perbarui lebih sering."),
        AssetKind("properti", "Pr", "Properti", 0xFFECEFEE.toInt(), C.MUTED2, "Mis. Motor, rumah", "Isi perkiraan harga jualnya. Matikan \"Hitung di kekayaan bersih\" kalau cuma ingin dicatat."),
        AssetKind("lain", "Ln", "Lainnya", 0xFFECEFEE.toInt(), C.MUTED2, "Nama aset", "Isi nilainya dalam rupiah."),
    )

    fun of(id: String) = ALL.firstOrNull { it.id == id } ?: ALL.last()
}

private val PERSON_COLORS = listOf(
    0xFFFDEBD8.toInt() to 0xFF9A4A08.toInt(), 0xFFECE6FA.toInt() to 0xFF5B3BA6.toInt(),
    0xFFE0ECFB.toInt() to 0xFF1D4F91.toInt(), 0xFFFBF1C9.toInt() to 0xFF7A5A00.toInt(), C.PRIMARY_SOFT to C.PRIMARY_DARK,
)

fun personStyle(name: String): CatStyle {
    val words = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    val ini = when {
        words.size >= 2 -> "${words[0][0]}${words[1][0]}".uppercase()
        words.isNotEmpty() -> words[0].take(2).replaceFirstChar { it.uppercase() }
        else -> "?"
    }
    val (bg, fg) = PERSON_COLORS[Math.floorMod(name.lowercase().hashCode(), PERSON_COLORS.size)]
    return CatStyle(ini, bg, fg)
}

private val MONTHS_SHORT = listOf("Jan", "Feb", "Mar", "Apr", "Mei", "Jun", "Jul", "Agu", "Sep", "Okt", "Nov", "Des")

fun shortDate(iso: String, withYear: Boolean = true): String {
    val d = LocalDate.parse(iso)
    return "${d.dayOfMonth} ${MONTHS_SHORT[d.monthValue - 1]}" + if (withYear) " ${d.year}" else ""
}

fun MainActivity.moneyShort(v: Long): String = if (hidden) "Rp•••" else "Rp" + Calc.compact(v)

/** Label jatuh tempo + warna (fg, bg). */
fun dueLabel(d: Debt, today: LocalDate): Triple<String, Int, Int> {
    if (d.settled) return Triple("Lunas", C.PRIMARY_DARK, C.PRIMARY_SOFT)
    val days = Wealth.daysToDue(d, today) ?: return Triple("Tanpa tenggat", C.MUTED2, C.CHIP_BG)
    return when {
        days < 0 -> Triple("Lewat ${-days} hari", C.DANGER, C.DANGER_SOFT)
        days == 0L -> Triple("Hari ini", C.DANGER, C.DANGER_SOFT)
        days <= 7 -> Triple("$days hari lagi", C.WARN_FG, C.WARN_BG)
        else -> Triple(shortDate(d.dueDate!!, withYear = false), C.MUTED2, C.CHIP_BG)
    }
}

private fun MainActivity.checkRow(label: String, sub: String, checked: Boolean): Pair<View, CheckBox> {
    val cb = CheckBox(this).apply {
        isChecked = checked
        buttonTintList = ColorStateList.valueOf(C.PRIMARY)
        contentDescription = label
    }
    val row = hbox(8, Gravity.TOP) {
        addView(cb.lp(dp(40), dp(40), t = -dp(8)))
        addView(vbox(2) {
            addView(text(label, 14f, 600))
            addView(text(sub, 12f, 400, C.MUTED))
        }.lp(0, WRAP, 1f))
        setOnClickListener { cb.toggle() }
    }
    return row to cb
}

private fun MainActivity.bottomSheet(content: LinearLayout): Dialog {
    val dialog = Dialog(this)
    content.background = round(C.BG, 24).apply {
        val r = dp(24).toFloat()
        cornerRadii = floatArrayOf(r, r, r, r, 0f, 0f, 0f, 0f)
    }
    dialog.setContentView(android.widget.ScrollView(this).apply { addView(content) })
    dialog.window?.apply {
        setBackgroundDrawable(ColorDrawable(0))
        setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        setGravity(Gravity.BOTTOM)
        setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
        setWindowAnimations(android.R.style.Animation_InputMethod)
    }
    return dialog
}

private fun MainActivity.sheetHeader(title: String, dialog: Dialog): View = vbox(10) {
    addView(View(context).apply { background = round(0xFFC5CFCB.toInt(), 2) }.lp(dp(36), dp(4), gravity = Gravity.CENTER_HORIZONTAL))
    addView(hbox(8) {
        addView(text(title, 18f, 800).lp(0, WRAP, 1f))
        addView(iconButton(R.drawable.ic_close, "Tutup") { dialog.dismiss() })
    })
}

// ===================================================================== tab Aset

fun MainActivity.assetScreen(): View {
    val today = LocalDate.now()
    val assets = db.assets()
    val debts = db.debts()
    val snap = Wealth.snapshot(assets, debts, today)
    val history = Wealth.history(assets, debts, today)
    val col = vbox(14) { pad(20, 16, 20, 170) }

    col.addView(vbox(2) {
        addView(text("Per ${shortDate(today.toString())}", 13f, 500, C.MUTED))
        addView(text("Aset & hutang", 22f, 800))
    })

    // kekayaan bersih
    col.addView(vbox(12) {
        background = round(C.HERO, 24)
        pad(20)
        val prevNet = history.getOrNull(history.size - 2)?.second ?: 0L
        val change = snap.net - prevNet
        addView(hbox(8) {
            addView(text("Kekayaan bersih", 14f, 500, C.HERO_TEXT).lp(0, WRAP, 1f))
            if (history.size > 1 && (assets.isNotEmpty() || debts.isNotEmpty())) {
                addView(text("${if (change >= 0) "+" else "−"}${money(kotlin.math.abs(change))} bulan ini", 12f, 600, C.SURFACE).apply {
                    background = round(0x1FFFFFFF, 999); pad(10, 4)
                })
            }
        })
        addView(text(money(snap.net, if (snap.net < 0) "−" else ""), 34f, 800, if (snap.net < 0) C.CORAL else C.SURFACE))
        // grafik 6 bulan (disembunyikan selama belum ada data)
        if (assets.isNotEmpty() || debts.isNotEmpty()) {
        val maxV = history.maxOf { it.second }.coerceAtLeast(1)
        val minV = history.minOf { it.second }.coerceAtMost(maxV - 1)
        addView(hbox(8, Gravity.BOTTOM) {
            contentDescription = "Kekayaan bersih 6 bulan terakhir: " + history.joinToString(", ") { "${MONTHS_SHORT[it.first.monthValue - 1]} ${Calc.compact(it.second.coerceAtLeast(0))}" }
            history.forEachIndexed { i, (ym, v) ->
                val h = 8 + ((v - minV).toFloat() / (maxV - minV).coerceAtLeast(1) * 34).toInt().coerceAtLeast(0)
                addView(vbox(4) {
                    gravity = Gravity.CENTER_HORIZONTAL or Gravity.BOTTOM
                    addView(View(context).apply { background = round(if (i == history.lastIndex) C.MINT else 0x597FE0B8, 6) }.lp(MATCH, dp(h)))
                    addView(text(MONTHS_SHORT[ym.monthValue - 1], 11f, 400, C.HERO_TEXT).apply { gravity = Gravity.CENTER })
                }.lp(0, MATCH, 1f))
            }
        }.lp(MATCH, dp(64)))
        }
        addView(text("Aset ${moneyShort(snap.assets)} + piutang ${moneyShort(snap.piutang)} − hutang ${moneyShort(snap.hutang)}", 13f, 400, C.HERO_TEXT))
    })

    col.addView(hbox(8) {
        fun tile(label: String, value: String, color: Int) = vbox(2) {
            background = round(C.SURFACE, 16); pad(12, 10)
            addView(text(label, 12f, 400, C.MUTED))
            addView(text(value, 14f, 700, color, lines = 1))
        }.lp(0, WRAP, 1f)
        addView(tile("Aset", moneyShort(snap.assets), C.INK))
        addView(tile("Hutangku", moneyShort(snap.hutang), C.DANGER))
        addView(tile("Piutang", moneyShort(snap.piutang), C.PRIMARY))
    })

    // pilihan tampilan
    col.addView(hbox(0) {
        background = round(0xFFE6EBE9.toInt(), 14)
        pad(4)
        for ((id, label) in listOf("aset" to "Aset", "hutang" to "Hutang & piutang")) {
            val on = assetTab == id
            addView(text(label, 14f, 700, if (on) C.INK else C.MUTED2).apply {
                gravity = Gravity.CENTER
                background = round(if (on) C.SURFACE else 0, 11)
                if (on) elevation = dp(1).toFloat()
                isSelected = on
                onTap(11) { assetTab = id; render() }
            }.lp(0, dp(40), 1f))
        }
    })

    if (assetTab == "aset") {
        val unfilled = unfilledAccounts(assets)
        if (assets.isEmpty() && unfilled.isEmpty()) {
            col.addView(emptyCard("Belum ada aset", "Catat tabungan, e-wallet, reksa dana, emas, atau lainnya supaya kekayaan bersihmu kelihatan."))
        } else {
            fun list(items: List<Asset>, empty: List<String> = emptyList()) = col.addView(vbox {
                background = round(C.SURFACE, 20)
                pad(16, 4)
                items.forEachIndexed { i, a ->
                    if (i > 0) addView(divider())
                    val k = AssetKinds.of(a.kind)
                    val stale = Wealth.isStale(a, today)
                    val days = Wealth.daysSince(a.latest?.date, today) ?: 0
                    val ago = when (days) { 0L -> "hari ini"; 1L -> "kemarin"; else -> "$days hari lalu" }
                    val change = Wealth.changeSinceLastMonth(a, today)
                    addView(hbox(12) {
                        pad(0, 12)
                        minimumHeight = dp(64)
                        addView(badge(a.account?.let { Sources.initials(it) } ?: k.ini, k.bg, k.fg, 40, 12))
                        addView(vbox(2) {
                            addView(text(a.name, 14f, 600, lines = 1))
                            val sub = if (stale) "Perlu diperbarui · $ago" else if (a.account != null) "Ikut transaksi · dicek $ago" else "${k.label} · $ago" + if (!a.include) " · tidak dihitung" else ""
                            addView(text(sub, 12f, 400, if (stale) C.AMBER else C.MUTED, lines = 1))
                        }.lp(0, WRAP, 1f))
                        addView(vbox(2) {
                            gravity = Gravity.END
                            addView(text(money(a.value, if (a.value < 0) "−" else ""), 14f, 700, if (a.value < 0) C.DANGER else C.INK).apply { gravity = Gravity.END; isSingleLine = true }.lp(WRAP, WRAP, gravity = Gravity.END))
                            if (change != null && change != 0L) {
                                addView(text((if (change > 0) "+" else "−") + money(kotlin.math.abs(change)), 12f, 500, if (change > 0) C.PRIMARY else C.DANGER).apply { gravity = Gravity.END; isSingleLine = true }.lp(WRAP, WRAP, gravity = Gravity.END))
                            }
                        })
                        onTap(10) { open(MainActivity.Sub.AssetDetail(a.id)) }
                    })
                }
                empty.forEachIndexed { i, a -> if (i > 0 || items.isNotEmpty()) addView(divider()); addView(unfilledRow(a)) }
            })
            fun title(label: String, items: List<Asset>) = col.addView(hbox {
                pad(4, 0)
                addView(text(label, 13f, 600, C.MUTED).lp(0, WRAP, 1f))
                items.sumOf { it.value }.let { addView(text(money(it, if (it < 0) "−" else ""), 13f, 700)) }
            })
            val (cash, other) = assets.partition { it.isMoney }
            if (cash.isNotEmpty() || unfilled.isNotEmpty()) { title("Uangku ada di mana", cash); list(cash, unfilled) }
            if (other.isNotEmpty()) { title("Investasi & lainnya", other); list(other) }
            col.addView(text("Bank dan e-wallet ikut berubah tiap ada transaksi. Aset lain diisi sendiri; yang lama tidak diperbarui diberi tanda.", 12f, 400, C.MUTED).apply { gravity = Gravity.CENTER })
        }
    } else {
        val open = debts.filter { !it.settled }
        val done = debts.filter { it.settled }
        if (debts.isEmpty()) {
            col.addView(emptyCard("Belum ada hutang atau piutang", "Catat pinjaman ke teman atau cicilan supaya ada pengingat saat jatuh tempo."))
        }
        fun group(title: String, items: List<Debt>, totalColor: Int) {
            if (items.isEmpty()) return
            col.addView(vbox(6) {
                addView(hbox {
                    pad(4, 0)
                    addView(text(title, 13f, 600, C.MUTED).lp(0, WRAP, 1f))
                    addView(text(money(items.sumOf { it.remaining }), 13f, 700, totalColor))
                })
                addView(vbox {
                    background = round(C.SURFACE, 20)
                    pad(16, 4)
                    items.forEachIndexed { i, d -> if (i > 0) addView(divider()); addView(debtRow(d, today)) }
                })
            })
        }
        group("Aku berhutang", open.filter { it.isHutang }, C.DANGER)
        group("Orang berhutang ke aku", open.filter { !it.isHutang }, C.PRIMARY)
        group("Sudah lunas", done, C.MUTED)
        if (debts.isNotEmpty()) col.addView(text("Pinjam-meminjam tidak dihitung ke anggaran belanja.", 12f, 400, C.MUTED).apply { gravity = Gravity.CENTER })
    }
    return scroller(col)
}

private fun MainActivity.emptyCard(title: String, body: String): View = card(padDp = 24, gapDp = 6) {
    gravity = Gravity.CENTER_HORIZONTAL
    addView(text(title, 15f, 700).apply { gravity = Gravity.CENTER })
    addView(text(body, 13f, 400, C.MUTED).apply { gravity = Gravity.CENTER })
}

private fun MainActivity.debtRow(d: Debt, today: LocalDate): View = vbox(8) {
    pad(0, 12)
    val st = personStyle(d.person)
    val (due, dueFg, dueBg) = dueLabel(d, today)
    addView(hbox(12) {
        addView(badge(st.ini, st.bg, st.fg, 40))
        addView(vbox(2) {
            addView(text(d.person, 14f, 600, lines = 1))
            val sub = when {
                d.settled -> "Lunas · ${money(d.amount)}"
                d.paid == 0L -> "Sejak ${shortDate(d.startDate, false)} · belum ada pembayaran"
                else -> "Sisa dari ${money(d.amount)} · sudah ${(d.paid * 100 / d.amount)}%"
            }
            addView(text(sub, 12f, 400, C.MUTED, lines = 2))
        }.lp(0, WRAP, 1f))
        addView(vbox(4) {
            gravity = Gravity.END
            addView(text(money(if (d.settled) d.amount else d.remaining), 14f, 700, if (d.settled) C.MUTED else C.INK).apply { gravity = Gravity.END; isSingleLine = true }.lp(WRAP, WRAP, gravity = Gravity.END))
            addView(text(due, 11f, 700, dueFg).apply { background = round(dueBg, 999); pad(8, 3) }.lp(WRAP, WRAP, gravity = Gravity.END))
        })
    })
    if (!d.settled) addView(bar(d.paid.toFloat() / d.amount, C.PRIMARY, C.DIVIDER, 6).lp(MATCH, dp(6), l = dp(52)))
    onTap(10) { open(MainActivity.Sub.DebtDetail(d.id)) }
}

// ===================================================================== detail hutang

fun MainActivity.debtDetailScreen(id: Long): View {
    val d = db.debt(id) ?: return vbox { addView(subHeader("Pinjaman")); addView(text("Data tidak ditemukan.", 14f, 400, C.MUTED).apply { pad(20) }) }
    val today = LocalDate.now()
    val st = personStyle(d.person)
    val title = if (d.isHutang) "Hutang ke ${d.person}" else "Piutang: ${d.person}"
    val col = vbox(14) { pad(20, 6, 20, 24) }

    col.addView(vbox(12) {
        background = round(C.SURFACE, 22); pad(18)
        addView(hbox(12) {
            addView(badge(st.ini, st.bg, st.fg, 48).apply { textSize = 15f })
            addView(vbox(2) {
                addView(text(if (d.isHutang) "Sisa yang harus dibayar" else "Sisa yang belum kembali", 13f, 400, C.MUTED))
                addView(text(if (d.settled) "Lunas" else money(d.remaining), 28f, 800, if (d.settled) C.PRIMARY else C.INK).apply {
                    accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
                })
            }.lp(0, WRAP, 1f))
        })
        addView(bar(d.paid.toFloat() / d.amount, C.PRIMARY, C.DIVIDER, 10))
        addView(hbox {
            addView(text("${if (d.isHutang) "Sudah bayar" else "Sudah kembali"} ${money(d.paid)}", 13f, 400, C.MUTED2).lp(0, WRAP, 1f))
            addView(text("dari ${money(d.amount)}", 13f, 400, C.MUTED2))
        })
        val (due, dueFg, dueBg) = dueLabel(d, today)
        addView(hbox(8) {
            fun tile(label: String, value: String, bg: Int, fg: Int, labelFg: Int) = vbox(2) {
                background = round(bg, 14); pad(12, 10)
                addView(text(label, 12f, 400, labelFg))
                addView(text(value, 14f, 700, fg, lines = 1))
            }.lp(0, WRAP, 1f)
            addView(tile("Dipinjam", shortDate(d.startDate), C.BG, C.INK, C.MUTED))
            val dueText = d.dueDate?.let {
                val days = Wealth.daysToDue(d, today) ?: 0
                when { d.settled -> "Selesai"; days > 7 -> shortDate(it); else -> "${shortDate(it, false)} · $due" }
            } ?: "Tanpa tenggat"
            addView(tile("Jatuh tempo", dueText, if (d.dueDate == null) C.BG else dueBg, if (d.dueDate == null) C.INK else dueFg, if (d.dueDate == null) C.MUTED else dueFg))
        })
        if (d.dueDate != null && !d.settled) {
            addView(hbox(12) {
                minimumHeight = dp(48)
                addView(vbox(2) {
                    addView(text("Ingatkan aku", 14f, 600))
                    addView(text("H-1 dan di hari jatuh tempo", 12f, 400, C.MUTED))
                }.lp(0, WRAP, 1f))
                addView(switchView(d.remind, "Ingatkan jatuh tempo") { v -> db.setDebtRemind(d.id, v) })
            })
        }
        d.note?.let { addView(text(it, 13f, 400, C.MUTED2).apply { background = round(C.BG, 12); pad(12) }) }
    })

    fun pay(amount: Long, record: Boolean) {
        val amt = amount.coerceAtMost(d.remaining)
        if (amt <= 0) return
        val pid = db.addPayment(d.id, amt, record)
        payOpen = false
        val lunas = amt >= d.remaining
        snack(if (lunas) "${if (d.isHutang) "Hutang ke" else "Piutang"} ${d.person} lunas" else "Pembayaran ${money(amt)} dicatat") { db.deletePayment(pid) }
    }

    if (!d.settled) {
        if (payOpen) {
            val (amountBox, amountField) = field("Nominal (Rp)", "", numeric = true)
            val (recRow, recCb) = checkRow("Catat juga di Transaksi",
                "Masuk sebagai \"${if (d.isHutang) "Bayar hutang" else "Terima cicilan"}\", tidak memakai anggaran belanja.", true)
            col.addView(vbox(12) {
                background = round(C.SURFACE, 22, C.PRIMARY, 2); pad(16)
                addView(text(if (d.isHutang) "Catat pembayaran" else "Catat uang kembali", 16f, 700))
                val half = (d.remaining / 2 / 1000 * 1000).coerceAtLeast(1000)
                addView(hbox(8) {
                    for ((v, label) in listOf(half to "Setengah", d.remaining to "Semua")) {
                        if (v > d.remaining) continue
                        addView(chip("$label · ${moneyShort(v)}", false) { amountField.setText(v.toString()); amountField.setSelection(amountField.text.length) })
                    }
                })
                addView(amountBox)
                addView(recRow)
                addView(hbox(10) {
                    addView(button("Batal", Btn.SECONDARY, heightDp = 46) { payOpen = false; render() }.lp(0, dp(46), 1f))
                    addView(button("Simpan", Btn.PRIMARY, heightDp = 46) {
                        val v = amountField.text.toString().filter { it.isDigit() }.toLongOrNull()
                        if (v == null || v <= 0) { amountField.error = "Isi nominal lebih dari 0"; return@button }
                        pay(v, recCb.isChecked)
                    }.lp(0, dp(46), 1f))
                })
            })
            amountField.post { amountField.requestFocus() }
        } else {
            col.addView(hbox(10) {
                addView(button(if (d.isHutang) "Catat pembayaran" else "Catat uang kembali", Btn.PRIMARY, heightDp = 50) { payOpen = true; render() }.lp(0, dp(50), 1f))
                addView(button("Tandai lunas", Btn.SECONDARY, heightDp = 50) {
                    AlertDialog.Builder(this@debtDetailScreen)
                        .setMessage("Tandai lunas? Sisa ${money(d.remaining)} dicatat sebagai pembayaran hari ini.")
                        .setPositiveButton("Tandai lunas") { _, _ -> pay(d.remaining, true) }
                        .setNegativeButton("Batal", null).show()
                }.lp(WRAP, dp(50)))
            })
        }
    }

    // riwayat
    col.addView(vbox {
        background = round(C.SURFACE, 20); pad(16, 14, 16, 6)
        addView(text("Riwayat", 16f, 700).apply { pad(0, 0, 0, 6) })
        fun row(iconRes: Int, bg: Int, fg: Int, title: String, sub: String, amount: String, amtColor: Int) {
            addView(divider())
            addView(hbox(12) {
                pad(0, 12)
                addView(FrameLayout(context).apply {
                    background = round(bg, 12)
                    addView(icon(iconRes, fg, 18).flp(dp(18), dp(18), Gravity.CENTER))
                }.lp(dp(36), dp(36)))
                addView(vbox(2) {
                    addView(text(title, 14f, 600))
                    addView(text(sub, 12f, 400, C.MUTED))
                }.lp(0, WRAP, 1f))
                addView(text(amount, 14f, 700, amtColor))
            })
        }
        for (p in d.payments.reversed()) {
            row(R.drawable.ic_check, C.PRIMARY_SOFT, C.PRIMARY_DARK, if (d.isHutang) "Bayar" else "Uang kembali",
                shortDate(p.date) + if (p.txId != null) " · dicatat di Transaksi" else "", money(p.amount, if (d.isHutang) "−" else "+"), C.INK)
        }
        row(R.drawable.ic_plus, st.bg, st.fg, if (d.isHutang) "Pinjam dari ${d.person}" else "Dipinjam ${d.person}",
            shortDate(d.startDate) + if (d.startTxId != null) " · dicatat di Transaksi" else "", money(d.amount), C.MUTED2)
    })

    col.addView(hbox(10) {
        addView(button("Ubah", Btn.GHOST, heightDp = 44) { showDebtSheet(d) }.lp(0, dp(44), 1f))
        addView(button("Hapus", Btn.DANGER, heightDp = 44) {
            AlertDialog.Builder(this@debtDetailScreen)
                .setMessage("Hapus catatan ini? Transaksi pinjaman yang terkait ikut terhapus. Tidak bisa dikembalikan.")
                .setPositiveButton("Hapus") { _, _ -> db.deleteDebt(d.id); back(); snack("Catatan pinjaman dihapus") }
                .setNegativeButton("Batal", null).show()
        }.lp(0, dp(44), 1f))
    })

    return vbox {
        addView(subHeader(title))
        addView(scroller(col).lp(MATCH, 0, 1f))
    }
}

// ===================================================================== tambah / ubah hutang

fun MainActivity.showDebtSheet(existing: Debt?) {
    var kind = existing?.kind ?: "hutang"
    var due: String? = existing?.dueDate ?: LocalDate.now().plusMonths(1).toString()
    var dueChoice = if (existing == null) "1b" else if (existing.dueDate == null) "none" else "pilih"
    val dialog: Dialog
    val content = vbox(14) { pad(16, 10, 16, 16) }
    dialog = bottomSheet(content)
    content.addView(sheetHeader(if (existing == null) "Catat pinjaman" else "Ubah pinjaman", dialog))

    val kindCards = ArrayList<Pair<String, LinearLayout>>()
    val personLabel = text("", 13f, 600)
    val flowLabel = TextView(this)
    val (amountBox, amountField) = field("Nominal (Rp)", existing?.amount?.toString() ?: "", "Mis. 500000", numeric = true)
    val person = EditText(this).apply {
        setText(existing?.person.orEmpty())
        hint = "Nama orang atau tempat"
        contentDescription = "Nama"
        textSize = 15f; typeface = font(400); setTextColor(C.INK); setHintTextColor(C.MUTED)
        background = round(C.SURFACE, 14, C.FIELD, 1); pad(14, 0); isSingleLine = true
    }
    val (flowRow, flowCb) = checkRow("", "Tidak dihitung sebagai pemasukan atau pengeluaran, jadi anggaran belanja tetap akurat.", true)
    val flowTitle = ((flowRow as LinearLayout).getChildAt(1) as LinearLayout).getChildAt(0) as TextView

    fun paintKind() {
        for ((id, v) in kindCards) {
            val on = id == kind
            val fg = if (id == "hutang") C.DANGER else C.PRIMARY_DARK
            v.background = ripple(round(if (on) C.SURFACE else 0, 16, if (on) fg else C.FIELD, 1.5), 16)
            v.isSelected = on
        }
        personLabel.text = if (kind == "hutang") "Pinjam ke siapa?" else "Siapa yang pinjam?"
        flowTitle.text = if (kind == "hutang") "Uangnya masuk ke saldoku" else "Uangnya keluar dari saldoku"
        flowLabel.text = ""
    }

    content.addView(hbox(8) {
        for ((id, label, sub) in listOf(Triple("hutang", "Aku pinjam", "Aku yang harus bayar"), Triple("piutang", "Orang pinjam", "Dia yang harus bayar"))) {
            val card = vbox(2) {
                pad(12, 10)
                addView(text(label, 14f, 700, if (id == "hutang") C.DANGER else C.PRIMARY_DARK))
                addView(text(sub, 12f, 400, C.MUTED2))
                contentDescription = "$label, $sub"
                isClickable = true
                setOnClickListener { kind = id; paintKind() }
            }
            kindCards += id to card
            addView(card.lp(0, WRAP, 1f))
        }
    })
    content.addView(vbox(6) {
        addView(personLabel)
        addView(person.lp(MATCH, dp(48)))
    })
    val people = db.debtPeople()
    if (people.isNotEmpty()) {
        val row = hbox(6)
        for (p in people) row.addView(text(p, 13f, 600).apply {
            gravity = Gravity.CENTER; background = round(C.SURFACE, 18, C.BORDER, 1); pad(12, 0)
            onTap(18) { person.setText(p); person.setSelection(p.length) }
        }.lp(WRAP, dp(36)))
        content.addView(HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(row) }.lp(MATCH, WRAP, t = -dp(6)))
    }
    content.addView(amountBox)

    // jatuh tempo
    val dueHint = text("", 12f, 400, C.MUTED)
    val dueChips = ArrayList<Pair<String, TextView>>()
    fun paintDue() {
        dueChips.forEach { (id, v) -> styleChip(v, id == dueChoice) }
        dueHint.text = when {
            due == null -> "Tidak ada pengingat"
            else -> "${shortDate(due!!)} · diingatkan H-1"
        }
    }
    val dueRow1 = hbox(6)
    val dueRow2 = hbox(6)
    for ((i, opt) in listOf("1m" to "1 minggu", "1b" to "1 bulan", "pilih" to "Pilih tanggal", "none" to "Tanpa tenggat").withIndex()) {
        val (id, label) = opt
        val c = chip(label, false) {}
        c.setOnClickListener {
            when (id) {
                "1m" -> { dueChoice = id; due = LocalDate.now().plusWeeks(1).toString(); paintDue() }
                "1b" -> { dueChoice = id; due = LocalDate.now().plusMonths(1).toString(); paintDue() }
                "none" -> { dueChoice = id; due = null; paintDue() }
                else -> {
                    val base = due?.let { LocalDate.parse(it) } ?: LocalDate.now().plusWeeks(2)
                    DatePickerDialog(this, { _, y, m, dd ->
                        dueChoice = "pilih"; due = LocalDate.of(y, m + 1, dd).toString(); paintDue()
                    }, base.year, base.monthValue - 1, base.dayOfMonth).show()
                }
            }
        }
        dueChips += id to c
        (if (i < 2) dueRow1 else dueRow2).addView(c)
    }
    content.addView(vbox(6) {
        addView(text("Jatuh tempo", 13f, 600))
        addView(dueRow1)
        addView(dueRow2)
        addView(dueHint)
    })
    val (noteBox, noteField) = field("Catatan (opsional)", existing?.note.orEmpty(), "Mis. buat bayar kos")
    content.addView(noteBox)
    if (existing == null) content.addView(flowRow.apply { background = round(C.SURFACE, 16); pad(12, 12, 12, 12) })

    content.addView(button("Simpan", Btn.PRIMARY, heightDp = 52) {
        val name = person.text.toString().trim()
        val amount = amountField.text.toString().filter { it.isDigit() }.toLongOrNull()
        if (name.isEmpty()) { person.error = "Isi nama"; return@button }
        if (amount == null || amount <= 0) { amountField.error = "Isi nominal lebih dari 0"; return@button }
        if (existing == null) {
            val newId = db.addDebt(kind, name, amount, due, noteField.text.toString(), flowCb.isChecked)
            assetTab = "hutang"
            dialog.dismiss()
            snack("${if (kind == "hutang") "Hutang ke" else "Piutang"} $name dicatat") { db.deleteDebt(newId) }
        } else {
            db.updateDebt(existing.id, kind, name, amount, due, noteField.text.toString())
            dialog.dismiss()
            snack("Perubahan disimpan")
        }
    })
    paintKind(); paintDue()
    dialog.show()
}

// ===================================================================== detail aset

fun MainActivity.assetDetailScreen(id: Long): View {
    val a = db.asset(id) ?: return vbox { addView(subHeader("Aset")); addView(text("Data tidak ditemukan.", 14f, 400, C.MUTED).apply { pad(20) }) }
    val today = LocalDate.now()
    val k = AssetKinds.of(a.kind)
    val col = vbox(14) { pad(20, 6, 20, 24) }

    col.addView(vbox(12) {
        background = round(C.SURFACE, 22); pad(18)
        addView(hbox(12) {
            addView(badge(a.account?.let { Sources.initials(it) } ?: k.ini, k.bg, k.fg, 48, 14).apply { textSize = 15f })
            addView(vbox(2) {
                addView(text("${if (a.isMoney) "Saldo" else "Nilai"} sekarang · ${k.label}", 13f, 400, C.MUTED))
                addView(text(money(a.value, if (a.value < 0) "−" else ""), 28f, 800, if (a.value < 0) C.DANGER else C.INK).apply { accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE })
            }.lp(0, WRAP, 1f))
        })
        val days = Wealth.daysSince(a.latest?.date, today) ?: 0
        val change = Wealth.changeSinceLastMonth(a, today)
        val (tag, fg, bg) = when {
            Wealth.isStale(a, today) -> Triple("Terakhir diperbarui $days hari lalu", C.WARN_FG, C.WARN_BG)
            change != null -> Triple("${if (change >= 0) "+" else "−"}${money(kotlin.math.abs(change))} dari bulan lalu", if (change >= 0) C.PRIMARY_DARK else C.DANGER, if (change >= 0) C.PRIMARY_SOFT else C.DANGER_SOFT)
            else -> Triple(if (days == 0L) "Diperbarui hari ini" else "Diperbarui $days hari lalu", C.MUTED2, C.CHIP_BG)
        }
        addView(pill(tag, bg, fg))
        // nilai di akhir tiap bulan, 6 bulan terakhir (yang sudah ada nilainya)
        val months = (5 downTo 0).map { java.time.YearMonth.from(today).minusMonths(it.toLong()) }
            .map { ym -> ym to (if (ym == java.time.YearMonth.from(today)) today else ym.atEndOfMonth()) }
            .filter { (_, day) -> a.values.any { v -> v.date <= day.toString() } }
            .map { (ym, day) -> ym to Wealth.assetValueAt(a, day) }
        if (months.size >= 2) {
            val maxV = months.maxOf { it.second }
            val minV = (months.minOf { it.second } * 0.95).toLong()
            addView(hbox(8, Gravity.BOTTOM) {
                contentDescription = "Nilai per bulan: " + months.joinToString(", ") { "${MONTHS_SHORT[it.first.monthValue - 1]} ${money(it.second)}" }
                months.forEachIndexed { i, (ym, v) ->
                    val h = 12 + ((v - minV).toFloat() / (maxV - minV).coerceAtLeast(1) * 50).toInt()
                    addView(vbox(4) {
                        gravity = Gravity.CENTER_HORIZONTAL or Gravity.BOTTOM
                        addView(View(context).apply { background = round(if (i == months.lastIndex) k.fg else k.bg, 6) }.lp(MATCH, dp(h)))
                        addView(text(MONTHS_SHORT[ym.monthValue - 1], 11f, 400, C.MUTED).apply { gravity = Gravity.CENTER })
                    }.lp(0, MATCH, 1f))
                }
            }.lp(MATCH, dp(84)))
        }
    })

    val (valueBox, valueField) = field(if (a.isMoney) "Saldo sekarang (Rp)" else "Nilai hari ini (Rp)", "", a.value.coerceAtLeast(0).toString(), numeric = true)
    col.addView(vbox(12) {
        background = round(C.SURFACE, 22); pad(16)
        addView(text(if (a.account != null) "Cocokkan saldo" else "Perbarui nilai", 16f, 700))
        addView(valueBox)
        addView(text(if (a.account != null) "Kalau angkanya beda dari yang asli, ketik saldo sebenarnya. Transaksi setelah ini menambah atau mengurangi dari situ." else "Cek nilai di app tempatmu menyimpan, lalu ketik di sini. App ini tidak mengambil harga dari internet.", 12f, 400, C.MUTED))
        addView(button(if (a.isMoney) "Simpan saldo" else "Simpan nilai", Btn.PRIMARY, heightDp = 48) {
            val v = valueField.text.toString().filter { it.isDigit() }.toLongOrNull()
            if (v == null) { valueField.error = "Isi nilai dalam rupiah"; return@button }
            val vid = db.addAssetValue(a.id, v)
            snack("Nilai ${a.name} diperbarui") { db.deleteAssetValue(vid) }
        })
    })

    val txs = a.account?.let { db.accountTransactions(it, 8) }.orEmpty()
    if (txs.isNotEmpty()) col.addView(card(padDp = 16) {
        pad(16, 14, 16, 6)
        addView(text("Uang masuk & keluar di sini", 16f, 700))
        txs.forEach { addView(txRow(it, true, a.account)) }
    })

    col.addView(vbox {
        background = round(C.SURFACE, 20); pad(16, 4, 8, 4)
        addView(hbox(12) {
            minimumHeight = dp(56)
            addView(vbox(2) { addView(text("Ingatkan perbarui", 14f, 600)); addView(text("Tiap tanggal 1", 12f, 400, C.MUTED)) }.lp(0, WRAP, 1f))
            addView(switchView(a.remind, "Ingatkan perbarui nilai") { v -> db.setAssetFlags(a.id, a.include, v) })
        })
        addView(divider())
        addView(hbox(12) {
            minimumHeight = dp(56)
            addView(vbox(2) { addView(text("Hitung di kekayaan bersih", 14f, 600)); addView(text("Matikan untuk aset yang cuma dicatat", 12f, 400, C.MUTED)) }.lp(0, WRAP, 1f))
            addView(switchView(a.include, "Hitung di kekayaan bersih") { v -> db.setAssetFlags(a.id, v, a.remind) })
        })
    })

    col.addView(button("Hapus aset", Btn.DANGER, heightDp = 44) {
        AlertDialog.Builder(this).setMessage("Hapus ${a.name} beserta riwayat nilainya? Tidak bisa dikembalikan.")
            .setPositiveButton("Hapus") { _, _ -> db.deleteAsset(a.id); back(); snack("Aset dihapus") }
            .setNegativeButton("Batal", null).show()
    })

    return vbox {
        addView(subHeader(a.name, iconButton(R.drawable.ic_edit, "Ubah nama dan jenis") { showAssetSheet(a) }))
        addView(scroller(col).lp(MATCH, 0, 1f))
    }
}

// ===================================================================== tambah / ubah aset

/** preset: bank/e-wallet yang langsung dipilih (dari tombol "Isi saldo"). */
fun MainActivity.showAssetSheet(existing: Asset?, preset: String? = null) {
    var kind = existing?.kind ?: when (preset) { Accounts.CASH -> "tunai"; in Accounts.WALLETS -> "ewallet"; else -> "tabungan" }
    var account = existing?.account ?: preset
    val taken = db.assets().filter { it.id != existing?.id }.mapNotNull { it.account }.toSet()
    val content = vbox(14) { pad(16, 10, 16, 16) }
    val dialog = bottomSheet(content)
    content.addView(sheetHeader(if (existing == null) "Tambah aset" else "Ubah aset", dialog))

    val (nameBox, nameField) = field("Nama", existing?.name ?: preset?.let { Sources.label(it) }.orEmpty())
    val (valueBox, valueField) = field("Nilai sekarang (Rp)", "", "Mis. 5000000", numeric = true)
    val tip = text("", 13f, 400, C.PRIMARY_DARK)
    val tiles = ArrayList<Pair<String, View>>()
    // bank/e-wallet mana: saldonya ikut transaksi dari app itu
    val linkRow = hbox(8)
    val linkBox = vbox(6) {
        addView(text("Yang mana?", 13f, 600))
        addView(HorizontalScrollView(context).apply { isHorizontalScrollBarEnabled = false; addView(linkRow) })
        addView(text("Saldonya ikut berubah tiap ada transaksi dari app itu.", 12f, 400, C.MUTED))
    }
    fun paintLinks() {
        val options = Accounts.ALL.filter { it != Accounts.CASH && it !in taken && (it in Accounts.WALLETS) == (kind == "ewallet") }
        if (account !in options) account = null
        linkBox.visibility = if (kind == "tabungan" || kind == "ewallet") View.VISIBLE else View.GONE
        linkRow.removeAllViews()
        for (a in (listOfNotNull(account) + options).distinct() + null) linkRow.addView(chip(a?.let { Sources.label(it) } ?: "Lainnya", a == account) {
            val auto = nameField.text.isBlank() || nameField.text.toString() == account?.let { Sources.label(it) }
            account = a
            if (auto) nameField.setText(a?.let { Sources.label(it) }.orEmpty())
            paintLinks()
        })
    }
    fun paint() {
        paintLinks()
        val k = AssetKinds.of(kind)
        tiles.forEach { (id, v) ->
            v.background = ripple(round(C.SURFACE, 16, if (id == kind) C.PRIMARY else C.BORDER, if (id == kind) 2 else 1), 16)
            v.isSelected = id == kind
        }
        nameField.hint = k.hint
        tip.text = k.tip
    }
    content.addView(vbox(8) {
        addView(text("Jenis", 13f, 600))
        for (rowKinds in AssetKinds.ALL.chunked(3)) addView(hbox(8) {
            for (k in rowKinds) {
                val tile = vbox(6) {
                    gravity = Gravity.CENTER
                    addView(badge(k.ini, k.bg, k.fg, 30, 10).apply { textSize = 11f }.lp(dp(30), dp(30), gravity = Gravity.CENTER_HORIZONTAL))
                    addView(text(k.label, 12f, 600, lines = 1).apply { gravity = Gravity.CENTER })
                    contentDescription = k.label
                    isClickable = true
                    setOnClickListener { kind = k.id; paint() }
                }
                tiles += k.id to tile
                addView(tile.lp(0, dp(72), 1f))
            }
        })
    })
    content.addView(linkBox)
    content.addView(nameBox)
    if (existing == null) {
        content.addView(valueBox)
        content.addView(hbox(10, Gravity.TOP) {
            background = round(C.PRIMARY_SOFT, 14); pad(12)
            addView(icon(R.drawable.ic_info, C.PRIMARY_DARK, 18))
            addView(tip.lp(0, WRAP, 1f))
        })
    }
    content.addView(button("Simpan", Btn.PRIMARY, heightDp = 52) {
        val name = nameField.text.toString().trim().ifEmpty { AssetKinds.of(kind).label }
        val link = if (kind == "tunai") Accounts.CASH.takeIf { it !in taken } else account
        if (existing == null) {
            val v = valueField.text.toString().filter { it.isDigit() }.toLongOrNull()
            if (v == null) { valueField.error = "Isi nilai dalam rupiah"; return@button }
            val newId = db.addAsset(kind, name, v, link)
            assetTab = "aset"
            dialog.dismiss()
            snack("$name ditambahkan") { db.deleteAsset(newId) }
        } else {
            db.updateAsset(existing.id, kind, name, link)
            dialog.dismiss()
            snack("Perubahan disimpan")
        }
    })
    paint()
    dialog.show()
}
