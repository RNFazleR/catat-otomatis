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
    fun fixtureTerbacaLewatPolaTeksBilaPackageTakDikenal() {
        for (c in Fixtures.CASES) {
            assertEquals(c.text, c.expected.parser, Parsers.parse("unknown.app", c.text, c.receivedMs, wib)?.parser)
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
        assertEquals("Bayar hutang ke Budi besok", m[0].first)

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
        p("com.gojek.gopay", "GoPay. Hore, kamu berhasil membayar Rp20.800 di Warung Contoh - gopay!")!!.let {
            assertEquals(20800L, it.amount); assertEquals("out", it.type); assertEquals("Warung Contoh", it.merchant)
        }
        p("com.gojek.gopay", "Top up berhasil. Top up Rp20.000 via BNI udah masuk.")!!.let {
            assertEquals(20000L, it.amount); assertEquals("in", it.type)
        }
        p("com.gojek.gopay", "GoPay. Anda telah menerima Tabungan Contoh sebanyak Rp15.000.")!!.let {
            assertEquals("in", it.type); assertEquals("Tabungan Contoh", it.merchant)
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
            "Tanggal & waktu top-up", "Tanggal", "15 Desember 2026", "Waktu", "16:49:25 WIB",
            "Detail top-up", "Nominal", "Rp62.000", "Biaya transaksi", "Rp1.000", "Total", "Rp63.000",
        ))!!.let {
            assertEquals(62000L, it.amount); assertEquals("out", it.type); assertEquals("GoPay", it.merchant)
            assertEquals("2026-12-15T16:49:25+07:00", it.occurredAt)
        }
        p(listOf(
            "wondr. Transaksi berhasil!", "Kamu baru aja melakukan pembayaran pakai Virtual Account dengan detail sebagai berikut:",
            "Tujuan", "PinjamContoh-RXXXXXXXXXXXX/cXXXXt", "1234567890", "Sumber dana", "BUDI CONTOH",
            "Tanggal & waktu transaksi", "Tanggal", "14-Des-2026", "Waktu", "10:05 WIB",
            "Detail transaksi", "Nominal", "Rp150.000", "Biaya admin", "Rp0", "Total", "Rp150.000",
        ))!!.let {
            assertEquals(150000L, it.amount); assertEquals("PinjamContoh", it.merchant)
            assertEquals("2026-12-14T10:05:00+07:00", it.occurredAt)
        }
    }
}
