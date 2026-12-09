package com.fazle.catatotomatis

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log

/**
 * Membaca notifikasi dari app bank/e-wallet saja (Parsers.WATCHED_PACKAGES),
 * lalu mencatatnya ke database lokal. Tidak ada data yang dikirim ke luar HP.
 */
class NotifListener : NotificationListenerService() {

    override fun onListenerConnected() {
        instance = this
        Reminders.schedule(this) // layanan ini hidup lagi setelah HP restart, jadi pengingat ikut terpasang lagi
    }

    override fun onListenerDisconnected() {
        if (instance === this) instance = null
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        sbn ?: return
        if (sbn.packageName !in Parsers.WATCHED_PACKAGES) return
        val source = Sources.of(sbn.packageName)
        if (source != null && source in Prefs(this).disabledSources) return // dimatikan user di Lainnya
        val n = sbn.notification
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        val text = textOf(n)
        if (text.isBlank()) return
        if (source == "email" && !Sources.isReceiptEmail(text)) return // email biasa & promo diabaikan
        try {
            val parsed = Parsers.parse(sbn.packageName, text, sbn.postTime)
            val result = Db.get(this).processNotification(sbn.packageName, text, sbn.postTime, parsed) ?: return
            if (result.tx != null && !result.duplicate) {
                Log.i(TAG, "Tercatat ${result.tx.type} ${result.tx.amount} dari ${sbn.packageName}")
            }
            for (alert in result.alerts) Notifier.budgetAlert(this, alert)
        } catch (e: Exception) {
            Log.w(TAG, "Gagal memproses notifikasi dari ${sbn.packageName}", e)
        }
    }

    companion object {
        private const val TAG = "CatatOtomatis"

        @Volatile
        var instance: NotifListener? = null

        fun isRunning() = instance != null

        /** Gabungan judul + isi (bigText bila ada) notifikasi. */
        fun textOf(n: Notification): String {
            val e = n.extras
            val title = e.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
            val body = e.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
                ?: e.getCharSequence(Notification.EXTRA_TEXT)?.toString()
                ?: e.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)?.joinToString(" ")
                ?: ""
            return listOf(title, body).filter { it.isNotBlank() }.joinToString(". ")
        }
    }
}
