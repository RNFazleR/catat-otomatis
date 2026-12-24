package com.fazle.catatotomatis

import android.Manifest
import android.app.AlertDialog
import android.content.Intent
import android.content.res.ColorStateList
import android.net.Uri
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.CheckBox
import android.widget.FrameLayout
import android.widget.LinearLayout
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

// ===================================================================== Perlu dicek (antrean)

fun MainActivity.pendingScreen(): View {
    val items = db.failedNotifications()
    pendingSel.retainAll(items.map { it.id }.toSet())
    val allOn = items.isNotEmpty() && pendingSel.size == items.size
    val selectAll = text(if (allOn) "Batal pilih" else "Pilih semua", 14f, 700, C.PRIMARY).apply {
        gravity = Gravity.CENTER
        pad(12, 0)
        onTap(10) {
            if (allOn) pendingSel.clear() else pendingSel.addAll(items.map { it.id })
            render()
        }
    }.lp(WRAP, dp(44))
    val col = vbox(12) { pad(20, 4, 20, 160) }
    col.addView(text("Notifikasi ini berisi nominal tapi formatnya belum dikenali. Centang beberapa untuk dicatat sekaligus.", 14f, 400, C.MUTED2))

    for (n in items) {
        val amount = Parsers.guessAmount(n.text)
        val merchant = Sources.guessMerchant(n.text)
        val catName = db.categories().firstOrNull { it.id == db.categorize(merchant) }?.name
        val st = Style.cat(catName)
        val checked = n.id in pendingSel
        val appLabel = Sources.label(n.sourceApp)
        col.addView(vbox(10) {
            background = round(C.SURFACE, 20, if (checked) C.PRIMARY else 0, 2)
            pad(16, 12, 12, 16)
            addView(hbox(10) {
                addView(badge(Sources.initials(n.sourceApp), st.bg, st.fg, 36, 10).apply { textSize = 12f })
                addView(vbox(1) {
                    addView(text(appLabel, 14f, 700))
                    addView(text(timeLabel(n.receivedAt), 12f, 400, C.MUTED))
                }.lp(0, WRAP, 1f))
                addView(iconButton(R.drawable.ic_more, "Opsi notifikasi $appLabel", C.MUTED) {
                    pendingMenu = if (pendingMenu == n.id) null else n.id; render()
                }.lp(dp(40), dp(44)))
                addView(CheckBox(context).apply {
                    isChecked = checked
                    buttonTintList = ColorStateList.valueOf(C.PRIMARY)
                    contentDescription = "Pilih ${amount?.let { Calc.rupiah(it) } ?: ""} dari $appLabel"
                    setOnCheckedChangeListener { _, v -> if (v) pendingSel.add(n.id) else pendingSel.remove(n.id); render() }
                }.lp(dp(44), dp(44)))
            })
            if (pendingMenu == n.id) {
                addView(hbox(10) {
                    background = round(C.SURFACE, 12, C.BORDER, 1)
                    pad(12, 0)
                    addView(icon(R.drawable.ic_block, C.DANGER, 18))
                    addView(text("Jangan baca notifikasi $appLabel lagi", 14f, 600, C.DANGER).lp(0, WRAP, 1f))
                    onTap(12) {
                        val src = Sources.of(n.sourceApp)
                        val before = prefs.disabledSources
                        if (src != null) prefs.disabledSources = before + src
                        val ids = db.dismissFailedFrom(src?.let { Sources.packagesOf(it) } ?: setOf(n.sourceApp))
                        pendingMenu = null
                        render()
                        snack("$appLabel tidak dibaca lagi") { prefs.disabledSources = before; db.restoreFailed(ids) }
                    }
                }.lp(MATCH, dp(44)))
            }
            addView(text(n.text, 14f, 400).apply { background = round(C.BG, 12); pad(12) })
            addView(hbox(8) {
                addView(text("Terdeteksi", 13f, 400, C.MUTED2))
                addView(text(amount?.let { money(it) } ?: "tidak ada nominal", 13f, 700))
                if (amount != null) addView(pill(Style.title(catName) + "?", st.bg, st.fg))
            })
            addView(hbox(10) {
                addView(button("Abaikan", Btn.SECONDARY, heightDp = 44) {
                    db.dismissFailed(n.id)
                    pendingSel.remove(n.id)
                    snack("1 notifikasi diabaikan") { db.restoreFailed(listOf(n.id)) }
                }.lp(0, dp(44), 1f))
                addView(button("Cek & catat", Btn.SOFT, heightDp = 44) {
                    showAddSheet(prefillAmount = amount, prefillMerchant = merchant, whenMs = n.receivedAt, rawId = n.id, source = Sources.of(n.sourceApp),
                        account = accountOf(n), move = Accounts.guessMove(Sources.of(n.sourceApp), n.text))
                }.lp(0, dp(44), 1f))
            })
        })
    }
    if (items.isEmpty()) {
        col.addView(card(padDp = 28, gapDp = 10) {
            gravity = Gravity.CENTER_HORIZONTAL
            addView(FrameLayout(context).apply {
                background = round(C.PRIMARY_SOFT, 24)
                addView(icon(R.drawable.ic_check, C.PRIMARY, 22).flp(dp(22), dp(22), Gravity.CENTER))
            }.lp(dp(48), dp(48), gravity = Gravity.CENTER_HORIZONTAL))
            addView(text("Semua sudah beres", 16f, 700).apply { gravity = Gravity.CENTER })
            addView(text("Tidak ada notifikasi yang menunggu.", 14f, 400, C.MUTED).apply { gravity = Gravity.CENTER })
        })
    }
    col.addView(text("Atur app yang dibaca", 13f, 600, C.PRIMARY).apply { gravity = Gravity.CENTER; pad(12) }.onTap(10) { goTab(MainActivity.Tab.MORE) })

    val frame = FrameLayout(this)
    frame.addView(vbox {
        addView(subHeader("Perlu dicek", if (items.isEmpty()) null else selectAll))
        addView(scroller(col).lp(MATCH, 0, 1f))
    }, FrameLayout.LayoutParams(MATCH, MATCH))
    val chosen = items.filter { it.id in pendingSel }
    if (chosen.isNotEmpty()) {
        val totalSel = chosen.sumOf { Parsers.guessAmount(it.text) ?: 0L }
        frame.addView(button("Catat ${chosen.size} terpilih · ${money(totalSel)}", Btn.PRIMARY, heightDp = 54) {
            var count = 0
            for (n in chosen) {
                val amt = Parsers.guessAmount(n.text) ?: continue
                val src = Sources.of(n.sourceApp) ?: "manual"
                val move = Accounts.guessMove(src, n.text)
                val (tx, alerts) = if (move != null) {
                    db.addManual(amt, if (move.first != null) "out" else "in", null, null, n.receivedAt, null, src, Tx.MOVE, move.first, move.second)
                } else {
                    db.addManual(amt, "out", Sources.guessMerchant(n.text), null, n.receivedAt, null, src, account = accountOf(n))
                }
                db.dismissFailed(n.id, tx.id)
                notifyAlerts(alerts)
                count++
            }
            pendingSel.clear()
            snack("$count transaksi dicatat")
        }.apply { elevation = dp(6).toFloat() }.flp(MATCH, dp(54), Gravity.BOTTOM, dp(16), 0, dp(16), dp(16)))
    }
    return frame
}

/** Tempat uang dari notifikasi yang belum terbaca: app-nya sendiri, atau yang disebut di email. */
private fun accountOf(n: RawNotif): String? = Sources.of(n.sourceApp)?.takeIf { it in Accounts.ALL } ?: Accounts.find(n.text)

fun MainActivity.timeLabel(ms: Long): String {
    val dt = java.time.Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault())
    val d = dt.toLocalDate()
    val day = when (d) {
        LocalDate.now() -> "Hari ini"
        LocalDate.now().minusDays(1) -> "Kemarin"
        else -> "${d.dayOfMonth}/${d.monthValue}"
    }
    return "%s, %02d:%02d".format(day, dt.hour, dt.minute)
}

// ===================================================================== Kalender

fun MainActivity.calendarScreen(): View {
    val ym = YearMonth.from(calDay)
    val today = LocalDate.now()
    val totals = db.dailyTotals(ym.toString())
    val budget = db.budgetUsage(ym.toString()).firstOrNull { it.categoryId == null }
    val daysLeft = Calc.daysLeft(ym, today)
    val jatah = budget?.let { if (ym == YearMonth.from(today)) Calc.perDay(it.remaining, daysLeft) else it.limit / ym.lengthOfMonth() }

    val header = hbox(4) {
        pad(12, 14, 12, 6)
        addView(iconButton(R.drawable.ic_back, "Kembali") { back() })
        addView(text("Kalender", 20f, 800).lp(0, WRAP, 1f))
        addView(iconButton(R.drawable.ic_chevron_left, "Bulan sebelumnya") { calDay = ym.minusMonths(1).atDay(1); render() })
        addView(text(monthShort(ym), 15f, 700))
        addView(iconButton(R.drawable.ic_chevron_right, "Bulan berikutnya") { calDay = ym.plusMonths(1).atDay(1); render() })
    }
    val col = vbox(12) { pad(20, 4, 20, 24) }

    col.addView(hbox(8) {
        fun tile(label: String, value: String, bg: Int, fg: Int) = vbox(2) {
            background = round(bg, 16)
            pad(12, 10)
            addView(text(label, 12f, 400, if (bg == C.SURFACE) C.MUTED else fg))
            addView(text(value, 13f, 700, fg, lines = 1))
        }.lp(0, WRAP, 1f)
        if (budget == null) {
            addView(tile("Anggaran", "Belum diatur", C.SURFACE, C.INK))
        } else {
            addView(tile("Sisa", money(budget.remaining, if (budget.remaining < 0) "−" else ""), C.SURFACE, C.INK))
            addView(tile("Jatah/hari", jatah?.let { money(it) } ?: "-", C.SURFACE, C.INK))
            val over = budget.remaining < 0
            addView(tile("Status", if (over) "Lewat batas" else "Aman", if (over) C.DANGER_SOFT else C.PRIMARY_SOFT, if (over) C.DANGER else C.PRIMARY_DARK))
        }
    })

    col.addView(vbox(6) {
        background = round(C.SURFACE, 20)
        pad(10, 12)
        addView(hbox {
            for (d in listOf("Sen", "Sel", "Rab", "Kam", "Jum", "Sab", "Min")) addView(text(d, 12f, 600, C.MUTED).apply { gravity = Gravity.CENTER }.lp(0, WRAP, 1f))
        })
        val offset = ym.atDay(1).dayOfWeek.value - 1
        val cells = offset + ym.lengthOfMonth()
        val rows = (cells + 6) / 7
        for (r in 0 until rows) {
            addView(hbox(4) {
                for (c in 0 until 7) {
                    val day = r * 7 + c - offset + 1
                    if (day < 1 || day > ym.lengthOfMonth()) { addView(View(context).lp(0, dp(54), 1f)); continue }
                    val date = ym.atDay(day)
                    val future = date.isAfter(today)
                    val sel = date == calDay
                    val t = totals[day]
                    val out = t?.get(0) ?: 0L
                    val inc = t?.get(1) ?: 0L
                    val amt = when { hidden && (out > 0 || inc > 0) -> "•••"; inc > 0 -> "+" + Calc.compact(inc); out > 0 -> Calc.compact(out); else -> "" }
                    val amtColor = when {
                        sel -> C.HERO_TEXT
                        inc > 0 -> C.PRIMARY
                        jatah != null && out > jatah && jatah > 0 -> C.AMBER
                        else -> C.MUTED
                    }
                    addView(vbox(2) {
                        gravity = Gravity.CENTER
                        background = round(if (sel) C.HERO else C.SURFACE, 12, if (date == today && !sel) C.PRIMARY else C.DIVIDER, if (date == today && !sel) 1.5 else 1)
                        alpha = if (future) 0.4f else 1f
                        addView(text("$day", 14f, 700, if (sel) C.SURFACE else C.INK).apply { gravity = Gravity.CENTER })
                        addView(text(amt, 11f, 600, amtColor).apply { gravity = Gravity.CENTER; minHeight = dp(14) })
                        contentDescription = "$day ${monthTitle(ym)}" + if (amt.isNotEmpty()) ", $amt" else ""
                        if (!future) onTap(12) { calDay = date; render() }
                    }.lp(0, dp(54), 1f))
                }
            }.lp(MATCH, WRAP, t = if (r == 0) dp(2) else 0))
        }
        addView(text("Angka = keluar hari itu · hijau + = ada pemasukan · oranye = lewat jatah harian", 12f, 400, C.MUTED).apply { gravity = Gravity.CENTER; pad(4, 6, 4, 0) })
    })

    val dayTx = db.transactionsOn(calDay.toString())
    col.addView(card(padDp = 16, gapDp = 0) {
        pad(16, 14)
        val net = dayTx.filter { !it.isMove }.sumOf { if (it.type == "in") it.amount else -it.amount }
        addView(hbox {
            pad(0, 0, 0, 6)
            addView(text(dayTitle(calDay), 16f, 700).lp(0, WRAP, 1f))
            if (dayTx.isNotEmpty()) addView(text(signed(net), 14f, 700))
        })
        if (dayTx.isEmpty()) addView(text("Tidak ada transaksi di tanggal ini.", 14f, 400, C.MUTED).apply { pad(0, 4) })
        dayTx.forEach { addView(txRow(it, true)) }
        addView(button("Tambah di tanggal ini", Btn.DASHED, R.drawable.ic_plus, 46) {
            val now = java.time.LocalTime.now()
            val ms = calDay.atTime(now).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
            showAddSheet(whenMs = ms)
        }.lp(MATCH, dp(46), t = dp(8)))
    })

    return vbox {
        addView(header)
        addView(scroller(col).lp(MATCH, 0, 1f))
    }
}

// ===================================================================== Detail transaksi

fun MainActivity.detailScreen(id: Long): View {
    val t = db.transaction(id) ?: return vbox {
        addView(subHeader("Detail transaksi"))
        addView(text("Transaksi tidak ditemukan.", 14f, 400, C.MUTED).apply { pad(20) })
    }
    val cats = db.categories()
    var selected = t.categoryId ?: cats.last().id
    val raw = db.rawTextFor(t.id)
    val isIn = t.type == "in"
    var account = t.account
    var toAccount = t.toAccount

    val col = vbox(14) { pad(20, 6, 20, 24) }
    val headBadge = badge("", 0, 0, 52)
    fun paintBadge() {
        val st = if (t.isMove) CatStyle("Pd", 0xFFECEFEE.toInt(), C.MUTED2) else if (isIn) Style.cat("pemasukan") else Style.cat(cats.firstOrNull { it.id == selected }?.name)
        headBadge.text = st.ini
        headBadge.setTextColor(st.fg)
        headBadge.background = round(st.bg, 26)
        headBadge.textSize = 15f
    }
    paintBadge()
    col.addView(vbox(6) {
        background = round(C.SURFACE, 22)
        pad(20)
        gravity = Gravity.CENTER_HORIZONTAL
        addView(headBadge.lp(dp(52), dp(52), gravity = Gravity.CENTER_HORIZONTAL))
        addView(text(if (t.isMove) Moves.title(t) else t.merchant ?: t.note ?: "Tanpa keterangan", 17f, 700).apply { gravity = Gravity.CENTER })
        addView(text(money(t.amount, if (t.isMove) "" else if (isIn) "+" else "−"), 32f, 800, if (isIn && !t.isMove) C.PRIMARY else C.INK).apply { gravity = Gravity.CENTER })
        val dt = parseTime(t.occurredAt)
        val whenText = dt?.let { "${dayTitle(it.toLocalDate()).substringAfter("Hari ini, ").substringAfter("Kemarin, ")} ${it.year} · ${hhmm(t.occurredAt)}" } ?: t.occurredAt
        val src = if (t.isManual) "dicatat manual" else "dari notifikasi ${Sources.label(t.source)}"
        addView(text("$whenText · $src", 13f, 400, C.MUTED).apply { gravity = Gravity.CENTER })
        if (raw != null) {
            addView(text(if (detailRawOpen) "Sembunyikan teks notifikasi" else "Lihat teks notifikasi", 13f, 600).apply {
                gravity = Gravity.CENTER
                background = round(C.CHIP_BG, 10)
                pad(12, 0)
                onTap(10) { detailRawOpen = !detailRawOpen; render() }
            }.lp(WRAP, dp(40), gravity = Gravity.CENTER_HORIZONTAL, t = dp(4)))
            if (detailRawOpen) addView(text(raw, 13f, 400, C.MUTED2).apply { background = round(C.BG, 12); pad(12) }.lp(MATCH, WRAP, t = dp(6)))
        }
    })

    val hint = hbox(10) {
        background = round(C.PRIMARY_SOFT, 12)
        pad(12, 10)
        visibility = View.GONE
    }
    val hintText = text("", 13f, 400, C.PRIMARY_DARK)
    hint.addView(icon(R.drawable.ic_refresh, C.PRIMARY_DARK, 16))
    hint.addView(hintText.lp(0, WRAP, 1f))
    col.addView(card(gapDp = 10) {
        addView(text(if (t.isMove) "Pindah uang" else "Uangnya di mana", 13f, 600))
        if (t.isMove) {
            addView(text("Uangnya cuma pindah tempat, jadi tidak dihitung sebagai pengeluaran atau pemasukan.", 13f, 400, C.MUTED2))
            addView(accountRow("Dari", account) { account = it })
            addView(accountRow("Ke", toAccount) { toAccount = it })
        } else {
            addView(accountRow(if (isIn) "Masuk ke" else "Pakai", account) { account = it })
        }
        if (!t.isLoan) addView(button(
            if (!t.isMove) "Ini cuma pindah uang" else if (isIn) "Bukan, ini pemasukan" else "Bukan, ini pengeluaran", Btn.SECONDARY, heightDp = 44,
        ) {
            db.setMove(t.id, !t.isMove)
            snack(if (t.isMove) "Sekarang dihitung lagi" else "Jadi pindah uang, tidak dihitung") { db.restoreKind(t) }
        })
    })
    if (t.isLoan) col.addView(text("Transaksi pinjaman: tidak dihitung ke anggaran. Kelola dari tab Aset.", 13f, 400, C.MUTED2).apply { background = round(C.CHIP_BG, 12); pad(12) })
    col.addView(card(gapDp = 10) {
        if (t.transfer != 0) visibility = View.GONE
        addView(text("Kategori", 13f, 600))
        val chips = ArrayList<Pair<Long, android.widget.TextView>>()
        val wrap = vbox(8)
        var row: LinearLayout? = null
        cats.forEachIndexed { i, c ->
            if (i % 3 == 0) { row = hbox(8); wrap.addView(row) }
            val chip = chip(Style.title(c.name), c.id == selected) {}
            chip.setOnClickListener {
                selected = c.id
                chips.forEach { (cid, v) -> styleChip(v, cid == selected) }
                paintBadge()
                val changed = selected != t.categoryId && t.merchant != null
                hint.visibility = if (changed) View.VISIBLE else View.GONE
                hintText.text = "Transaksi ${t.merchant} berikutnya otomatis masuk ${Style.title(c.name)}."
            }
            chips += c.id to chip
            row!!.addView(chip)
        }
        addView(wrap)
        addView(hint)
    })

    val (amountBox, amountField) = field("Nominal", t.amount.toString(), numeric = true)
    val (noteBox, noteField) = field("Catatan", t.note.orEmpty(), "Mis. belanja bulanan")
    col.addView(card(gapDp = 12) {
        addView(amountBox)
        addView(noteBox)
    })
    col.addView(button("Simpan perubahan", Btn.PRIMARY, heightDp = 52) {
        val v = amountField.text.toString().filter { it.isDigit() }.toLongOrNull()
        if (v == null || v <= 0) { amountField.error = "Nominal harus lebih dari 0"; return@button }
        if (t.isMove && account == toAccount) { toast("Pilih asal dan tujuan yang berbeda"); return@button }
        notifyAlerts(db.updateTransaction(t.id, selected.takeIf { t.transfer == 0 }, v, noteField.text.toString(), account, toAccount))
        back()
        snack("Perubahan disimpan")
    })
    col.addView(button("Hapus transaksi", Btn.DANGER, R.drawable.ic_trash, 44) {
        AlertDialog.Builder(this).setMessage("Hapus transaksi ini? Tidak bisa dikembalikan.")
            .setPositiveButton("Hapus") { _, _ -> db.deleteTransaction(t.id); back(); snack("Transaksi dihapus") }
            .setNegativeButton("Batal", null).show()
    })

    return vbox {
        addView(subHeader("Detail transaksi"))
        addView(scroller(col).lp(MATCH, 0, 1f))
    }
}

// ===================================================================== Izin notifikasi (onboarding)

fun MainActivity.setupScreen(): View {
    val enabled = listenerEnabled()
    val col = vbox(14) { pad(20, 24, 20, 20) }
    if (stack.size > 1 || prefs.setupSeen) col.addView(iconButton(R.drawable.ic_back, "Kembali") { back() }.lp(dp(44), dp(44), l = -dp(12)))
    col.addView(vbox(8) {
        addView(text("Catat pengeluaran tanpa ngetik", 26f, 800))
        addView(text("Setiap notifikasi transaksi dari app bank dan e-wallet langsung dicatat dan dikategorikan otomatis.", 15f, 400, C.MUTED2))
    })
    col.addView(hbox(10) {
        background = round(C.PRIMARY_SOFT, 14)
        pad(14, 12)
        addView(icon(R.drawable.ic_lock, C.PRIMARY_DARK, 18))
        addView(text("Semua data tetap di HP ini. Tanpa akun, tanpa internet.", 13f, 600, C.PRIMARY_DARK).lp(0, WRAP, 1f))
    })

    col.addView(card(gapDp = 14) {
        addView(hbox(12, Gravity.TOP) {
            addView(text(if (enabled) "✓" else "1", 13f, 800, if (enabled) C.PRIMARY else C.SURFACE).apply {
                gravity = Gravity.CENTER
                background = round(if (enabled) C.PRIMARY_SOFT else C.PRIMARY, 14)
            }.lp(dp(28), dp(28)))
            addView(vbox(4) {
                addView(hbox(8) {
                    addView(text("Akses baca notifikasi", 15f, 700).lp(0, WRAP, 1f))
                    addView(if (enabled) pill("Aktif", C.PRIMARY_SOFT, C.PRIMARY_DARK) else pill("Belum aktif", C.DANGER_SOFT, C.DANGER))
                })
                addView(text("Hanya notifikasi app keuangan dan email struk yang dibaca. Chat dan app lain diabaikan.", 13f, 400, C.MUTED))
            }.lp(0, WRAP, 1f))
        })
        if (!enabled) {
            addView(button("Buka pengaturan akses notifikasi") { startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) })
            addView(divider())
            addView(text("Tombolnya abu-abu?", 13f, 700))
            addView(text("Buka Info aplikasi › titik tiga kanan atas › Izinkan pengaturan terbatas, lalu coba lagi.", 13f, 400, C.MUTED))
            addView(button("Buka info aplikasi", Btn.SECONDARY, heightDp = 44) {
                startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
            }.lp(WRAP, dp(44)))
        }
    })

    val granted = notifPermissionGranted()
    col.addView(hbox(12) {
        background = round(C.SURFACE, 20)
        pad(16)
        addView(FrameLayout(context).apply {
            background = round(if (granted) C.PRIMARY_SOFT else C.WARN_BG, 14)
            addView(icon(if (granted) R.drawable.ic_check else R.drawable.ic_bell, if (granted) C.PRIMARY else C.WARN_FG, 16).flp(dp(16), dp(16), Gravity.CENTER))
        }.lp(dp(28), dp(28)))
        addView(vbox(2) {
            addView(text("Pengingat anggaran", 15f, 700))
            addView(text("Kabari saat terpakai 80% dan 100%", 13f, 400, C.MUTED))
        }.lp(0, WRAP, 1f))
        if (granted) addView(pill("Aktif", C.PRIMARY_SOFT, C.PRIMARY_DARK))
        else addView(text("Izinkan", 14f, 700, C.PRIMARY).apply {
            gravity = Gravity.CENTER; pad(10, 0)
            onTap(10) { requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1) }
        }.lp(WRAP, dp(44)))
    })

    col.addView(vbox(8) {
        addView(text("Didukung", 13f, 600, C.MUTED))
        val labels = Sources.LABELS.values.toList()
        for (chunk in labels.chunked(4)) addView(hbox(6) {
            chunk.forEach { addView(text(it, 12f, 600).apply { background = round(C.SURFACE, 999, C.BORDER, 1); pad(10, 5) }) }
        })
    })
    col.addView(View(this).lp(MATCH, 0, 1f))
    col.addView(button(if (enabled) "Selesai, ke beranda" else "Nanti saja, ke beranda", if (enabled) Btn.PRIMARY else Btn.GHOST) {
        prefs.setupSeen = true
        back()
    })
    return scroller(col)
}
