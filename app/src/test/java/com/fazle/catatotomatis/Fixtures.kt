package com.fazle.catatotomatis

// Dibuat dari fixture backend (test/fixtures/*.json). Format contoh, dianonimkan.
object Fixtures {
    data class Case(val pkg: String, val text: String, val receivedMs: Long, val expected: Parsed)

    val CASES = listOf(
        Case("com.bca", "Transaksi Debit Rp 125.000,00 di INDOMARET KEMANG pada 08/12/2026 10:15 WIB. Saldo akhir tersedia di m-BCA.", 1796699730000L, Parsed("bca", 125000L, "out", "INDOMARET KEMANG", "2026-12-08T10:15:00+07:00")),
        Case("com.bca", "m-Transfer BERHASIL ke BUDI SANTOSO Rp 150.000,00 08/12/2026 11:02:10", 1796702535000L, Parsed("bca", 150000L, "out", "BUDI SANTOSO", "2026-12-08T11:02:10+07:00")),
        Case("com.bca", "Pembayaran PLN PRABAYAR Rp 202.500,00 BERHASIL pada 07/12/2026 19:40", 1796647205000L, Parsed("bca", 202500L, "out", "PLN PRABAYAR", "2026-12-07T19:40:00+07:00")),
        Case("com.bca", "Dana masuk Rp 2.500.000,00 dari PT MAJU JAYA pada 01/12/2026 09:00 WIB", 1796090420000L, Parsed("bca", 2500000L, "in", "PT MAJU JAYA", "2026-12-01T09:00:00+07:00")),
        Case("id.bmri.livin", "Pembayaran berhasil! Rp35.500 ke KOPI SENJA, 08 Des 2026 12:30", 1796707810000L, Parsed("mandiri", 35500L, "out", "KOPI SENJA", "2026-12-08T12:30:00+07:00")),
        Case("id.bmri.livin", "Transfer Rp250.000 ke SITI AMINAH berhasil pada 05 Des 2026 14:00", 1796454003000L, Parsed("mandiri", 250000L, "out", "SITI AMINAH", "2026-12-05T14:00:00+07:00")),
        Case("id.bmri.livin", "Kamu menerima Rp1.000.000 dari ANDI WIJAYA pada 02 Des 2026 08:45", 1796175909000L, Parsed("mandiri", 1000000L, "in", "ANDI WIJAYA", "2026-12-02T08:45:00+07:00")),
        Case("com.gojek.app", "Pembayaran Rp45.000 ke GoFood - Ayam Geprek Bu Rini berhasil.", 1796706600000L, Parsed("gopay", 45000L, "out", "GoFood - Ayam Geprek Bu Rini", "2026-12-08T12:10:00+07:00")),
        Case("com.gojek.app", "Kamu bayar Rp18.000 untuk GoRide.", 1796689800000L, Parsed("gopay", 18000L, "out", "GoRide", "2026-12-08T07:30:00+07:00")),
        Case("com.gojek.app", "Kamu terima Rp50.000 dari Rina via GoPay.", 1796551200000L, Parsed("gopay", 50000L, "in", "Rina", "2026-12-06T17:00:00+07:00")),
        Case("com.gojek.app", "Top Up GoPay Rp200.000 berhasil.", 1796295600000L, Parsed("gopay", 200000L, "in", "Top Up GoPay", "2026-12-03T18:00:00+07:00", move = true)),
        Case("ovo.id", "Pembayaran ke ALFAMART SUDIRMAN sebesar Rp 27.300 berhasil. 08/12/26 16:20", 1796721640000L, Parsed("ovo", 27300L, "out", "ALFAMART SUDIRMAN", "2026-12-08T16:20:00+07:00")),
        Case("ovo.id", "Kamu menerima transfer sebesar Rp 75.000 dari Dedi.", 1796389200000L, Parsed("ovo", 75000L, "in", "Dedi", "2026-12-04T20:00:00+07:00")),
        Case("ovo.id", "Top Up OVO Cash Rp 100.000 berhasil", 1796176800000L, Parsed("ovo", 100000L, "in", "Top Up OVO", "2026-12-02T09:00:00+07:00", move = true)),
        Case("id.co.bri.brimo", "Transaksi BRImo berhasil. Pembayaran Rp 89.000 ke SHOPEE INDONESIA tgl 07/12/2026 20:11", 1796649080000L, Parsed("bri", 89000L, "out", "SHOPEE INDONESIA", "2026-12-07T20:11:00+07:00")),
        Case("id.co.bri.brimo", "Transfer ke JOKO PRASETYO sebesar Rp500.000,00 berhasil pada 06/12/2026 13:20:05", 1796538010000L, Parsed("bri", 500000L, "out", "JOKO PRASETYO", "2026-12-06T13:20:05+07:00")),
        Case("id.co.bri.brimo", "Rekening Anda menerima dana Rp 750.000 dari LINA MARLINA pada 04/12/2026 10:00", 1796353230000L, Parsed("bri", 750000L, "in", "LINA MARLINA", "2026-12-04T10:00:00+07:00")),
        Case("id.bni.wondr", "BNI Mobile Banking: Debit Rp 60.000 di STARBUCKS GRAND INDONESIA 08-12-2026 15:45", 1796719512000L, Parsed("bni", 60000L, "out", "STARBUCKS GRAND INDONESIA", "2026-12-08T15:45:00+07:00")),
        Case("id.bni.wondr", "BNI Mobile Banking: Kredit Rp 1.200.000 dari PT SUMBER REJEKI 01-12-2026 08:00", 1796086805000L, Parsed("bni", 1200000L, "in", "PT SUMBER REJEKI", "2026-12-01T08:00:00+07:00")),
        Case("id.dana", "Pembayaran Rp32.000 ke Kopi Kenangan berhasil pakai DANA.", 1796696100000L, Parsed("dana", 32000L, "out", "Kopi Kenangan", "2026-12-08T09:15:00+07:00")),
        Case("id.dana", "Kamu dapat Rp100.000 dari Fajar di DANA.", 1796472000000L, Parsed("dana", 100000L, "in", "Fajar", "2026-12-05T19:00:00+07:00")),
        Case("id.dana", "Isi saldo DANA Rp150.000 berhasil.", 1796270400000L, Parsed("dana", 150000L, "in", "Isi Saldo DANA", "2026-12-03T11:00:00+07:00", move = true)),
        Case("com.shopeepay.id", "ShopeePay: Pembayaran sebesar Rp57.900 untuk pesanan di Toko Elektronik Jaya berhasil", 1796653800000L, Parsed("shopeepay", 57900L, "out", "Toko Elektronik Jaya", "2026-12-07T21:30:00+07:00")),
        Case("com.shopeepay.id", "ShopeePay: Pengembalian dana Rp25.000 dari Shopee telah masuk.", 1796547600000L, Parsed("shopeepay", 25000L, "in", "Shopee", "2026-12-06T16:00:00+07:00")),
    )
}
