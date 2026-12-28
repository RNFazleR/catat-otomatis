package com.fazle.catatotomatis

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId

class LogicTest {
    private val wib = ZoneId.of("Asia/Jakarta")

    @Test
    fun semuaFixtureTerparseBenar() {
        for (c in Fixtures.CASES) {
            assertEquals(c.text, c.expected, Parsers.parse(c.pkg, c.text, c.receivedMs, wib))
        }
    }

    @Test
    fun judulNotifikasiDiDepanTidakMengganggu() {
        val c = Fixtures.CASES.first { it.expected.parser == "gopay" }
        assertEquals(c.expected, Parsers.parse(c.pkg, "GoPay. ${c.text}", c.receivedMs, wib))
    }

    @Test
    fun promoTanpaTransaksiTidakTercatat() {
        val promo = "Limit s.d. 2 Miliar di sini ✅. Kamu terpilih buat pake GoPay Pinjam BPKB dan dapetin limit s.d. 2 MILIAR. Tenang, pas ada kebutuhan dadakan. Ajukan!"
        assertNull(Parsers.parse("com.gojek.gopay", promo, 0L, wib))
        assertFalse(Parsers.looksLikeMoney(promo))
        assertNull(Parsers.parse("com.gojek.gopay", "Cashback Rp10.000 menantimu! Belanja sekarang", 0L, wib))
        assertTrue(Parsers.looksLikeMoney("Cashback Rp10.000 menantimu!"))
    }

    @Test
    fun nominalDanTanggal() {
        assertEquals(1250000L, Parsers.parseRupiah("Rp 1.250.000,00"))
        assertEquals(35500L, Parsers.parseRupiah("35.500"))
        assertEquals(75000L, Parsers.parseRupiah("75.000."))
        assertNull(Parsers.parseRupiah("abc"))
        assertEquals("2026-12-08T12:30:00+07:00", Parsers.parseLocalDate("8 Des 2026", "12:30", 0L, wib))
        assertEquals("2026-12-08T16:20:00+07:00", Parsers.parseLocalDate("08/12/26", "16.20", 0L, wib))
        assertEquals(27300L, Parsers.guessAmount("Bayar Rp 27.300 di toko"))
    }

    @Test
    fun kategoriMerchant() {
        val rules = Categorizer.DEFAULT_RULES.entries.flatMapIndexed { i, (_, kws) -> kws.map { MerchantRule(it, i + 1L, "default") } }
        // id: makan=1, transport=2, belanja=3, tagihan=4
        assertEquals(3L, Categorizer.pick("INDOMARET KEMANG", rules)?.categoryId)
        assertEquals(1L, Categorizer.pick("GoFood - Ayam Geprek Bu Rini", rules)?.categoryId)
        assertEquals(2L, Categorizer.pick("GoRide", rules)?.categoryId)
        assertEquals(4L, Categorizer.pick("PLN PRABAYAR", rules)?.categoryId)
        assertNull(Categorizer.pick("BUDI SANTOSO", rules))
        assertNull(Categorizer.pick("Tolong", rules)) // "tol" tidak cocok sebagian kata
        val learned = rules + MerchantRule("indomaret", 1L, "learned")
        assertEquals(1L, Categorizer.pick("INDOMARET KEMANG", learned)?.categoryId)
    }

    @Test
    fun hitungan() {
        assertEquals(32.5, Calc.percent(650000, 2000000), 0.0)
        assertEquals(116.7, Calc.percent(700000, 600000), 0.0)
        assertEquals(listOf(80), Calc.crossed(85.0))
        assertEquals(listOf(80, 100), Calc.crossed(110.0))
        assertEquals(-85.0, Calc.diffPercent(45000, 300000)!!, 0.0)
        assertNull(Calc.diffPercent(125000, 0))
        assertEquals("2026-12", Calc.previousMonth("2027-01"))
        assertEquals("Rp125.000", Calc.rupiah(125000))
        assertEquals("\"a,b\"", Calc.csv("a,b"))
        assertEquals("'=HYPERLINK(\"\"x\"\")".let { "\"$it\"" }, Calc.csv("=HYPERLINK(\"x\")"))
    }

    @Test
    fun hitunganBaru() {
        val dec = java.time.YearMonth.of(2026, 12)
        assertEquals(23, Calc.daysLeft(dec, java.time.LocalDate.of(2026, 12, 9)))
        assertEquals(31, Calc.daysLeft(dec, java.time.LocalDate.of(2026, 11, 30)))
        assertEquals(0, Calc.daysLeft(dec, java.time.LocalDate.of(2027, 1, 2)))
        assertEquals(43400L, Calc.perDay(1_000_000, 23)) // dibulatkan ke bawah per Rp100
        assertEquals(0L, Calc.perDay(-5000, 10))
        assertEquals(37000L, Calc.evalExpr("25000+15000−3000"))
        assertEquals(12000L, Calc.evalExpr("12000"))
        assertEquals(0L, Calc.evalExpr(""))
        assertEquals("1,2jt", Calc.compact(1_200_000))
        assertEquals("2jt", Calc.compact(2_000_000))
        assertEquals("46rb", Calc.compact(45_600))
        assertEquals("900", Calc.compact(900))
    }

    @Test
    fun tebakMerchantDanSumber() {
        assertEquals("WARUNG BU SRI", Sources.guessMerchant("Pembayaran Rp45.000 ke WARUNG BU SRI telah berhasil."))
        assertNull(Sources.guessMerchant("Promo spesial hari ini, cek sekarang"))
        assertEquals("dana", Sources.of("id.dana"))
        assertEquals("GoPay", Sources.label("com.gojek.app"))
        assertEquals("manual", Sources.label("manual"))
    }

    @Test
    fun kekayaanBersih() {
        val d = { s: String -> java.time.LocalDate.parse(s) }
        val tab = Asset(1, "tabungan", "Tabungan", true, true, listOf(
            AssetValue(1, 1, 10_000_000, "2026-10-05"), AssetValue(2, 1, 12_000_000, "2026-11-30"), AssetValue(3, 1, 11_000_000, "2026-12-03"),
        ))
        val motor = Asset(2, "properti", "Motor", false, true, listOf(AssetValue(4, 2, 9_000_000, "2026-10-01")))
        val hutang = Debt(1, "hutang", "Budi", 2_000_000, "2026-11-10", "2026-12-11", null, true, null,
            listOf(Payment(1, 1, 500_000, "2026-12-01", null)))
        val piutang = Debt(2, "piutang", "Sari", 300_000, "2026-12-02", null, null, true, null, emptyList())
        val today = d("2026-12-10")

        val s = Wealth.snapshot(listOf(tab, motor), listOf(hutang, piutang), today)
        assertEquals(11_000_000L, s.assets) // motor tidak dihitung
        assertEquals(1_500_000L, s.hutang)
        assertEquals(300_000L, s.piutang)
        assertEquals(9_800_000L, s.net)

        val h = Wealth.history(listOf(tab), listOf(hutang), today)
        assertEquals(6, h.size)
        assertEquals(0L, h[2].second) // September: belum ada apa-apa
        assertEquals(10_000_000L, h[3].second) // Oktober
        assertEquals(10_000_000L, h[4].second) // November: 12jt − hutang 2jt
        assertEquals(9_500_000L, h[5].second) // hari ini: 11jt − 1,5jt

        assertEquals(-1_000_000L, Wealth.changeSinceLastMonth(tab, today))
        assertFalse(Wealth.isStale(tab, today))
        assertTrue(Wealth.isStale(motor, today))
        assertEquals(1L, Wealth.daysToDue(hutang, today))
        assertEquals(1_500_000L, hutang.remaining)
    }

    @Test
    fun pengingatJatuhTempoDanAset() {
        val due = Debt(1, "hutang", "Budi", 1_000_000, "2026-11-01", "2026-12-11", null, true, null, emptyList())
        val mute = due.copy(id = 2, person = "Andi", remind = false)
        val lunas = due.copy(id = 3, person = "Sari", payments = listOf(Payment(1, 3, 1_000_000, "2026-12-01", null)))
        val nanti = due.copy(id = 4, person = "Dewi", dueDate = "2026-12-20")
        val emas = Asset(1, "emas", "Emas", true, true, listOf(AssetValue(1, 1, 5_000_000, "2026-11-01")))

        val m = Reminders.messages(listOf(due, mute, lunas, nanti), listOf(emas), java.time.LocalDate.of(2026, 12, 10))
        assertEquals(1, m.size)
        assertEquals("Bayar utang ke Budi besok", m[0].first)

        val awalBulan = Reminders.messages(emptyList(), listOf(emas), java.time.LocalDate.of(2027, 1, 1))
        assertEquals("Saatnya perbarui nilai aset", awalBulan.single().first)
    }

    @Test
    fun emailHanyaStruk() {
        assertTrue(Sources.isReceiptEmail("Pembayaran berhasil. Terima kasih, pesanan #123 senilai Rp150.000 sudah dibayar"))
        assertFalse(Sources.isReceiptEmail("Diskon 50% hingga Rp100.000 khusus hari ini!"))
        assertFalse(Sources.isReceiptEmail("Rapat besok jam 10, jangan lupa"))
        assertEquals("email", Sources.of("com.google.android.gm"))
        assertNull(Parsers.parse("com.google.android.gm", "Pembayaran berhasil Rp150.000", 0L))
    }

    @Test
    fun formatNominalLainDanAppBaru() {
        // "Rp." dengan titik dan "IDR" juga dikenali sebagai nominal
        assertTrue(Parsers.looksLikeMoney("Transfer masuk IDR 50.000 dari BUDI"))
        assertTrue(Parsers.looksLikeMoney("Pembayaran Rp. 27.500 berhasil"))
        assertEquals(27500L, Parsers.guessAmount("Pembayaran Rp. 27.500 berhasil"))
        assertEquals(45000L, Parsers.parse("com.gojek.app", "Pembayaran Rp. 45.000 ke GoFood - Sate Pak Kumis berhasil.", 0L, wib)?.amount)
        // App keuangan yang formatnya belum dikenal: tidak dicatat otomatis (masuk "Perlu dicek")
        assertEquals("jago", Sources.of("com.jago.digitalBanking"))
        assertEquals("Jago", Sources.label("com.jago.digitalBanking"))
        assertNull(Parsers.parse("com.jago.digitalBanking", "Kamu menerima Rp100.000 dari ANDI", 0L, wib))
        assertTrue("com.bca.mybca.omni.android" in Parsers.WATCHED_PACKAGES)
    }

    @Test
    fun formatGopayBniDanStrukEmailWondr() {
        fun p(pkg: String, t: String) = Parsers.parse(pkg, t, 1796551200000L, wib)
        p("com.gojek.gopay", "GoPay. Hore, kamu berhasil membayar Rp12.500 di Warung Contoh - gopay!")!!.let {
            assertEquals(12500L, it.amount); assertEquals("out", it.type); assertEquals("Warung Contoh", it.merchant)
        }
        p("com.gojek.gopay", "Top up berhasil. Top up Rp20.000 via BNI udah masuk.")!!.let {
            assertEquals(20000L, it.amount); assertEquals("in", it.type)
        }
        p("com.gojek.gopay", "GoPay. Anda telah menerima Tabungan Contoh sebanyak Rp15.000.")!!.let {
            assertEquals("in", it.type); assertEquals("Top Up GoPay", it.merchant)
        }
        p("id.bni.wondr", "Top-up kamu berhasil!. Top-up sebesar Rp20.000 ke BUDI CONTOH udah berhasil.")!!.let {
            assertEquals(20000L, it.amount); assertEquals("out", it.type)
        }
        val email = listOf(
            "wondr. Transaksi berhasil!", "Kamu baru aja bayar pakai QRIS dengan detail sebagai berikut:",
            "Penerima", "TOKO CONTOH", "KOTA CONTOH, 12345, ID", "Sumber dana", "BUDI CONTOH",
            "Tanggal & waktu transaksi", "Tanggal", "10 Des 2026", "Waktu", "10:21:05 WIB",
            "Detail pembayaran", "Nominal", "Rp6.600", "Total", "Rp6.600", "Butuh bantuan?",
        ).joinToString("\n")
        p("com.google.android.gm", email)!!.let {
            assertEquals(6600L, it.amount); assertEquals("out", it.type); assertEquals("TOKO CONTOH", it.merchant)
            assertEquals("2026-12-10T10:21:05+07:00", it.occurredAt)
        }
        // Promo ber-nominal bukan transaksi
        assertTrue(Sources.isPromo("Rencanakan Liburan, Diskon hingga Rp2,6 Juta!"))
        assertTrue(Sources.isPromo("Check in 7 hari dan klaim paket data Rp1 spesial buat kamu!"))
        assertNull(p("id.bni.wondr", "Rencanakan Liburan, Diskon hingga Rp2,6 Juta!"))
    }

    @Test
    fun strukEmailWondrTopUpDanVirtualAccount() {
        fun p(lines: List<String>) = Parsers.parse("com.google.android.gm", lines.joinToString("\n"), 1796551200000L, wib)
        p(listOf(
            "wondr. Top-up berhasil!", "Kamu baru aja top-up e-Wallet dengan detail sebagai berikut:",
            "Penerima", "BUDI CONTOH", "GoPay • 62*******0000", "Sumber dana", "BUDI CONTOH",
            "Tanggal & waktu top-up", "Tanggal", "5 Desember 2026", "Waktu", "08:30:15 WIB",
            "Detail top-up", "Nominal", "Rp40.000", "Biaya transaksi", "Rp1.000", "Total", "Rp41.000",
        ))!!.let {
            assertEquals(40000L, it.amount); assertEquals("out", it.type); assertEquals("GoPay", it.merchant)
            assertEquals("2026-12-05T08:30:15+07:00", it.occurredAt)
        }
        p(listOf(
            "wondr. Transaksi berhasil!", "Kamu baru aja melakukan pembayaran pakai Virtual Account dengan detail sebagai berikut:",
            "Tujuan", "PinjamContoh-RXXXXXXXXXXXX/cXXXXt", "1234567890", "Sumber dana", "BUDI CONTOH",
            "Tanggal & waktu transaksi", "Tanggal", "04-Des-2026", "Waktu", "10:05 WIB",
            "Detail transaksi", "Nominal", "Rp150.000", "Biaya admin", "Rp0", "Total", "Rp150.000",
        ))!!.let {
            assertEquals(150000L, it.amount); assertEquals("PinjamContoh", it.merchant)
            assertEquals("2026-12-04T10:05:00+07:00", it.occurredAt)
        }
    }

    // ---------------- pindah uang & tempat uang ----------------
    private var nextId = 1L
    private fun tx(p: Parsed): Tx {
        val (from, to) = p.sides
        val t = Tx(nextId++, p.amount, p.type, p.merchant, 1, "makan", p.occurredAt, p.parser, null, false,
            account = if (p.move) from else p.self, seen = setOf(p.parser))
        return if (p.move) Moves.asMove(t, from, to) else t
    }

    private fun news(parser: String, type: String, min: Int, move: Boolean = false, other: String? = null, account: String? = null, amount: Long = 40000) =
        Parsed(parser, amount, type, null, "2026-12-05T08:%02d:00+07:00".format(min), move, other, account)

    @Test
    fun topUpDikenaliSebagaiPindahUang() {
        fun p(pkg: String, t: String) = Parsers.parse(pkg, t, 1796551200000L, wib)!!
        p("com.gojek.gopay", "Top up berhasil. Top up Rp20.000 via BNI udah masuk.").let { assertTrue(it.move); assertEquals("bni" to "gopay", it.sides) }
        p("com.gojek.gopay", "GoPay. Anda telah menerima Tabungan by Jago sebanyak Rp15.000.").let { assertTrue(it.move); assertEquals(null to "gopay", it.sides) }
        p("com.gojek.gopay", "GoPay. Anda telah menerima BUDI CONTOH sebanyak Rp15.000.").let { assertFalse(it.move) }
        p("id.bni.wondr", "Top-up kamu berhasil!. Top-up sebesar Rp20.000 ke BUDI CONTOH udah berhasil.").let { assertTrue(it.move); assertEquals("bni" to null, it.sides) }
        p("com.bca", "m-BCA: Pembayaran GOPAY TOPUP Rp50.000 BERHASIL pada 08/12/2026 10:00").let { assertTrue(it.move); assertEquals("bca" to "gopay", it.sides) }
        assertFalse(p("com.bca", "m-BCA: Pembayaran TOKO CONTOH Rp50.000 BERHASIL pada 08/12/2026 10:00").move)
        val email = listOf(
            "wondr. Top-up berhasil!", "Kamu baru aja top-up e-Wallet dengan detail sebagai berikut:", "Penerima", "BUDI CONTOH", "GoPay • 62*******0000",
            "Sumber dana", "BUDI CONTOH", "Tanggal & waktu top-up", "Tanggal", "5 Desember 2026", "Waktu", "08:30:15 WIB",
            "Detail top-up", "Nominal", "Rp40.000", "Biaya transaksi", "Rp1.000", "Total", "Rp41.000",
        )
        p("com.google.android.gm", email.joinToString("\n")).let { assertTrue(it.move); assertEquals("bni" to "gopay", it.sides); assertEquals(1000L, it.fee) }
        assertEquals(0L, p("com.google.android.gm", email.joinToString("\n").replace("Rp1.000", "Rp0")).fee)
        assertNull(Accounts.walletPayee("SUMBANGAN DANA SOSIAL"))
        assertNull(Accounts.find("pencairan dana ke kamu"))
        assertEquals("seabank" to "ovo", Accounts.guessMove("seabank", "Top up OVO Rp50.000 berhasil"))
        assertEquals("jago" to "tunai", Accounts.guessMove("jago", "Tarik tunai Rp100.000 berhasil"))
        assertNull(Accounts.guessMove("jago", "Bayar Rp100.000 berhasil"))
    }

    @Test
    fun tigaKabarTopUpJadiSatuPindahUang() {
        val bni = news("bni", "out", 49, move = true)
        val email = news("email", "out", 49, move = true, other = "gopay", account = "bni")
        val gopay = news("gopay", "in", 50, move = true)
        for (order in listOf(listOf(bni, email, gopay), listOf(gopay, bni, email), listOf(email, gopay, bni), listOf(gopay, email, bni))) {
            var t = tx(order[0])
            for (p in order.drop(1)) { assertTrue(Moves.same(t, p)); t = Moves.merge(t, p) }
            assertTrue(t.isMove); assertEquals("bni" to "gopay", Moves.sides(t)); assertEquals("BNI wondr → GoPay", Moves.title(t))
            assertNull(t.categoryId)
            assertFalse(Moves.same(t, bni)) // top-up kedua dengan nominal sama = perpindahan baru
        }
    }

    @Test
    fun transaksiBiasaTidakIkutDisatukan() {
        val belanja = tx(news("bni", "out", 10))
        assertFalse(Moves.same(belanja, news("bni", "out", 11)))
        assertFalse(Moves.same(belanja, news("gopay", "out", 10)))                       // dua belanja di tempat berbeda
        assertTrue(Moves.same(belanja, news("email", "out", 12, account = "bni")))       // struk email belanja yang sama
        assertFalse(Moves.merge(belanja, news("email", "out", 12, account = "bni")).isMove)
        assertFalse(Moves.same(belanja, news("gopay", "in", 20, move = true)))           // terlalu jauh waktunya
        assertFalse(Moves.same(belanja, news("gopay", "in", 11, move = true, other = "bca"))) // top-up dari bank lain
        assertFalse(Moves.same(belanja, news("gopay", "in", 11, amount = 5000)))
        // transfer antar rekening sendiri: keluar & masuk hampir bersamaan
        assertEquals("bni" to "gopay", Moves.sides(Moves.merge(belanja, news("gopay", "in", 11).also { assertTrue(Moves.same(belanja, it)) })))
    }

    @Test
    fun formatBaruGopayBniShopeepay() {
        fun p(pkg: String, t: String) = Parsers.parse(pkg, t, 1796551200000L, wib)!!
        fun cek(x: Parsed, amount: Long, type: String, merchant: String?) { assertEquals(amount, x.amount); assertEquals(type, x.type); assertEquals(merchant, x.merchant); assertFalse(x.move) }
        val g = "com.gojek.gopay"; val b = "id.bni.wondr"; val s = "com.shopeepay.id"
        cek(p(g, "Pembayaran berhasil!. Mantaap, kamu barusan bayar Rp11.000 ke TOKO CONTOH - AB12 - QRIS."), 11000, "out", "TOKO CONTOH - AB12")
        cek(p(g, "Pembayaran berhasil!. Mantaap, kamu barusan bayar Rp11.000 ke Toko Contoh, Aksesoris."), 11000, "out", "Toko Contoh, Aksesoris")
        cek(p(g, "Pembayaran berhasil. Kamu baru aja bayar Rp11.000 ke PulsaContoh pake GoPay."), 11000, "out", "PulsaContoh")
        cek(p(g, "Uang terkirim! 🤝. Kamu berhasil bayar sebesar Rp110.000 buat Cicilan Contoh"), 110000, "out", "Cicilan Contoh")
        cek(p(b, "Transaksi berhasil . Pembayaran Rp.11.000 pakai QRIS udah diterima QRIS TOKO CONTOH."), 11000, "out", "TOKO CONTOH")
        cek(p(b, "Transaksi diterima!. Kamu baru aja terima Rp1.100.000. Klik untuk cek detailnya."), 1100000, "in", null)
        cek(p(s, "Pembayaran sebesar Rp11.000 berhasil. Pembayaran sebesar Rp11.000 dengan ShopeePay telah berhasil."), 11000, "out", null)
        p(s, "Isi Saldo Berhasil. Pengisian saldo sebesar Rp11.000 telah ditambahkan ke ShopeePay-mu. Saldo saat ini sebesar Rp22.000.").let {
            assertEquals(11000L, it.amount); assertTrue(it.move); assertEquals(null to "shopeepay", it.sides)
        }
        p(s, "Tarik Tunai di Toko Contoh Berhasil. Permintaan tarik tunai sebesar Rp110.000 berhasil dan dana telah diberikan kepadamu.").let {
            assertEquals(110000L, it.amount); assertTrue(it.move); assertEquals("shopeepay" to "tunai", it.sides)
        }
    }

    @Test
    fun gopayMengabariSatuTopUpDuaKali() {
        fun p(t: String, sec: Int = 0) = Parsers.parse("com.gojek.gopay", t, 1796551200000L + sec * 1000L, wib)!!
        val via = p("Top up berhasil. Top up Rp20.000 via BNI udah masuk.")
        val saldo = p("GoPay. Anda telah menerima Tabungan by Jago sebanyak Rp20.000.", 2)
        for ((a, b) in listOf(via to saldo, saldo to via)) {
            val t = tx(a).copy(account = a.other, toAccount = "gopay")
            assertTrue(Moves.same(t, b)); assertEquals("bni" to "gopay", Moves.sides(Moves.merge(t, b)))
        }
        val t = tx(via)
        assertFalse(Moves.same(t, p("Top up berhasil. Top up Rp20.000 via BNI udah masuk.", 30))) // top-up kedua yang asli
        assertFalse(Moves.same(t, p("GoPay. Anda telah menerima Tabungan by Jago sebanyak Rp20.000.", 90)))
    }

    @Test
    fun riwayatLamaDirapikan() {
        fun old(p: Parsed) = tx(p.copy(move = false)) to p
        val rows = listOf(
            old(news("bni", "out", 10, move = true)), old(news("gopay", "in", 11, move = true)), // top-up lama yang tercatat dua kali
            old(news("gopay", "out", 30)), old(news("bca", "in", 30)),                               // bukan top-up: jangan disentuh
        )
        val (changed, merged) = Moves.tidy(rows)
        assertEquals("bni" to "gopay", Moves.sides(changed.single()))
        assertEquals(mapOf(rows[1].first.id to rows[0].first.id), merged)
    }

    @Test
    fun saldoIkutTransaksiSetelahDiisi() {
        val day = java.time.LocalDate.parse("2026-12-10")
        val a = Asset(1, "ewallet", "GoPay", true, true, listOf(AssetValue(1, 1, 100_000, "2026-12-08", atMs = 1000)), "gopay", listOf(
            Flow("2026-12-08", 900, -40_000), // sebelum saldo diisi: sudah termasuk
            Flow("2026-12-09", 2000, 40_000), Flow("2026-12-10", 3000, -20_000),
        ))
        assertEquals(120_000L, a.value)
        assertEquals(140_000L, Wealth.assetValueAt(a, day.minusDays(1)))
        assertEquals(0L, Wealth.assetValueAt(a, day.minusDays(5)))
        assertEquals(120_000L, Wealth.snapshot(listOf(a), emptyList(), day).net)
    }
}
