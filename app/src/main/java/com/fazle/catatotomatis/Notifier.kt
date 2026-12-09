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

    private fun ensureChannel(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CH) == null) {
            nm.createNotificationChannel(NotificationChannel(CH, "Pengingat anggaran", NotificationManager.IMPORTANCE_HIGH))
        }
    }

    fun budgetAlert(ctx: Context, alert: Alert) {
        if (!Prefs(ctx).alerts) return
        if (ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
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
