package com.fazle.catatotomatis

/** Aturan merchant -> kategori. origin: "default" | "learned". */
data class MerchantRule(val keyword: String, val categoryId: Long, val origin: String)

object Categorizer {
    val DEFAULT_CATEGORIES = listOf("makan", "transport", "belanja", "tagihan", "lainnya")
    const val FALLBACK = "lainnya"

    val DEFAULT_RULES: Map<String, List<String>> = mapOf(
        "makan" to listOf("gofood", "grabfood", "shopeefood", "kopi", "coffee", "cafe", "resto", "warung", "bakso", "ayam", "mcd", "kfc", "starbucks", "pizza"),
        "transport" to listOf("gojek", "goride", "gocar", "grab", "maxim", "krl", "mrt", "transjakarta", "pertamina", "shell", "parkir", "tol"),
        "belanja" to listOf("indomaret", "alfamart", "alfamidi", "tokopedia", "shopee", "lazada", "blibli", "superindo", "hypermart", "gomart"),
        "tagihan" to listOf("pln", "pdam", "bpjs", "telkomsel", "indihome", "xl", "indosat", "pulsa", "listrik", "internet"),
    )

    /** "GoFood - Ayam Geprek" -> "gofood ayam geprek" */
    fun normalize(s: String?): String =
        (s ?: "").lowercase().replace(Regex("[^a-z0-9]+"), " ").trim()

    /** Keyword cocok sebagai kata/frasa utuh di nama merchant (case-insensitive). */
    fun keywordMatches(merchantNorm: String, keyword: String): Boolean {
        val kw = normalize(keyword)
        return kw.isNotEmpty() && " $merchantNorm ".contains(" $kw ")
    }

    /** Aturan learned diutamakan, lalu keyword terpanjang. Null = pakai kategori fallback. */
    fun pick(merchant: String?, rules: List<MerchantRule>): MerchantRule? {
        val norm = normalize(merchant)
        if (norm.isEmpty()) return null
        return rules
            .sortedWith(compareBy<MerchantRule> { if (it.origin == "learned") 0 else 1 }.thenByDescending { it.keyword.length })
            .firstOrNull { keywordMatches(norm, it.keyword) }
    }
}
