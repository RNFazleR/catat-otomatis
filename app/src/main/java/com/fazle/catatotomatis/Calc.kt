package com.fazle.catatotomatis

import java.text.NumberFormat
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale
import kotlin.math.roundToLong

/** Hitungan murni (tanpa Android) agar mudah diuji. */
object Calc {
    val THRESHOLDS = listOf(80, 100)

    /** Persen dengan 1 desimal, mis. 32.5. */
    fun percent(spent: Long, limit: Long): Double =
        if (limit <= 0) 0.0 else (spent * 1000.0 / limit).roundToLong() / 10.0

    /** Ambang yang sudah terlewati pada persen ini. */
    fun crossed(percent: Double): List<Int> = THRESHOLDS.filter { percent >= it }

    /** Selisih persen terhadap bulan lalu; null bila bulan lalu 0 (tanpa pembagian nol). */
    fun diffPercent(current: Long, previous: Long): Double? =
        if (previous == 0L) null else ((current - previous) * 1000.0 / previous).roundToLong() / 10.0

    fun previousMonth(month: String): String = YearMonth.parse(month).minusMonths(1).toString()

    private val RP = NumberFormat.getIntegerInstance(Locale("in", "ID"))
    fun rupiah(v: Long): String = (if (v < 0) "-Rp" else "Rp") + RP.format(kotlin.math.abs(v))

    /** Sisa hari di bulan ini termasuk hari ini; 0 untuk bulan yang sudah lewat. */
    fun daysLeft(month: YearMonth, today: LocalDate): Int = when {
        month == YearMonth.from(today) -> month.lengthOfMonth() - today.dayOfMonth + 1
        month.isAfter(YearMonth.from(today)) -> month.lengthOfMonth()
        else -> 0
    }

    /** Jatah aman per hari, dibulatkan ke bawah per Rp100. */
    fun perDay(remaining: Long, daysLeft: Int): Long =
        if (daysLeft <= 0 || remaining <= 0) 0 else remaining / daysLeft / 100 * 100

    /** "45000+12000−5000" -> 52000. Mendukung + dan − (atau -). */
    fun evalExpr(expr: String): Long =
        Regex("""[+−-]?\d+""").findAll(expr).sumOf { m ->
            val s = m.value
            when (s[0]) {
                '−', '-' -> -s.substring(1).toLong()
                '+' -> s.substring(1).toLong()
                else -> s.toLong()
            }
        }

    /** Ringkas untuk sel kalender: 238000 -> "238rb", 2500000 -> "2,5jt". */
    fun compact(v: Long): String = when {
        v >= 1_000_000 -> String.format(Locale("in", "ID"), "%.1fjt", v / 1_000_000.0).replace(",0jt", "jt")
        v >= 1_000 -> "${(v + 500) / 1000}rb"
        else -> v.toString()
    }

    /** RFC 4180 + cegah formula spreadsheet. */
    fun csv(v: Any?): String {
        if (v == null) return ""
        var s = v.toString()
        if (v is String && s.isNotEmpty() && s[0] in "=+-@\t\r") s = "'$s"
        return if (s.any { it == '"' || it == ',' || it == '\n' || it == '\r' }) "\"" + s.replace("\"", "\"\"") + "\"" else s
    }
}
