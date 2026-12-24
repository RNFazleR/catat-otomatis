package com.fazle.catatotomatis

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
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
            val title = if (d.isHutang) "Bayar utang ke ${d.person} $whenText" else "Piutang ${d.person} jatuh tempo $whenText"
            out += title to "Sisa ${Calc.rupiah(d.remaining)}."
        }
        if (today.dayOfMonth == 1) {
            val due = assets.filter { it.remind && it.include }
            if (due.isNotEmpty()) out += "Saatnya perbarui nilai aset" to due.joinToString(", ") { it.name } + ". Cek di app tempatmu menyimpan."
        }
        return out
    }

    fun notifyAll(ctx: Context) {
        if (!Notifier.canPost(ctx)) return
        val db = Db.get(ctx)
        val pi = Notifier.open(ctx, 1, MainActivity.EXTRA_TAB to "ASSET")
        messages(db.debts(), db.assets(), LocalDate.now()).forEachIndexed { i, (title, text) ->
            Notifier.post(ctx, Notifier.Channel.REMINDER, 5000 + i, title, text, pi)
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
