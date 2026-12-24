package com.fazle.catatotomatis

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager

object Notifier {
    enum class Channel(val id: String, val label: String, val importance: Int) {
        TX("tx_recorded", "Transaksi tercatat", NotificationManager.IMPORTANCE_DEFAULT),
        BUDGET("budget_alerts", "Pengingat anggaran", NotificationManager.IMPORTANCE_HIGH),
        REMINDER("reminders", "Pengingat utang & aset", NotificationManager.IMPORTANCE_DEFAULT),
    }

    private const val ID_PENDING = 7_000_001

    fun canPost(ctx: Context) =
        ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun open(ctx: Context, req: Int, extra: Pair<String, String>? = null): PendingIntent {
        val i = Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        extra?.let { i.putExtra(it.first, it.second) }
        return PendingIntent.getActivity(ctx, req, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    fun post(ctx: Context, channel: Channel, id: Int, title: String, text: String, pi: PendingIntent) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(channel.id, channel.label, channel.importance)) // aman diulang
        nm.notify(id, Notification.Builder(ctx, channel.id)
            .setSmallIcon(android.R.drawable.ic_menu_agenda)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setContentIntent(pi)
            .setVisibility(Notification.VISIBILITY_PRIVATE) // layar kunci tidak menampilkan isinya
            .setAutoCancel(true)
            .setOnlyAlertOnce(channel == Channel.TX) // pengingat besok & hari ini memakai id yang sama: keduanya harus berbunyi
            .build())
    }

    /** "Tercatat −Rp12.500 · Indomaret". Tap: buka detail transaksinya. */
    fun recorded(ctx: Context, tx: Tx) {
        val prefs = Prefs(ctx)
        if (!prefs.txNotif || !canPost(ctx)) return
        val sign = if (tx.type == "in") "+" else "−"
        val amount = if (prefs.hideAmounts) "Rp•••••" else Calc.rupiah(tx.amount)
        val pi = open(ctx, 100_000 + tx.id.toInt(), MainActivity.EXTRA_TX to tx.id.toString())
        if (tx.isMove) {
            post(ctx, Channel.TX, tx.id.toInt(), "Pindah uang $amount", "${Moves.title(tx)}. Tidak dihitung sebagai pengeluaran.", pi)
            return
        }
        val where = tx.merchant ?: Sources.label(tx.source)
        post(ctx, Channel.TX, tx.id.toInt(), "Tercatat $sign$amount", "$where · dari ${Sources.label(tx.source)}. Ketuk untuk ubah kategori.", pi)
    }

    /** Notifikasi keuangan terbaca tapi formatnya belum dikenal. Tap: buka "Perlu dicek". */
    fun needsCheck(ctx: Context, pkg: String) {
        if (!Prefs(ctx).txNotif || !canPost(ctx)) return
        val n = Db.get(ctx).failedNotifications().size
        if (n == 0) return
        post(ctx, Channel.TX, ID_PENDING, "$n transaksi perlu dicek", "Notifikasi dari ${Sources.label(pkg)} terbaca tapi belum bisa dicatat otomatis. Ketuk untuk mencatat.",
            open(ctx, 2, MainActivity.EXTRA_TAB to "PENDING"))
    }

    fun budgetAlert(ctx: Context, alert: Alert) {
        if (!Prefs(ctx).alerts || !canPost(ctx)) return
        val u = alert.usage
        val what = u.categoryName?.let { "Anggaran $it" } ?: "Anggaran bulan ini"
        val title = if (alert.threshold >= 100) "$what sudah habis" else "$what terpakai ${alert.threshold}%"
        val text = "Terpakai ${Calc.rupiah(u.spent)} dari ${Calc.rupiah(u.limit)}. " +
            if (u.remaining < 0) "Melebihi batas ${Calc.rupiah(-u.remaining)}." else "Sisa ${Calc.rupiah(u.remaining)}."
        post(ctx, Channel.BUDGET, (u.budgetId * 1000 + alert.threshold).toInt(), title, text, open(ctx, 0))
    }
}
