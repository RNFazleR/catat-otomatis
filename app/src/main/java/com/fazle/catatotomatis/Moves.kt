package com.fazle.catatotomatis

import java.time.Duration
import java.time.OffsetDateTime

/** Tempat menyimpan uang: satu per bank/e-wallet (nama parser, mis. "bni"), ditambah "tunai". */
object Accounts {
    const val CASH = "tunai"
    val WALLETS = setOf("gopay", "ovo", "dana", "shopeepay", "linkaja", "flip")
    /** Semua yang bisa dipilih. Email bukan tempat uang. */
    val ALL: List<String> = Sources.LABELS.keys.filter { it != "email" } + CASH

    // DANA harus kapital: "dana" kecil berarti uang biasa.
    private val NAMES: List<Pair<Regex, String>> = listOf(
        "GO-?PAY" to "gopay", "SHOPEE ?PAY" to "shopeepay", "LINK ?AJA" to "linkaja", "OVO" to "ovo",
        "LIVIN|MANDIRI" to "mandiri", "BRIMO|BRI" to "bri", "BNI|WONDR" to "bni", "JAGO" to "jago", "SEA ?BANK" to "seabank",
        "JENIUS" to "jenius", "FLIP" to "flip", "BSI" to "bsi", "OCTO|CIMB" to "octo", "NEO" to "neo", "BLU" to "blu", "BCA" to "bca",
        "TUNAI|CASH" to CASH,
    ).map { (p, a) -> Regex("\\b(?:$p)\\b", RegexOption.IGNORE_CASE) to a } + (Regex("\\bDANA\\b") to "dana")

    /** "GoPay • 62***" -> "gopay"; null bila tidak menyebut bank/e-wallet yang dikenal. */
    fun find(text: String?, except: String? = null): String? =
        text?.let { t -> NAMES.firstOrNull { (re, a) -> a != except && re.containsMatchIn(t) }?.second }

    private val WALLET_NAME = Regex(
        """^(?:top[- ]?up\s+)?(GO-?PAY|OVO|DANA|SHOPEE ?PAY|LINK ?AJA)(?:\s+(?:TOP ?UP|CASH)\b.*|[\s\-/]*\d.*|\s*)$""", RegexOption.IGNORE_CASE,
    )

    /** Penerima yang jelas-jelas e-wallet ("GOPAY TOPUP", "DANA 0812…"), bukan toko yang kebetulan memuat namanya. */
    fun walletPayee(merchant: String?): String? = merchant?.let { WALLET_NAME.find(it.trim()) }?.let { find(it.groupValues[1].uppercase()) }

    private val MOVE_HINT = Regex("""\btop[- ]?up\b|isi saldo|tarik tunai""", RegexOption.IGNORE_CASE)

    /** Tebakan (dari, ke) untuk notifikasi "Perlu dicek" yang tampak seperti top-up/tarik tunai; null bila bukan. */
    fun guessMove(source: String?, text: String): Pair<String?, String?>? {
        if (!MOVE_HINT.containsMatchIn(text)) return null
        val self = source?.takeIf { it in ALL }
        if (Regex("tarik tunai", RegexOption.IGNORE_CASE).containsMatchIn(text)) return self to CASH
        val other = find(text, except = self)
        return if (self in WALLETS) other to self else self to other
    }
}

/**
 * Pindah uang antar tempat milik sendiri (top-up, tarik tunai, transfer antar rekening).
 * Satu perpindahan bisa dikabarkan sampai tiga kali (app bank, email bank, app e-wallet): disatukan jadi satu transaksi.
 */
object Moves {
    /** Pasangan (dari, ke). Untuk transaksi biasa hanya satu sisi yang terisi. */
    fun sides(t: Tx): Pair<String?, String?> = when {
        t.isMove -> t.account to t.toAccount
        t.type == "out" -> t.account to null
        else -> null to t.account
    }

    private fun minutesApart(a: String, b: String): Double = try {
        Math.abs(Duration.between(OffsetDateTime.parse(a), OffsetDateTime.parse(b)).toMillis()) / 60_000.0
    } catch (e: Exception) {
        Double.MAX_VALUE
    }

    /** Apakah kabar baru `p` membicarakan transaksi `t` yang sudah tercatat? */
    fun same(t: Tx, p: Parsed): Boolean {
        if (t.isManual || t.isLoan || t.amount != p.amount) return false
        val apart = minutesApart(t.occurredAt, p.occurredAt)
        // App yang sama biasanya berarti transaksi lain, kecuali e-wallet mengabari satu top-up dua kali (salah satunya tanpa asal uang).
        if (p.parser in t.seen) return t.isMove && p.move && p.type == "in" && t.toAccount == p.self && (t.account == null || p.other == null) && apart < 1
        val emailAndApp = ("email" in t.seen) != (p.parser == "email")
        val (from, to) = sides(t)
        if (from == null && to == null) return !t.isMove && t.type == p.type && emailAndApp && apart < 15
        val out = p.type == "out"
        val mine = if (out) from else to
        val theirs = if (out) to else from
        if (theirs == p.self) return false
        if (p.other != null && theirs != null && p.other != theirs) return false
        if (mine != null) return mine == p.self && (t.isMove || emailAndApp) && apart < 15 // sisi yang sama: email + app
        // Sisi seberangnya: makin tidak jelas itu top-up, makin rapat waktunya harus berdekatan.
        val window = when { p.other == theirs -> 15; p.move || t.isMove -> 5; else -> 2 }
        return apart < window
    }

    /** Lengkapi `t` dengan keterangan dari `p` (sudah dipastikan `same`). */
    fun merge(t: Tx, p: Parsed): Tx {
        val (f, d) = sides(t)
        val out = p.type == "out"
        val from = f ?: if (out) p.self else p.other
        val to = d ?: if (out) p.other else p.self
        val seen = t.seen + p.parser
        val move = t.isMove || p.move || (from != null && to != null)
        return if (move) asMove(t, from, to).copy(seen = seen) else t.copy(seen = seen, account = from ?: to)
    }

    fun asMove(t: Tx, from: String?, to: String?): Tx =
        t.copy(transfer = Tx.MOVE, type = if (from != null) "out" else "in", account = from, toAccount = to, categoryId = null, categoryName = null)

    fun title(t: Tx): String {
        val from = t.account?.let { Sources.label(it) }
        val to = t.toAccount?.let { Sources.label(it) }
        return when {
            from != null && to != null -> "$from → $to"
            to != null -> "Pindah ke $to"
            from != null -> "Pindah dari $from"
            else -> t.merchant ?: "Pindah uang"
        }
    }

    /**
     * Rapikan riwayat lama: top-up yang dulu tercatat sebagai pengeluaran/pemasukan jadi pindah uang, dan kabar gandanya disatukan.
     * rows = transaksi (urut waktu) + hasil baca ulang teks notifikasinya. Hasil: yang berubah, dan id yang dilebur -> id tujuannya.
     */
    fun tidy(rows: List<Pair<Tx, Parsed>>): Pair<List<Tx>, Map<Long, Long>> {
        val kept = ArrayList<Tx>()
        val merged = LinkedHashMap<Long, Long>()
        for ((t, raw) in rows) {
            val p = raw.copy(amount = t.amount, occurredAt = t.occurredAt) // nominal bisa sudah dikoreksi user
            val i = kept.indexOfFirst { (it.isMove || p.move) && same(it, p) }
            if (i >= 0) {
                kept[i] = merge(kept[i], p)
                merged[t.id] = kept[i].id
            } else {
                val (from, to) = p.sides
                kept += if (p.move) asMove(t, from, to) else t
            }
        }
        val before = rows.associate { it.first.id to it.first }
        return kept.filter { it != before[it.id] } to merged
    }
}
