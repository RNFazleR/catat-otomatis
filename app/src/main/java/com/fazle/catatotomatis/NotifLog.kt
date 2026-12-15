package com.fazle.catatotomatis

import android.content.Context
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * Catatan singkat 50 notifikasi keuangan terakhir dan apa yang terjadi padanya (tercatat, perlu dicek, dilewati + alasan).
 * Hanya disimpan di folder privat app ini, tidak pernah dikirim ke mana pun. Untuk mencari tahu kenapa transaksi tidak masuk.
 */
object NotifLog {
    private const val MAX = 50
    private val FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")

    @Synchronized
    fun add(ctx: Context, pkg: String, outcome: String, text: String) {
        val f = File(ctx.filesDir, "notif_log.txt")
        val line = "${LocalDateTime.now().format(FMT)} | $pkg | $outcome | ${text.replace('\n', ' ').take(300)}"
        val lines = (if (f.exists()) f.readLines() else emptyList()) + line
        f.writeText(lines.takeLast(MAX).joinToString("\n", postfix = "\n"))
    }
}
