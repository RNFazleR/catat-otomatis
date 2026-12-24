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
    private const val CH = "budget_alerts"
    private const val CH_TX = "tx_recorded"
    private const val ID_PENDING = 7_000_001

    private fun canPost(ctx: Context) =
        ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    private fun ensureTxChannel(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CH_TX) == null) {
            nm.createNotificationChannel(NotificationChannel(CH_TX, "Transaksi tercatat", NotificationManager.IMPORTANCE_DEFAULT))
        }
    }

    private fun open(ctx: Context, req: Int, extra: Pair<String, String>?): PendingIntent {
        val i = Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        extra?.let { i.putExtra(it.first, it.second) }
        return PendingIntent.getActivity(ctx, req, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    private fun post(ctx: Context, id: Int, title: String, text: String, pi: PendingIntent) {
        ensureTxChannel(ctx)
        val n = Notification.Builder(ctx, CH_TX)
            .setSmallIcon(android.R.drawable.ic_menu_agenda)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(pi)
            .setVisibility(Notification.VISIBILITY_PRIVATE) // layar kunci tidak menampilkan isinya
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .build()
        ctx.getSystemService(NotificationManager::class.java).notify(id, n)
    }

    /** "Tercatat −Rp12.500 · Indomaret". Tap: buka detail transaksinya. */
    fun recorded(ctx: Context, tx: Tx) {
        val prefs = Prefs(ctx)
        if (!prefs.txNotif || !canPost(ctx)) return
        val sign = if (tx.type == "in") "+" else "−"
        val amount = if (prefs.hideAmounts) "Rp•••••" else Calc.rupiah(tx.amount)
        val pi = open(ctx, 100_000 + tx.id.toInt(), MainActivity.EXTRA_TX to tx.id.toString())
        if (tx.isMove) {
            post(ctx, tx.id.toInt(), "Pindah uang $amount", "${Moves.title(tx)}. Tidak dihitung sebagai pengeluaran.", pi)
            return
        }
        val where = tx.merchant ?: Sources.label(tx.source)
        post(ctx, tx.id.toInt(), "Tercatat $sign$amount", "$where · dari ${Sources.label(tx.source)}. Tap untuk ubah kategori.", pi)
    }

    /** Notifikasi keuangan terbaca tapi formatnya belum dikenal. Tap: buka "Perlu dicek". */
    fun needsCheck(ctx: Context, pkg: String) {
        if (!Prefs(ctx).txNotif || !canPost(ctx)) return
        val n = Db.get(ctx).failedNotifications().size
        if (n == 0) return
        post(ctx, ID_PENDING, "$n transaksi perlu dicek", "Notifikasi dari ${Sources.label(pkg)} terbaca tapi belum bisa dicatat otomatis. Tap untuk mencatat.",
            open(ctx, 2, MainActivity.EXTRA_TAB to "PENDING"))
    }

    private fun ensureChannel(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CH) == null) {
            nm.createNotificationChannel(NotificationChannel(CH, "Pengingat anggaran", NotificationManager.IMPORTANCE_HIGH))
        }
    }

    fun budgetAlert(ctx: Context, alert: Alert) {
        if (!Prefs(ctx).alerts) return
        if (!canPost(ctx)) return
        ensureChannel(ctx)
        val u = alert.usage
        val what = u.categoryName?.let { "Anggaran $it" } ?: "Anggaran bulan ini"
        val title = if (alert.threshold >= 100) "$what sudah habis" else "$what sudah ${alert.threshold}%"
        val text = "Terpakai ${Calc.rupiah(u.spent)} dari ${Calc.rupiah(u.limit)}. Sisa ${Calc.rupiah(u.remaining)}."
        val pi = PendingIntent.getActivity(
            ctx, 0, Intent(ctx, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = Notification.Builder(ctx, CH)
            .setSmallIcon(android.R.drawable.ic_menu_agenda)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setContentIntent(pi)
            .setAutoCancel(true)
            .build()
        ctx.getSystemService(NotificationManager::class.java).notify((u.budgetId * 1000 + alert.threshold).toInt(), n)
    }
}
