package com.fazle.catatotomatis

/** Nama tampilan sumber (parser) + tebakan merchant untuk notifikasi yang belum terbaca. */
object Sources {
    val LABELS: Map<String, String> = linkedMapOf(
        "bca" to "BCA", "mandiri" to "Livin’ Mandiri", "bri" to "BRImo", "bni" to "BNI wondr",
        "gopay" to "GoPay", "ovo" to "OVO", "dana" to "DANA", "shopeepay" to "ShopeePay",
        "jago" to "Jago", "seabank" to "SeaBank", "blu" to "blu", "jenius" to "Jenius", "linkaja" to "LinkAja",
        "flip" to "Flip", "bsi" to "BSI", "octo" to "OCTO", "neo" to "neo+", "email" to "Email",
    )
    val INITIALS: Map<String, String> = mapOf(
        "bca" to "BC", "mandiri" to "MD", "bri" to "BR", "bni" to "BN",
        "gopay" to "GP", "ovo" to "OV", "dana" to "DA", "shopeepay" to "SP", "email" to "EM", "tunai" to "Tn",
    )

    /** Package -> nama parser, mis. "id.dana" -> "dana". */
    fun of(pkg: String?): String? = Parsers.BUILTIN.firstOrNull { pkg in it.packages }?.name

    fun packagesOf(source: String): Set<String> = Parsers.BUILTIN.firstOrNull { it.name == source }?.packages ?: emptySet()

    /** Label untuk nama parser, package, atau "manual". */
    fun label(sourceOrPkg: String?): String = when {
        sourceOrPkg == null -> "-"
        sourceOrPkg == "manual" -> "manual"
        sourceOrPkg == Accounts.CASH -> "Tunai"
        LABELS.containsKey(sourceOrPkg) -> LABELS.getValue(sourceOrPkg)
        else -> of(sourceOrPkg)?.let { LABELS[it] } ?: sourceOrPkg
    }

    fun initials(sourceOrPkg: String?): String =
        INITIALS[sourceOrPkg] ?: INITIALS[of(sourceOrPkg)] ?: (of(sourceOrPkg) ?: sourceOrPkg ?: "?").take(2).uppercase()

    private val MERCHANT = Regex(
        """\b(?:ke|di|dari)\s+([A-Z0-9][A-Z0-9&'.\- ]{1,40}?)(?=\s+(?:telah|berhasil|sukses|pada|tgl|tanggal|sebesar)\b|[.,!]|$)""",
    )

    /** "... Rp45.000 ke WARUNG BU SRI telah berhasil." -> "WARUNG BU SRI". Hanya huruf kapital agar tidak salah tangkap. */
    fun guessMerchant(text: String): String? =
        MERCHANT.find(text)?.groupValues?.get(1)?.trim()?.let { Parsers.cleanMerchant(it) }?.ifBlank { null }

    private val RECEIPT = Regex(
        """pembayaran|berhasil|transaksi|tagihan|struk|invoice|receipt|pesanan|order|terima kasih|transfer|top ?up|debit|kredit|bukti|lunas""",
        RegexOption.IGNORE_CASE,
    )
    private val PROMO = Regex(
        """promo|diskon|voucher|cashback (?:hingga|s\.?d|up to)|hemat|gratis ongkir|flash ?sale|newsletter|penawaran|potongan|kupon|berlangganan sekarang|\bklaim\b""",
        RegexOption.IGNORE_CASE,
    )

    /** Email yang tampak seperti struk/bukti transaksi, bukan promo. Hanya ini yang masuk antrean. */
    fun isReceiptEmail(text: String): Boolean = Parsers.looksLikeMoney(text) && RECEIPT.containsMatchIn(text) && !isPromo(text)

    /** Promo/iklan dari app keuangan: punya nominal tapi bukan transaksi. */
    fun isPromo(text: String): Boolean = PROMO.containsMatchIn(text)
}
