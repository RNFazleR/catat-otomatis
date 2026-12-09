package com.fazle.catatotomatis

import android.Manifest
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * Pengingat harian (sekitar jam 09.00, tidak harus tepat):
 * - hutang/piutang yang jatuh tempo besok atau hari ini,
 * - tanggal 1: perbarui nilai aset.
 * Semua dihitung di HP.
 */
object Reminders {
    private const val CH = "reminders"

    fun schedule(ctx: Context) {
        val am = ctx.getSystemService(AlarmManager::class.java) ?: return
        val zone = ZoneId.systemDefault()
        var next = LocalDate.now().atTime(LocalTime.of(9, 0)).atZone(zone)
        if (next.toInstant().toEpochMilli() <= System.currentTimeMillis()) next = next.plusDays(1)
        am.setInexactRepeating(AlarmManager.RTC, next.toInstant().toEpochMilli(), AlarmManager.INTERVAL_DAY, pending(ctx))
    }

    private fun pending(ctx: Context) = PendingIntent.getBroadcast(
        ctx, 7, Intent(ctx, ReminderReceiver::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** Teks pengingat untuk hari ini (dipisah agar mudah diuji). */
    fun messages(debts: List<Debt>, assets: List<Asset>, today: LocalDate): List<Pair<String, String>> {
        val out = ArrayList<Pair<String, String>>()
        for (d in debts) {
            if (!d.remind || d.settled) continue
            val days = Wealth.daysToDue(d, today) ?: continue
            if (days != 0L && days != 1L) continue
            val whenText = if (days == 0L) "hari ini" else "besok"
            val title = if (d.isHutang) "Bayar hutang ke ${d.person} $whenText" else "Piutang ${d.person} jatuh tempo $whenText"
            out += title to "Sisa ${Calc.rupiah(d.remaining)}."
        }
        if (today.dayOfMonth == 1) {
            val due = assets.filter { it.remind && it.include }
            if (due.isNotEmpty()) out += "Saatnya perbarui nilai aset" to due.joinToString(", ") { it.name } + ". Cek di app tempatmu menyimpan."
        }
        return out
    }

    fun notifyAll(ctx: Context) {
        if (ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val db = Db.get(ctx)
        val msgs = messages(db.debts(), db.assets(), LocalDate.now())
        if (msgs.isEmpty()) return
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CH) == null) {
            nm.createNotificationChannel(NotificationChannel(CH, "Pengingat hutang & aset", NotificationManager.IMPORTANCE_DEFAULT))
        }
        val pi = PendingIntent.getActivity(
            ctx, 1, Intent(ctx, MainActivity::class.java).putExtra(MainActivity.EXTRA_TAB, "ASSET")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        msgs.forEachIndexed { i, (title, text) ->
            nm.notify(5000 + i, Notification.Builder(ctx, CH)
                .setSmallIcon(android.R.drawable.ic_menu_agenda)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(Notification.BigTextStyle().bigText(text))
                .setContentIntent(pi)
                .setAutoCancel(true)
                .build())
        }
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val result = goAsync()
        Thread {
            try { Reminders.notifyAll(ctx) } finally { result.finish() }
        }.start()
    }
}
