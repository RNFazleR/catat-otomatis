package com.fazle.catatotomatis

import android.app.DatePickerDialog
import android.app.Dialog
import android.app.TimePickerDialog
import android.graphics.drawable.ColorDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.TextView
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Lembar "Tambah transaksi": kalkulator keypad, saran merchant, kategori, tanggal.
 * rawId: notifikasi antrean yang sedang dikonfirmasi (ditandai beres setelah disimpan).
 */
fun MainActivity.showAddSheet(
    prefillAmount: Long? = null, prefillMerchant: String? = null, whenMs: Long = System.currentTimeMillis(),
    rawId: Long? = null, source: String? = null,
) {
    val dialog = Dialog(this)
    val cats = db.categories()
    var type = "out"
    var expr = prefillAmount?.toString() ?: ""
    var catId: Long? = null // null = otomatis dari merchant
    var occurred = whenMs
    var noteOpen = false

    val exprView = text("", 14f, 500, C.MUTED).apply { gravity = Gravity.END; minHeight = dp(18) }
    val totalView = text("", 36f, 800).apply { gravity = Gravity.END }
    val dateView = text("", 13f, 600)
    val outBtn = text("Keluar", 14f, 700).apply { gravity = Gravity.CENTER }
    val inBtn = text("Masuk", 14f, 700).apply { gravity = Gravity.CENTER }
    val catChips = ArrayList<Pair<Long?, TextView>>()
    val eqKey = text("C", 20f, 700).apply { gravity = Gravity.CENTER }

    val merchant = EditText(this).apply {
        setText(prefillMerchant.orEmpty())
        hint = "Merchant / keterangan"
        contentDescription = "Merchant atau keterangan"
        textSize = 15f; typeface = font(400); setTextColor(C.INK); setHintTextColor(C.MUTED)
        background = round(C.SURFACE, 14, C.FIELD, 1); pad(14, 0); isSingleLine = true
        showSoftInputOnFocus = true
    }
    val note = EditText(this).apply {
        hint = "Catatan (opsional)"
        contentDescription = "Catatan"
        textSize = 15f; typeface = font(400); setTextColor(C.INK); setHintTextColor(C.MUTED)
        background = round(C.SURFACE, 14, C.FIELD, 1); pad(14, 0); isSingleLine = true
        visibility = View.GONE
    }

    fun paintType() {
        for ((v, t) in listOf(outBtn to "out", inBtn to "in")) {
            val on = type == t
            v.background = ripple(round(if (on) C.SURFACE else 0, 10), 10)
            v.elevation = if (on) dp(1).toFloat() else 0f
            v.setTextColor(if (on) (if (t == "in") C.PRIMARY else C.INK) else C.MUTED)
        }
    }
    fun paintAmount() {
        val hasOp = expr.drop(1).any { it == '+' || it == '−' }
        exprView.text = if (hasOp) expr.replace("+", " + ").replace("−", " − ") else ""
        val v = Calc.evalExpr(expr)
        totalView.text = Calc.rupiah(maxOf(v, 0))
        totalView.setTextColor(if (type == "in") C.PRIMARY else C.INK)
        eqKey.text = if (hasOp) "=" else "C"
        eqKey.contentDescription = if (hasOp) "Hitung" else "Hapus semua"
    }
    fun paintDate() {
        val dt = Instant.ofEpochMilli(occurred).atZone(ZoneId.systemDefault())
        val d = dt.toLocalDate()
        val day = if (d == LocalDate.now()) "Hari ini" else dayTitle(d).substringAfter(", ").let { if (dayTitle(d).startsWith("Kemarin")) "Kemarin" else it }
        dateView.text = "%s, %02d:%02d".format(day, dt.hour, dt.minute)
    }
    fun paintCats() = catChips.forEach { (id, v) -> styleChip(v, id == catId) }

    fun save() {
        val amount = Calc.evalExpr(expr)
        if (amount <= 0) { toast("Masukkan nominal lebih dari 0"); return }
        val (tx, alerts) = db.addManual(amount, type, merchant.text.toString().trim(), catId, occurred, note.text.toString(), source ?: "manual")
        rawId?.let { db.dismissFailed(it, tx.id) }
        notifyAlerts(alerts)
        dialog.dismiss()
        snack("${if (type == "in") "Pemasukan" else "Pengeluaran"} ${money(amount)} dicatat") { db.deleteTransaction(tx.id) }
    }

    fun press(k: String) {
        val last = expr.lastOrNull()
        when (k) {
            "⌫" -> expr = expr.dropLast(1)
            "C" -> expr = ""
            "=" -> expr = Calc.evalExpr(expr).coerceAtLeast(0).let { if (it == 0L) "" else it.toString() }
            "+", "−" -> expr = when {
                expr.isEmpty() -> expr
                last == '+' || last == '−' -> expr.dropLast(1) + k
                else -> expr + k
            }
            else -> if (expr.length < 18) expr = if ((expr.isEmpty() || last == '+' || last == '−') && k.startsWith("0")) expr else expr + k
        }
        paintAmount()
    }

    val sheet = vbox(12) {
        background = round(C.BG, 24).apply { cornerRadii = floatArrayOf(dp(24).toFloat(), dp(24).toFloat(), dp(24).toFloat(), dp(24).toFloat(), 0f, 0f, 0f, 0f) }
        pad(16, 10, 16, 16)
        addView(View(context).apply { background = round(0xFFC5CFCB.toInt(), 2) }.lp(dp(36), dp(4), gravity = Gravity.CENTER_HORIZONTAL))
        // judul + toggle
        addView(hbox(10) {
            addView(text(if (rawId != null) "Cek & catat" else "Tambah transaksi", 18f, 800).lp(0, WRAP, 1f))
            addView(hbox(0) {
                background = round(0xFFE6EBE9.toInt(), 12)
                pad(3)
                outBtn.setOnClickListener { type = "out"; paintType(); paintAmount() }
                inBtn.setOnClickListener { type = "in"; paintType(); paintAmount() }
                addView(outBtn.lp(dp(74), dp(36)))
                addView(inBtn.lp(dp(74), dp(36)))
            })
            addView(iconButton(R.drawable.ic_close, "Tutup") { dialog.dismiss() })
        })
        // nominal
        addView(vbox(2) {
            background = round(C.SURFACE, 16)
            pad(16, 10)
            addView(exprView)
            addView(totalView)
        })
        // merchant + saran
        addView(merchant.lp(MATCH, dp(48)))
        val tops = db.topMerchants(8)
        if (tops.isNotEmpty()) {
            val row = hbox(8)
            for ((name, cid) in tops) {
                row.addView(text(name, 13f, 600).apply {
                    gravity = Gravity.CENTER
                    background = round(C.SURFACE, 16, C.BORDER, 1)
                    pad(12, 0)
                    onTap(16) {
                        merchant.setText(name); merchant.setSelection(name.length)
                        if (cid != null) { catId = cid; paintCats() }
                    }
                }.lp(WRAP, dp(34)))
            }
            addView(HorizontalScrollView(context).apply { isHorizontalScrollBarEnabled = false; addView(row) })
        }
        // kategori
        val catRow = hbox(8)
        val options = listOf<Pair<Long?, String>>(null to "Otomatis") + cats.map { it.id to Style.title(it.name) }
        for ((id, label) in options) {
            val c = chip(label, id == catId) {}.apply { contentDescription = "Kategori $label" }
            c.setOnClickListener { catId = id; paintCats() }
            catChips += id to c
            catRow.addView(c.lp(WRAP, dp(36)))
        }
        addView(HorizontalScrollView(context).apply { isHorizontalScrollBarEnabled = false; addView(catRow) })
        // tanggal + catatan
        addView(hbox(8) {
            addView(hbox(6) {
                background = round(C.SURFACE, 12, C.BORDER, 1)
                pad(12, 0)
                addView(icon(R.drawable.ic_calendar, C.MUTED2, 16))
                addView(dateView)
                contentDescription = "Ubah tanggal"
                onTap(12) {
                    val z = Instant.ofEpochMilli(occurred).atZone(ZoneId.systemDefault())
                    DatePickerDialog(this@showAddSheet, { _, y, mo, d ->
                        TimePickerDialog(this@showAddSheet, { _, h, mi ->
                            occurred = LocalDate.of(y, mo + 1, d).atTime(h, mi).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
                            paintDate()
                        }, z.hour, z.minute, true).show()
                    }, z.year, z.monthValue - 1, z.dayOfMonth).apply { datePicker.maxDate = System.currentTimeMillis() }.show()
                }
            }.lp(WRAP, dp(40)))
            addView(View(context).lp(0, 1, 1f))
            addView(hbox(6) {
                background = round(C.SURFACE, 12, C.BORDER, 1)
                pad(12, 0)
                addView(icon(R.drawable.ic_edit, C.MUTED2, 16))
                addView(text("Catatan", 13f, 600))
                onTap(12) {
                    noteOpen = !noteOpen
                    note.visibility = if (noteOpen) View.VISIBLE else View.GONE
                    if (noteOpen) note.requestFocus()
                }
            }.lp(WRAP, dp(40)))
        })
        addView(note.lp(MATCH, dp(48)))
        // keypad
        val keys = listOf(
            listOf("1", "2", "3", "⌫"), listOf("4", "5", "6", "+"),
            listOf("7", "8", "9", "−"), listOf("000", "0", "EQ", "OK"),
        )
        addView(vbox(8) {
            for (r in keys) addView(hbox(8) {
                for (k in r) {
                    val v: View = when (k) {
                        "⌫" -> android.widget.FrameLayout(context).apply {
                            background = round(0xFFE6EBE9.toInt(), 14)
                            contentDescription = "Hapus satu angka"
                            addView(icon(R.drawable.ic_backspace, C.INK, 22).flp(dp(22), dp(22), Gravity.CENTER))
                            onTap(14) { press("⌫") }
                        }
                        "OK" -> android.widget.FrameLayout(context).apply {
                            background = round(C.PRIMARY, 14)
                            contentDescription = "Simpan transaksi"
                            addView(icon(R.drawable.ic_check, C.SURFACE, 24).flp(dp(24), dp(24), Gravity.CENTER))
                            onTap(14, light = true) { save() }
                        }
                        "EQ" -> eqKey.apply {
                            background = round(0xFFE6EBE9.toInt(), 14)
                            onTap(14) { press(eqKey.text.toString()) }
                        }
                        "+", "−" -> text(k, 22f, 700, C.PRIMARY_DARK).apply {
                            gravity = Gravity.CENTER
                            background = round(C.PRIMARY_SOFT, 14)
                            contentDescription = if (k == "+") "Tambah" else "Kurang"
                            onTap(14) { press(k) }
                        }
                        else -> text(k, 22f, 600).apply {
                            gravity = Gravity.CENTER
                            background = round(C.SURFACE, 14)
                            onTap(14) { press(k) }
                        }
                    }
                    addView(v.lp(0, dp(52), 1f))
                }
            })
        })
    }

    paintType(); paintAmount(); paintDate(); paintCats()
    dialog.setContentView(sheet)
    dialog.window?.apply {
        setBackgroundDrawable(ColorDrawable(0))
        setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        setGravity(Gravity.BOTTOM)
        setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE or WindowManager.LayoutParams.SOFT_INPUT_STATE_HIDDEN)
        setWindowAnimations(android.R.style.Animation_InputMethod)
    }
    dialog.show()
}
