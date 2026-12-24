package com.fazle.catatotomatis

import android.app.Notification
import android.os.Bundle
import android.os.Parcelable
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
        // Notifikasi yang masih tampil (mis. masuk saat layanan mati) ikut diperiksa; duplikat diabaikan oleh Db.
        try { activeNotifications?.forEach { handle(it) } } catch (e: Exception) { Log.w(TAG, "Gagal membaca notifikasi aktif", e) }
    }

    override fun onListenerDisconnected() {
        if (instance === this) instance = null
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        sbn?.let { handle(it) }
    }

    private fun handle(sbn: StatusBarNotification) {
        if (sbn.packageName !in Parsers.WATCHED_PACKAGES) return
        val source = Sources.of(sbn.packageName)
        val prefs = Prefs(this)
        if (source != null && source in prefs.disabledSources) return // dimatikan user di Lainnya
        val n = sbn.notification
        val texts = textsOf(n)
        if (texts.isEmpty()) { NotifLog.add(this, sbn.packageName, "dilewati: tanpa teks", n.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()); return }
        prefs.markRead(sbn.packageName)
        // Waktu kejadian dari app (lebih stabil saat notifikasi diperbarui), fallback waktu tampil.
        val whenMs = n.`when`.takeIf { it > 0 } ?: sbn.postTime
        for (text in texts) {
            if (source == "email" && !Sources.isReceiptEmail(text)) continue // email biasa & promo diabaikan (tidak dicatat di log: isinya pribadi)
            try {
                val parsed = Parsers.parse(sbn.packageName, text, whenMs)
                val result = Db.get(this).processNotification(sbn.packageName, text, whenMs, parsed)
                NotifLog.add(this, sbn.packageName, when {
                    result == null -> if (Sources.isPromo(text)) "dilewati: promo" else "dilewati: tanpa nominal"
                    result.merged -> "digabung ke transaksi ${result.tx?.id}"
                    result.duplicate -> "dilewati: duplikat"
                    result.tx != null -> "tercatat ${result.tx.amount}"
                    else -> "perlu dicek"
                }, text)
                result ?: continue
                if (result.merged) result.tx?.let { Notifier.recorded(this, it) } // perbarui notifikasi "Tercatat" yang tadi
                if (!result.duplicate) {
                    if (result.tx != null) {
                        Log.i(TAG, "Tercatat ${result.tx.type} ${result.tx.amount} dari ${sbn.packageName}")
                        Notifier.recorded(this, result.tx)
                    } else {
                        Notifier.needsCheck(this, sbn.packageName)
                    }
                }
                for (alert in result.alerts) Notifier.budgetAlert(this, alert)
            } catch (e: Exception) {
                Log.w(TAG, "Gagal memproses notifikasi dari ${sbn.packageName}", e)
                NotifLog.add(this, sbn.packageName, "error: ${e.javaClass.simpleName} ${e.message}", text)
            }
        }
    }

    companion object {
        private const val TAG = "CatatOtomatis"

        @Volatile
        var instance: NotifListener? = null

        /**
         * Teks yang diproses dari satu notifikasi. Notifikasi bertumpuk (InboxStyle) atau bergaya chat
         * (MessagingStyle) bisa berisi beberapa transaksi: tiap baris diproses sendiri.
         * Ringkasan grup ("3 notifikasi baru") tanpa baris dilewati karena isinya ada di notifikasi anaknya.
         */
        fun textsOf(n: Notification): List<String> {
            val e = n.extras
            val title = e.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
            fun join(body: String) = listOf(title, body).filter { it.isNotBlank() }.joinToString(". ")

            val lines = e.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)?.map { it.toString() }?.filter { it.isNotBlank() }.orEmpty()
            @Suppress("DEPRECATION")
            val messages = (e.getParcelableArray(Notification.EXTRA_MESSAGES) as Array<Parcelable>?)
                ?.mapNotNull { (it as? Bundle)?.getCharSequence("text")?.toString() }?.filter { it.isNotBlank() }.orEmpty()
            val many = lines.ifEmpty { messages }
            if (many.size > 1) return many.map(::join)

            if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return emptyList()
            val body = e.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
                ?: e.getCharSequence(Notification.EXTRA_TEXT)?.toString()
                ?: many.firstOrNull()
                ?: ""
            return listOf(join(body)).filter { it.isNotBlank() }
        }
    }
}
