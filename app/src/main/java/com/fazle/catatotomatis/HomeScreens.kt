package com.fazle.catatotomatis

import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import java.time.LocalDate
import java.time.YearMonth

// ===================================================================== komponen bersama

/** Header layar turunan: tombol kembali + judul + aksi opsional di kanan. */
fun MainActivity.subHeader(title: String, right: View? = null): View = hbox(4) {
    pad(12, 14, 12, 6)
    addView(iconButton(R.drawable.ic_back, "Kembali") { back() })
    addView(text(title, 20f, 800).lp(0, WRAP, 1f))
    right?.let { addView(it) }
}

fun MainActivity.monthSwitcher(titleSize: Float = 22f): View = hbox(0) {
    addView(iconButton(R.drawable.ic_chevron_left, "Bulan sebelumnya") { month = month.minusMonths(1); render() }.lp(dp(44), dp(44), l = -dp(12)))
    addView(text(monthTitle(month), titleSize, 800).apply { contentDescription = "Bulan ${monthTitle(month)}" })
    addView(iconButton(R.drawable.ic_chevron_right, "Bulan berikutnya") { month = month.plusMonths(1); render() })
}

/** Satu baris transaksi; ketuk untuk buka detail. at = dilihat dari satu tempat uang: perpindahan diberi tanda +/−. */
fun MainActivity.txRow(t: Tx, topDivider: Boolean, at: String? = null): View = vbox {
    if (topDivider) addView(divider())
    addView(hbox(12) {
        pad(0, 10)
        minimumHeight = dp(60)
        val st = when { t.isLoan -> CatStyle("Pj", 0xFFECEFEE.toInt(), C.MUTED2); t.isMove -> CatStyle("Pd", 0xFFECEFEE.toInt(), C.MUTED2); t.type == "in" -> Style.cat("pemasukan"); else -> Style.cat(t.categoryName) }
        addView(badge(st.ini, st.bg, st.fg, 40))
        addView(vbox(2) {
            addView(text(if (t.isMove) Moves.title(t) else t.merchant ?: t.note ?: "Tanpa keterangan", 14f, 600, lines = 1))
            val cat = when { t.isLoan -> "Pinjaman · tidak dihitung"; t.isMove -> "Pindah uang · tidak dihitung"; t.type == "in" -> "Pemasukan"; else -> Style.title(t.categoryName) }
            val where = if (t.isMove) "" else " · ${Sources.label(t.account ?: t.source)}"
            addView(text("$cat · ${hhmm(t.occurredAt)}$where", 12f, 400, C.MUTED, lines = 1))
        }.lp(0, WRAP, 1f))
        addView(text(money(t.amount, if (t.isMove) (when (at) { null -> ""; t.toAccount -> "+"; else -> "−" }) else if (t.type == "in") "+" else "−"), 14f, 700, if (t.transfer != 0) C.MUTED2 else if (t.type == "in") C.PRIMARY else C.INK))
        onTap(10) { open(MainActivity.Sub.Detail(t.id)) }
    })
}

// ===================================================================== Beranda

/** Tempat uang yang muncul di transaksi tapi saldonya belum diisi. */
fun MainActivity.unfilledAccounts(assets: List<Asset>): List<String> =
    db.usedAccounts().filter { a -> assets.none { it.account == a } }

fun MainActivity.unfilledRow(a: String): View = hbox(12) {
    minimumHeight = dp(56)
    addView(badge(Sources.initials(a), C.CHIP_BG, C.MUTED2, 36, 12))
    addView(vbox(2) {
        addView(text(Sources.label(a), 14f, 600, lines = 1))
        addView(text("Saldo belum diisi", 12f, 400, C.MUTED))
    }.lp(0, WRAP, 1f))
    addView(text("Isi saldo", 14f, 700, C.PRIMARY))
    onTap(10) { showAssetSheet(null, a) }
}

/** Kartu "Uangku ada di mana": saldo tiap bank, e-wallet, dan tunai. */
fun MainActivity.moneyCard(): View = card(padDp = 16) {
    pad(16, 14, 16, 8)
    val assets = db.assets()
    val money = assets.filter { it.isMoney }
    addView(hbox {
        addView(text("Uangku ada di mana", 16f, 700).lp(0, WRAP, 1f))
        if (money.isNotEmpty()) money.sumOf { it.value }.let { addView(text(money(it, if (it < 0) "−" else ""), 16f, 800)) }
    }.lp(MATCH, WRAP, b = dp(6)))
    for (a in money) addView(hbox(12) {
        minimumHeight = dp(52)
        val k = AssetKinds.of(a.kind)
        addView(badge(a.account?.let { Sources.initials(it) } ?: k.ini, k.bg, k.fg, 36, 12))
        addView(text(a.name, 14f, 600, lines = 1).lp(0, WRAP, 1f))
        addView(text(money(a.value, if (a.value < 0) "−" else ""), 14f, 700, if (a.value < 0) C.DANGER else C.INK))
        onTap(10) { open(MainActivity.Sub.AssetDetail(a.id)) }
    })
    val empty = unfilledAccounts(assets)
    empty.forEach { addView(unfilledRow(it)) }
    if (money.isEmpty() && empty.isEmpty()) {
        addView(text("Isi saldo bank, e-wallet, dan uang tunaimu sekali. Setelah itu ikut berubah tiap ada transaksi.", 13f, 400, C.MUTED))
        addView(button("Isi saldo", Btn.SOFT, heightDp = 44) { showAssetSheet(null) }.lp(MATCH, dp(44), t = dp(10), b = dp(8)))
    }
}

fun MainActivity.homeScreen(): View {
    val m = month.toString()
    val today = LocalDate.now()
    val isCurrent = month == YearMonth.from(today)
    val col = vbox(14) { pad(20, 14, 20, 120) }

    // header
    col.addView(vbox(4) {
        addView(hbox(4) {
            addView(text("CatatOtomatis", 14f, 600, C.MUTED).lp(0, WRAP, 1f))
            addView(iconButton(if (hidden) R.drawable.ic_eye_off else R.drawable.ic_eye, if (hidden) "Tampilkan nominal" else "Sembunyikan nominal") {
                hidden = !hidden; render()
            })
            addView(iconButton(R.drawable.ic_calendar, "Buka kalender") {
                calDay = if (isCurrent) today else month.atDay(1)
                open(MainActivity.Sub.Calendar)
            })
        })
        addView(monthSwitcher())
    })

    if (!listenerEnabled()) {
        col.addView(hbox(12) {
            background = round(C.DANGER_SOFT, 18)
            pad(14)
            addView(icon(R.drawable.ic_info, C.DANGER, 20))
            addView(vbox(2) {
                addView(text("Akses notifikasi belum aktif", 14f, 700, C.DANGER))
                addView(text("Transaksi belum bisa dicatat otomatis. Tap untuk mengaktifkan.", 13f, 400, C.INK))
            }.lp(0, WRAP, 1f))
            onTap(18) { open(MainActivity.Sub.Setup) }
        })
    } else if (listenerStopped()) {
        col.addView(hbox(12) {
            background = round(C.DANGER_SOFT, 18)
            pad(14)
            addView(icon(R.drawable.ic_info, C.DANGER, 20))
            addView(vbox(2) {
                addView(text("Pembacaan notifikasi terhenti", 14f, 700, C.DANGER))
                addView(text("Biasanya karena HP menghemat baterai. Tap untuk memperbaiki.", 13f, 400, C.INK))
            }.lp(0, WRAP, 1f))
            onTap(18) { fixListener() }
        })
    }

    // kartu sisa anggaran
    val total = db.budgetUsage(m).firstOrNull { it.categoryId == null }
    col.addView(vbox(14) {
        background = round(C.HERO, 24)
        pad(20)
        if (total == null) {
            addView(text("Sisa anggaran bulan ini", 14f, 500, C.HERO_TEXT))
            addView(text("Belum ada anggaran", 26f, 800, C.SURFACE))
            addView(text("Tentukan batas belanja bulanan supaya kelihatan sisa dan jatah aman per hari.", 14f, 400, C.HERO_TEXT))
            addView(button("Atur anggaran", Btn.SOFT, heightDp = 46) { goTab(MainActivity.Tab.BUDGET) })
        } else {
            val daysLeft = Calc.daysLeft(month, today)
            addView(hbox(8) {
                addView(text("Sisa anggaran bulan ini", 14f, 500, C.HERO_TEXT).lp(0, WRAP, 1f))
                val tag = when {
                    isCurrent -> "$daysLeft hari lagi"
                    month.isBefore(YearMonth.from(today)) -> "Sudah lewat"
                    else -> "Belum mulai"
                }
                addView(text(tag, 12f, 600, C.SURFACE).apply { background = round(0x1FFFFFFF, 999); pad(10, 4) })
            })
            addView(text(money(total.remaining, if (total.remaining < 0) "−" else ""), 38f, 800, if (total.remaining < 0) C.CORAL else C.SURFACE))
            val pct = total.percent
            val fill = when { pct >= 100 -> C.CORAL; pct >= 80 -> 0xFFFBBF24.toInt(); else -> C.MINT }
            addView(vbox(8) {
                addView(bar((pct / 100).toFloat(), fill, 0x29FFFFFF, 10))
                addView(hbox {
                    addView(text("Terpakai ${money(total.spent)} (${pct.toInt()}%)", 13f, 400, C.HERO_TEXT).lp(0, WRAP, 1f))
                    addView(text("dari ${money(total.limit)}", 13f, 400, C.HERO_TEXT))
                })
            })
            val tip = when {
                total.remaining < 0 -> "Sudah lewat ${money(-total.remaining)} dari batas" to R.drawable.ic_info
                isCurrent -> "Aman belanja ${money(Calc.perDay(total.remaining, daysLeft))}/hari sampai akhir bulan" to R.drawable.ic_check
                else -> "Sisa akhir bulan ${money(total.remaining)}" to R.drawable.ic_check
            }
            addView(hbox(10) {
                background = round(0x14FFFFFF, 14)
                pad(12)
                addView(icon(tip.second, if (total.remaining < 0) C.CORAL else C.MINT, 20))
                addView(text(tip.first, 14f, 500, C.SURFACE).lp(0, WRAP, 1f))
            })
        }
    })

    // ringkasan bulan
    val s = db.monthly(m)
    col.addView(card(padDp = 14, gapDp = 10) {
        contentDescription = "Ringkasan bulan ini"
        addView(hbox(0) {
            fun cell(label: String, value: String, color: Int, first: Boolean) = vbox(2) {
                if (!first) pad(10, 0, 0, 0)
                addView(text(label, 12f, 400, C.MUTED))
                addView(text(value, 14f, 700, color, lines = 1).apply { setAutoSizeTextTypeUniformWithConfiguration(10, 14, 1, android.util.TypedValue.COMPLEX_UNIT_SP) }.lp(MATCH, dp(20)))
            }
            addView(cell("Keluar", money(s.totalOut, "−"), C.INK, true).lp(0, WRAP, 1f))
            addView(View(context).apply { setBackgroundColor(C.DIVIDER) }.lp(dp(1), dp(36)))
            addView(cell("Masuk", money(s.totalIn, "+"), C.PRIMARY, false).lp(0, WRAP, 1f))
            addView(View(context).apply { setBackgroundColor(C.DIVIDER) }.lp(dp(1), dp(36)))
            addView(cell("Selisih", signed(s.totalIn - s.totalOut), C.INK, false).lp(0, WRAP, 1f))
        })
        if (isCurrent) {
            val d = db.daily(today.toString())
            addView(divider())
            val biggest = d.largestOut?.merchant?.let { " · terbesar $it" } ?: ""
            addView(text("Hari ini ${money(d.totalOut, "−")} · ${d.count} transaksi$biggest", 13f, 400, C.MUTED2, lines = 2))
        }
    })

    if (isCurrent) col.addView(moneyCard())

    // antrean notifikasi
    val pending = db.failedNotifications().size
    if (pending > 0) {
        col.addView(hbox(12) {
            background = round(C.WARN_BG, 18)
            pad(14)
            addView(FrameLayout(context).apply {
                background = round(C.WARN_ICON, 18)
                addView(icon(R.drawable.ic_bell, C.WARN_FG, 18).flp(dp(18), dp(18), Gravity.CENTER))
            }.lp(dp(36), dp(36)))
            addView(vbox(2) {
                addView(text("$pending transaksi perlu dicek", 14f, 700, C.WARN_FG))
                addView(text("Dari notifikasi, belum dicatat. Tap untuk konfirmasi.", 13f, 400, C.WARN_FG))
            }.lp(0, WRAP, 1f))
            addView(icon(R.drawable.ic_chevron_right, C.WARN_FG, 18))
            onTap(18) { open(MainActivity.Sub.Pending) }
        })
    }

    // per kategori
    col.addView(card(gapDp = 14) {
        addView(hbox {
            addView(text("Pengeluaran per kategori", 16f, 700).lp(0, WRAP, 1f))
            addView(text("vs ${monthTitle(month.minusMonths(1)).substringBefore(' ')}", 12f, 400, C.MUTED))
        })
        val cats = s.categories.filter { it.total > 0 || it.previous > 0 }
        if (cats.isEmpty()) addView(text("Belum ada pengeluaran bulan ini.", 14f, 400, C.MUTED))
        val max = (cats.maxOfOrNull { it.total } ?: 1L).coerceAtLeast(1L)
        for (c in cats) {
            val st = Style.cat(c.name)
            addView(hbox(12) {
                addView(badge(st.ini, st.bg, st.fg, 36, 12))
                addView(vbox(6) {
                    addView(hbox {
                        addView(text(Style.title(c.name), 14f, 600).lp(0, WRAP, 1f))
                        addView(text(money(c.total), 14f, 700))
                    })
                    addView(hbox(8) {
                        addView(bar(c.total.toFloat() / max, st.fg, C.DIVIDER, 6).lp(0, dp(6), 1f))
                        val (label, color) = when {
                            c.previous == 0L -> "baru" to C.MUTED
                            else -> {
                                val d = c.diffPercent ?: 0.0
                                val txt = (if (d > 0) "+" else if (d < 0) "−" else "") + "${kotlin.math.abs(d).toInt()}%"
                                txt to (if (d > 0) C.DANGER else C.PRIMARY)
                            }
                        }
                        addView(text(label, 12f, 600, color).apply { gravity = Gravity.END }.lp(dp(48), WRAP))
                    })
                }.lp(0, WRAP, 1f))
            })
        }
    })

    // transaksi terakhir
    col.addView(card(padDp = 16) {
        pad(16, 8, 16, 6)
        addView(hbox {
            addView(text("Transaksi terakhir", 16f, 700).lp(0, WRAP, 1f))
            addView(text("Lihat semua", 14f, 600, C.PRIMARY).apply { gravity = Gravity.CENTER; pad(8, 0) }.onTap(8) { goTab(MainActivity.Tab.TX) }.lp(WRAP, dp(44)))
        })
        val txs = db.transactions(m, 5)
        if (txs.isEmpty()) addView(text("Belum ada transaksi. Transaksi dari notifikasi bank/e-wallet muncul di sini otomatis.", 14f, 400, C.MUTED).apply { pad(0, 8, 0, 12) })
        txs.forEach { addView(txRow(it, true)) }
    })

    return scroller(col)
}

// ===================================================================== Transaksi

fun MainActivity.txScreen(): View {
    val m = month.toString()
    val top = vbox(12) {
        pad(20, 16, 20, 12)
        addView(hbox(8) {
            addView(text("Transaksi", 22f, 800).lp(0, WRAP, 1f))
            addView(hbox(6, Gravity.CENTER) {
                background = round(C.SURFACE, 12, C.BORDER, 1)
                pad(12, 0)
                addView(icon(R.drawable.ic_download, C.INK, 16))
                addView(text("Ekspor CSV", 13f, 600))
                onTap(12) { exportCsv() }
            }.lp(WRAP, dp(40)))
        })
        addView(monthSwitcher(18f))
    }
    val list = vbox(16) { pad(20, 0, 20, 120) }
    fun fill() {
        list.removeAllViews()
        val txs = db.searchTransactions(m, txQuery, txFilter)
        if (txs.isEmpty()) {
            list.addView(text(if (txQuery.isBlank() && txFilter == "semua") "Belum ada transaksi di bulan ini." else "Tidak ada transaksi yang cocok.", 14f, 400, C.MUTED).apply {
                gravity = Gravity.CENTER; pad(0, 32)
            })
            return
        }
        for ((day, items) in txs.groupBy { it.occurredAt.take(10) }) {
            val date = runCatching { LocalDate.parse(day) }.getOrNull()
            val net = items.filter { !it.isMove }.sumOf { if (it.type == "in") it.amount else -it.amount }
            list.addView(vbox(6) {
                addView(hbox {
                    pad(4, 0)
                    addView(text(date?.let { dayTitle(it) } ?: day, 13f, 600, C.MUTED).lp(0, WRAP, 1f))
                    addView(text(signed(net), 13f, 600, C.MUTED))
                })
                addView(vbox {
                    background = round(C.SURFACE, 18)
                    pad(14, 0)
                    items.forEachIndexed { i, t -> addView(txRow(t, i > 0)) }
                })
            })
        }
    }
    // cari
    val search = EditText(this).apply {
        setText(txQuery)
        hint = "Cari merchant, catatan, kategori"
        contentDescription = "Cari transaksi"
        background = null
        textSize = 15f
        typeface = font(400)
        setTextColor(C.INK)
        setHintTextColor(C.MUTED)
        isSingleLine = true
        setPadding(0, 0, 0, 0)
    }
    top.addView(hbox(10) {
        background = round(C.SURFACE, 14, C.BORDER, 1)
        pad(14, 0)
        addView(icon(R.drawable.ic_search, C.MUTED, 18))
        addView(search.lp(0, MATCH, 1f))
    }.lp(MATCH, dp(48)))
    search.addTextChangedListener(object : TextWatcher {
        override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
        override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) = Unit
        override fun afterTextChanged(s: Editable?) { txQuery = s?.toString().orEmpty(); fill() }
    })
    // filter
    top.addView(hbox(6) {
        contentDescription = "Saring transaksi"
        val chips = ArrayList<Pair<String, android.widget.TextView>>()
        for ((id, label) in listOf("semua" to "Semua", "keluar" to "Keluar", "masuk" to "Masuk", "pindah" to "Pindah", "manual" to "Manual")) {
            val c = text(label, 13f, 600).apply { gravity = Gravity.CENTER }
            fun style() {
                val on = txFilter == id
                c.background = ripple(round(if (on) C.HERO else C.SURFACE, 18, if (on) C.HERO else C.BORDER, 1), 18)
                c.setTextColor(if (on) C.SURFACE else C.INK)
                c.isSelected = on
            }
            style()
            chips += id to c
            addView(c.lp(0, dp(36), 1f))
        }
        // perbarui gaya semua chip setelah klik
        chips.forEach { (id, c) ->
            c.setOnClickListener {
                txFilter = id
                chips.forEach { (cid, v) ->
                    val on = cid == txFilter
                    v.background = ripple(round(if (on) C.HERO else C.SURFACE, 18, if (on) C.HERO else C.BORDER, 1), 18)
                    v.setTextColor(if (on) C.SURFACE else C.INK)
                    v.isSelected = on
                }
                fill()
            }
        }
    })
    fill()
    return vbox {
        addView(top)
        addView(scroller(list).lp(MATCH, 0, 1f))
    }
}
