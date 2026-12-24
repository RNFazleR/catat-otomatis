package com.fazle.catatotomatis

import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

data class Payment(val id: Long, val debtId: Long, val amount: Long, val date: String, val txId: Long?)

/** kind: "hutang" (aku yang bayar) | "piutang" (orang lain yang bayar). Tanggal yyyy-MM-dd. */
data class Debt(
    val id: Long, val kind: String, val person: String, val amount: Long, val startDate: String, val dueDate: String?,
    val note: String?, val remind: Boolean, val startTxId: Long?, val payments: List<Payment>,
) {
    val paid get() = payments.sumOf { it.amount }
    val remaining get() = (amount - paid).coerceAtLeast(0)
    val settled get() = remaining == 0L
    val isHutang get() = kind == "hutang"
}

/** atMs: saat nilainya diisi; transaksi sesudahnya ikut mengubah saldo. */
data class AssetValue(val id: Long, val assetId: Long, val value: Long, val date: String, val atMs: Long = 0)

/** Uang masuk (+) / keluar (−) dari satu tempat uang. */
data class Flow(val date: String, val atMs: Long, val delta: Long)

/** account terisi = saldo ikut transaksi: nilai terakhir yang diisi user ± flows sesudahnya. */
data class Asset(
    val id: Long, val kind: String, val name: String, val include: Boolean, val remind: Boolean, val values: List<AssetValue>,
    val account: String? = null, val flows: List<Flow> = emptyList(),
) {
    /** Tempat uang (bisa langsung dipakai), bukan investasi/barang. */
    val isMoney get() = kind in MONEY_KINDS
    /** Nilai terbaru (urut tanggal lalu id). */
    val latest get() = values.maxWithOrNull(compareBy<AssetValue> { it.date }.thenBy { it.id })
    val value get() = latest?.let { from(it) } ?: 0L

    companion object {
        val MONEY_KINDS = setOf("tabungan", "ewallet", "tunai")
    }

    fun from(v: AssetValue, untilDay: String? = null): Long =
        v.value + flows.filter { it.atMs > v.atMs && (untilDay == null || it.date <= untilDay) }.sumOf { it.delta }
}

/** Hitungan kekayaan bersih. Logika murni, diuji di LogicTest. */
object Wealth {
    fun assetValueAt(a: Asset, day: LocalDate): Long =
        a.values.filter { it.date <= day.toString() }.maxWithOrNull(compareBy<AssetValue> { it.date }.thenBy { it.id })
            ?.let { a.from(it, day.toString()) } ?: 0L

    /** Sisa pinjaman per tanggal tertentu (0 bila belum dipinjam). */
    fun remainingAt(d: Debt, day: LocalDate): Long {
        if (d.startDate > day.toString()) return 0
        return (d.amount - d.payments.filter { it.date <= day.toString() }.sumOf { it.amount }).coerceAtLeast(0)
    }

    data class Snapshot(val assets: Long, val piutang: Long, val hutang: Long) {
        val net get() = assets + piutang - hutang
    }

    fun snapshot(assets: List<Asset>, debts: List<Debt>, day: LocalDate): Snapshot = Snapshot(
        assets.filter { it.include }.sumOf { assetValueAt(it, day) },
        debts.filter { !it.isHutang }.sumOf { remainingAt(it, day) },
        debts.filter { it.isHutang }.sumOf { remainingAt(it, day) },
    )

    /** Kekayaan bersih di akhir tiap bulan (bulan berjalan: hari ini), `count` bulan terakhir. */
    fun history(assets: List<Asset>, debts: List<Debt>, today: LocalDate, count: Int = 6): List<Pair<YearMonth, Long>> =
        (count - 1 downTo 0).map { back ->
            val ym = YearMonth.from(today).minusMonths(back.toLong())
            val day = if (back == 0) today else ym.atEndOfMonth()
            ym to snapshot(assets, debts, day).net
        }

    fun daysSince(date: String?, today: LocalDate): Long? = date?.let { ChronoUnit.DAYS.between(LocalDate.parse(it), today) }

    /** Aset dianggap basi bila tidak diperbarui lebih dari 30 hari. */
    fun isStale(a: Asset, today: LocalDate) = (daysSince(a.latest?.date, today) ?: 0) > 30

    /** Selisih nilai sekarang dengan nilai di akhir bulan lalu; null bila belum ada nilai bulan lalu. */
    fun changeSinceLastMonth(a: Asset, today: LocalDate): Long? {
        val endPrev = YearMonth.from(today).minusMonths(1).atEndOfMonth()
        if (a.values.none { it.date <= endPrev.toString() }) return null
        return a.value - assetValueAt(a, endPrev)
    }

    /** Hari menuju jatuh tempo (negatif = lewat); null bila tanpa tenggat. */
    fun daysToDue(d: Debt, today: LocalDate): Long? = d.dueDate?.let { ChronoUnit.DAYS.between(today, LocalDate.parse(it)) }
}
