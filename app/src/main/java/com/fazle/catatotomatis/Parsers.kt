package com.fazle.catatotomatis

import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Hasil parse satu notifikasi. occurredAt: waktu lokal ISO, mis. 2026-12-08T10:15:00+07:00. */
data class Parsed(
    val parser: String,
    val amount: Long,
    val type: String, // "in" | "out"
    val merchant: String?,
    val occurredAt: String,
    /** Pindah uang antar tempat milik sendiri (top-up): bukan pengeluaran/pemasukan. */
    val move: Boolean = false,
    /** Tempat uang di seberang bila disebut di teksnya, mis. top-up "via BNI" -> "bni". */
    val other: String? = null,
    /** Tempat uang yang berubah bila bukan app pengirimnya, mis. email struk wondr -> "bni". */
    val account: String? = null,
    /** Biaya di luar `amount` (biaya top-up). */
    val fee: Long = 0,
) {
    val self: String get() = account ?: parser
    /** (dari, ke) */
    val sides: Pair<String?, String?> get() = if (type == "out") self to other else other to self
}

/**
 * Aturan regex. Named group: amount (wajib), merchant, date, time, type.
 * type tetap ("in"/"out"), atau null = deteksi dari teks group `type`.
 * lines = cocokkan ke teks yang baris-barisnya dipertahankan (untuk email struk berformat label/nilai).
 * move = top-up dan sejenisnya; group `other` (atau merchant) menyebut tempat uang di seberangnya. account: lihat Parsed.
 */
data class Rule(
    val pattern: Regex, val type: String? = null, val merchant: String? = null, val lines: Boolean = false,
    val move: Boolean = false, val account: String? = null,
)

data class SourceParser(
    val name: String,
    val packages: Set<String>,
    val detect: Regex?,
    val rules: List<Rule>,
)

/**
 * Parser notifikasi bank/e-wallet lokal, berbasis regex.
 * Port dari backend (folder src/parsers). Format contoh ada di ParsersTest.
 */
object Parsers {
    private val ISO = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ssXXX")
    private val MONTHS = mapOf(
        "jan" to 1, "feb" to 2, "mar" to 3, "apr" to 4, "mei" to 5, "may" to 5, "jun" to 6, "jul" to 7,
        "agu" to 8, "agt" to 8, "aug" to 8, "sep" to 9, "okt" to 10, "oct" to 10, "nov" to 11, "des" to 12, "dec" to 12,
    )
    private val IN_KEYWORDS = Regex("(masuk|kredit|diterima|menerima|terima|top ?up|isi saldo|cashback|refund|pengembalian)", RegexOption.IGNORE_CASE)
    private val RUPIAH = Regex("""^(\d{1,3}(?:\.\d{3})+|\d+)(?:,(\d{1,2}))?$""")

    private fun r(p: String) = Regex(p, RegexOption.IGNORE_CASE)

    /** "Rp 1.250.000,00" -> 1250000. Null bila bukan nominal valid. */
    fun parseRupiah(raw: String?): Long? {
        if (raw == null) return null
        var s = raw.replace(Regex("rp\\.?|idr", RegexOption.IGNORE_CASE), "").replace(Regex("\\s"), "").removeSuffix(",-")
        s = s.trimEnd('.', ',')
        val m = RUPIAH.matchEntire(s) ?: return null
        val whole = m.groupValues[1].replace(".", "").toLongOrNull() ?: return null
        val cents = m.groupValues[2].takeIf { it.isNotEmpty() }?.padEnd(2, '0')?.toInt() ?: 0
        val value = whole + if (cents >= 50) 1 else 0
        return value.takeIf { it > 0 }
    }

    fun toLocalIso(epochMs: Long, zone: ZoneId = ZoneId.systemDefault()): String =
        Instant.ofEpochMilli(epochMs).atZone(zone).withNano(0).format(ISO)

    /** Tanggal yang didukung: 08/12/2026, 08-12-26, 08/12, 8 Des 2026. Fallback: waktu notifikasi diterima. */
    fun parseLocalDate(dateStr: String?, timeStr: String?, receivedMs: Long, zone: ZoneId = ZoneId.systemDefault()): String {
        val received = Instant.ofEpochMilli(receivedMs).atZone(zone)
        val fallback = received.withNano(0).format(ISO)
        if (dateStr.isNullOrBlank()) return fallback
        var d: Int
        var mo: Int
        var y: Int
        val numeric = Regex("""^(\d{1,2})[/-](\d{1,2})(?:[/-](\d{2,4}))?$""").matchEntire(dateStr.trim())
        if (numeric != null) {
            d = numeric.groupValues[1].toInt()
            mo = numeric.groupValues[2].toInt()
            y = numeric.groupValues[3].toIntOrNull() ?: received.year
        } else {
            val named = Regex("""^(\d{1,2})[\s-]+([a-z]{3})[a-z]*\.?[\s-]*(\d{2,4})?$""", RegexOption.IGNORE_CASE).matchEntire(dateStr.trim())
                ?: return fallback
            d = named.groupValues[1].toInt()
            mo = MONTHS[named.groupValues[2].lowercase()] ?: return fallback
            y = named.groupValues[3].toIntOrNull() ?: received.year
        }
        if (y < 100) y += 2000
        if (mo !in 1..12 || d !in 1..31) return fallback
        var hh = received.hour
        var mi = received.minute
        var ss = received.second
        if (timeStr != null) {
            val t = Regex("""^(\d{1,2})[:.](\d{2})(?:[:.](\d{2}))?$""").matchEntire(timeStr.trim()) ?: return fallback
            hh = t.groupValues[1].toInt()
            mi = t.groupValues[2].toInt()
            ss = t.groupValues[3].toIntOrNull() ?: 0
        }
        return try {
            LocalDateTime.of(y, mo, d, hh, mi, ss).atZone(zone).format(ISO)
        } catch (e: Exception) {
            fallback
        }
    }

    fun cleanMerchant(s: String?): String? {
        if (s == null) return null
        val v = s.replace(Regex("\\s+"), " ").trim(' ', ',', '.', ':', ';', '-', '!')
        return v.ifEmpty { null }
    }

    private fun MatchResult.g(name: String): String? = try {
        groups[name]?.value
    } catch (e: IllegalArgumentException) {
        null
    }

    fun applyRule(rule: Rule, text: String, receivedMs: Long, zone: ZoneId = ZoneId.systemDefault()): Parsed? {
        val m = rule.pattern.find(text) ?: return null
        val amount = parseRupiah(m.g("amount")) ?: return null
        val type = rule.type ?: if (IN_KEYWORDS.containsMatchIn(m.g("type") ?: "")) "in" else "out"
        return Parsed(
            parser = "",
            amount = amount,
            type = type,
            merchant = cleanMerchant(m.g("merchant")) ?: rule.merchant,
            occurredAt = parseLocalDate(m.g("date"), m.g("time"), receivedMs, zone),
            move = rule.move,
            other = if (rule.move) Accounts.find(m.g("other") ?: m.g("merchant")) else null,
            account = rule.account,
            fee = parseRupiah(m.g("fee")) ?: 0,
        )
    }

    // ---------------- Parser bawaan ----------------
    private const val A = """(?:Rp\.?|IDR)\s?(?<amount>[\d.,]+)"""
    /** Tanggal & jam di email struk wondr: "5 Desember 2026" atau "04-Des-2026", lalu "08:30:15 WIB". */
    private const val WONDR_WHEN = """\nTanggal\n(?<date>\d{1,2}[ -][A-Za-z]{3,9}[ -]\d{4})\nWaktu\n(?<time>\d{2}[:.]\d{2}(?:[:.]\d{2})?)"""

    val BUILTIN: List<SourceParser> = listOf(
        SourceParser(
            "bca", setOf("com.bca", "com.bca.mybca.omni", "com.bca.mybca.omni.android"), r("""\b(m-Transfer|m-BCA|myBCA|BCA)\b"""),
            listOf(
                Rule(r("""Transaksi Debit $A di (?<merchant>.+?) pada (?<date>\d{2}[/-]\d{2}[/-]\d{2,4}) (?<time>\d{2}[:.]\d{2}(?:[:.]\d{2})?)"""), "out"),
                Rule(r("""m-Transfer BERHASIL ke (?<merchant>.+?) $A (?<date>\d{2}[/-]\d{2}[/-]\d{2,4}) (?<time>\d{2}[:.]\d{2}(?:[:.]\d{2})?)"""), "out"),
                Rule(r("""Pembayaran (?<merchant>.+?) $A BERHASIL pada (?<date>\d{2}[/-]\d{2}[/-]\d{2,4}) (?<time>\d{2}[:.]\d{2}(?:[:.]\d{2})?)"""), "out"),
                Rule(r("""Dana masuk $A dari (?<merchant>.+?) pada (?<date>\d{2}[/-]\d{2}[/-]\d{2,4}) (?<time>\d{2}[:.]\d{2}(?:[:.]\d{2})?)"""), "in"),
            ),
        ),
        SourceParser(
            "mandiri", setOf("id.bmri.livin", "com.bankmandiri.livin"), r("""\b(Livin|Mandiri)\b"""),
            listOf(
                Rule(r("""Pembayaran berhasil! $A ke (?<merchant>.+?),? (?<date>\d{1,2} [A-Za-z]{3,9} \d{4}),? (?<time>\d{2}[:.]\d{2})"""), "out"),
                Rule(r("""Transfer $A ke (?<merchant>.+?) berhasil pada (?<date>\d{1,2} [A-Za-z]{3,9} \d{4}),? (?<time>\d{2}[:.]\d{2})"""), "out"),
                Rule(r("""Kamu menerima $A dari (?<merchant>.+?) pada (?<date>\d{1,2} [A-Za-z]{3,9} \d{4}),? (?<time>\d{2}[:.]\d{2})"""), "in"),
            ),
        ),
        SourceParser(
            "bri", setOf("id.co.bri.brimo"), r("""\b(BRImo|BRI)\b"""),
            listOf(
                Rule(r("""Pembayaran $A ke (?<merchant>.+?) tgl (?<date>\d{2}/\d{2}/\d{4}) (?<time>\d{2}:\d{2}(?::\d{2})?)"""), "out"),
                Rule(r("""Transfer ke (?<merchant>.+?) sebesar $A berhasil pada (?<date>\d{2}/\d{2}/\d{4}) (?<time>\d{2}:\d{2}(?::\d{2})?)"""), "out"),
                Rule(r("""menerima dana $A dari (?<merchant>.+?) pada (?<date>\d{2}/\d{2}/\d{4}) (?<time>\d{2}:\d{2}(?::\d{2})?)"""), "in"),
            ),
        ),
        SourceParser(
            "bni", setOf("id.bni.wondr", "src.com.bni"), r("""\b(BNI|wondr)\b"""),
            listOf(
                Rule(r("""Debit $A di (?<merchant>.+?) (?<date>\d{2}-\d{2}-\d{4}) (?<time>\d{2}:\d{2})"""), "out"),
                Rule(r("""Kredit $A dari (?<merchant>.+?) (?<date>\d{2}-\d{2}-\d{4}) (?<time>\d{2}:\d{2})"""), "in"),
                Rule(r("""Top-?up sebesar $A ke (?<merchant>.+?) udah berhasil"""), "out", move = true),
            ),
        ),
        SourceParser(
            "gopay", setOf("com.gojek.app", "com.gojek.gopay"), r("""\b(GoPay|Gojek|GoFood|GoRide|GoCar|GoMart|GoSend)\b"""),
            listOf(
                Rule(r("""Pembayaran $A ke (?<merchant>.+?) berhasil"""), "out"),
                Rule(r("""Kamu bayar $A untuk (?<merchant>.+?)\.?$"""), "out"),
                Rule(r("""Kamu terima $A dari (?<merchant>.+?)(?: via GoPay)?\.?$"""), "in"),
                Rule(r("""Top ?Up GoPay $A berhasil"""), "in", "Top Up GoPay", move = true),
                Rule(r("""Top ?up $A via (?<other>.+?) udah masuk"""), "in", "Top Up GoPay", move = true),
                Rule(r("""berhasil membayar $A di (?<merchant>.+?)(?: - gopay)?!?$"""), "out"),
                Rule(r("""menerima (?<merchant>Tabungan .+?) sebanyak $A"""), "in", move = true), // dari kantong tabungan sendiri
                Rule(r("""menerima (?<merchant>.+?) sebanyak $A"""), "in"),
            ),
        ),
        SourceParser(
            "ovo", setOf("ovo.id"), r("""\bOVO\b"""),
            listOf(
                Rule(r("""Pembayaran ke (?<merchant>.+?) sebesar $A berhasil\.?(?: (?<date>\d{2}/\d{2}/\d{2,4}) (?<time>\d{2}[:.]\d{2}))?"""), "out"),
                Rule(r("""Kamu menerima transfer sebesar $A dari (?<merchant>.+?)\.?$"""), "in"),
                Rule(r("""Top ?Up OVO(?: Cash)? $A berhasil"""), "in", "Top Up OVO", move = true),
            ),
        ),
        SourceParser(
            "dana", setOf("id.dana"), Regex("""\bDANA\b"""),
            listOf(
                Rule(r("""Pembayaran $A ke (?<merchant>.+?) berhasil pakai DANA"""), "out"),
                Rule(r("""Kamu dapat $A dari (?<merchant>.+?) di DANA"""), "in"),
                Rule(r("""Isi saldo DANA $A berhasil"""), "in", "Isi Saldo DANA", move = true),
            ),
        ),
        SourceParser(
            "shopeepay", setOf("com.shopeepay.id", "com.shopee.id"), r("""\bShopeePay\b"""),
            listOf(
                Rule(r("""Pembayaran sebesar $A untuk pesanan di (?<merchant>.+?) berhasil"""), "out"),
                Rule(r("""Pengembalian dana $A dari (?<merchant>.+?) telah masuk"""), "in"),
            ),
        ),
        // App keuangan lain: formatnya belum dikenal, jadi notifikasi ber-Rp masuk "Perlu dicek" dulu.
        SourceParser("jago", setOf("com.jago.digitalBanking"), null, emptyList()),
        SourceParser("seabank", setOf("id.co.bankbkemobile.digitalbank"), null, emptyList()),
        SourceParser("blu", setOf("com.bcadigital.blu"), null, emptyList()),
        SourceParser("jenius", setOf("com.btpn.dc"), null, emptyList()),
        SourceParser("linkaja", setOf("com.telkom.mwallet"), null, emptyList()),
        SourceParser("flip", setOf("id.flip"), null, emptyList()),
        SourceParser("bsi", setOf("com.bsm.activity2"), null, emptyList()),
        SourceParser("octo", setOf("id.co.cimbniaga.mobile.android"), null, emptyList()),
        SourceParser("neo", setOf("com.bnc.finance"), null, emptyList()),
        // Email: hanya struk bank yang formatnya dikenal yang dicatat otomatis; email struk lain masuk "Perlu dicek".
        SourceParser(
            "email", EMAIL_PACKAGES, null,
            listOf(
                // Struk QRIS wondr by BNI: label dan nilainya di baris terpisah.
                Rule(
                    r("""bayar pakai QRIS[\s\S]*?\nPenerima\n(?<merchant>[^\n]+)[\s\S]*?$WONDR_WHEN[\s\S]*?\nTotal\n$A"""),
                    "out", lines = true, account = "bni",
                ),
                // Top-up e-wallet dari wondr: penerima = nama akun, baris berikutnya "GoPay • 62***".
                Rule(
                    r("""top-up e-Wallet[\s\S]*?\nPenerima\n[^\n]+\n(?<merchant>[^\n•]+?)\s*(?:•[^\n]*)?\n[\s\S]*?$WONDR_WHEN[\s\S]*?\nNominal\n$A(?:\nBiaya[^\n]*\nRp\s?(?<fee>[\d.,]+))?"""),
                    "out", lines = true, move = true, account = "bni",
                ),
                // Bayar Virtual Account dari wondr: "SPinjam-RXXXX/..." -> "SPinjam".
                Rule(
                    r("""pembayaran pakai Virtual Account[\s\S]*?\nTujuan\n(?<merchant>[^\n]+?)(?:-R[A-Z0-9]{6,}[^\n]*)?\n[\s\S]*?$WONDR_WHEN[\s\S]*?\nTotal\n$A"""),
                    "out", lines = true, account = "bni",
                ),
            ),
        ),
    )

    /** Gmail, Outlook, Samsung Email. */
    val EMAIL_PACKAGES: Set<String> get() = setOf("com.google.android.gm", "com.microsoft.office.outlook", "com.samsung.android.email.provider")

    /** Package app yang notifikasinya dibaca. */
    val WATCHED_PACKAGES: Set<String> = BUILTIN.flatMap { it.packages }.toSet()

    /** Tanda notifikasi kemungkinan berisi transaksi (dipakai untuk daftar "belum terbaca"). */
    private val MONEY_HINT = Regex("""(?:Rp\.?|IDR)\s?\d""", RegexOption.IGNORE_CASE)
    fun looksLikeMoney(text: String) = MONEY_HINT.containsMatchIn(text)

    private fun run(p: SourceParser, text: String, lined: String, receivedMs: Long, zone: ZoneId): Parsed? {
        for (rule in p.rules) {
            val res = applyRule(rule, if (rule.lines) lined else text, receivedMs, zone) ?: continue
            // Bank membayar "GOPAY TOPUP" / "DANA 0812…" = mengisi e-wallet, bukan belanja.
            val wallet = if (res.type == "out" && !res.move && p.name !in Accounts.WALLETS) Accounts.walletPayee(res.merchant) else null
            return if (wallet != null) res.copy(parser = p.name, move = true, other = wallet) else res.copy(parser = p.name)
        }
        return null
    }

    /** Pilih parser dari package (lalu pola teks), kembalikan hasil atau null. */
    fun parse(pkg: String?, rawText: String, receivedMs: Long, zone: ZoneId = ZoneId.systemDefault(), parsers: List<SourceParser> = BUILTIN): Parsed? {
        val text = rawText.replace(Regex("\\s+"), " ").trim()
        if (text.isEmpty()) return null
        val lined = rawText.lines().map { it.replace(Regex("\\s+"), " ").trim() }.filter { it.isNotEmpty() }.joinToString("\n")
        val bySource = parsers.firstOrNull { pkg != null && pkg.lowercase() in it.packages }
        if (bySource != null) return run(bySource, text, lined, receivedMs, zone)
        val byDetect = parsers.firstOrNull { it.detect?.containsMatchIn(text) == true }
        byDetect?.let { p -> run(p, text, lined, receivedMs, zone)?.let { return it } }
        for (p in parsers) {
            if (p === byDetect) continue
            run(p, text, lined, receivedMs, zone)?.let { return it }
        }
        return null
    }

    /** Tebakan nominal pertama "Rp ..." untuk mengisi form tambah manual. */
    fun guessAmount(text: String): Long? =
        Regex("""(?:Rp\.?|IDR)\s?([\d.,]+)""", RegexOption.IGNORE_CASE).find(text)?.let { parseRupiah(it.groupValues[1]) }
}
