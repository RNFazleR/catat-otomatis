# CatatOtomatis (Android, full lokal)

App Android yang membaca notifikasi bank/e-wallet di HP, lalu otomatis mencatat transaksi, mengkategorikan, menghitung sisa anggaran, dan memberi pengingat 80%/100%. Semuanya tersimpan di SQLite di HP. Tidak ada server dan tidak ada data yang dikirim ke luar. Logikanya port dari backend Node di folder induk (`../src`).

Kotlin murni tanpa AndroidX, UI dibuat programmatic (pola sama dengan StudyLock). Package: `com.fazle.catatotomatis`.

## File penting
- `Parsers.kt`: regex per bank/e-wallet + daftar package yang dibaca (`WATCHED_PACKAGES`). **Bagian yang paling mungkin perlu di-tune** begitu ada notifikasi asli.
- `NotifListener.kt`: NotificationListenerService, hanya memproses package keuangan.
- `Db.kt`: database lokal (transaksi, kategori, aturan merchant, anggaran, alert, notifikasi gagal).
- `Moves.kt`: tempat uang + aturan pindah uang (mengenali top-up, menyatukan kabar ganda), diuji di `LogicTest`.
- `Categorizer.kt`, `Calc.kt`: logika murni (diuji di `LogicTest`).
- `Sources.kt`: nama tampilan tiap sumber + tebakan merchant untuk notifikasi yang belum terbaca.
- `Prefs.kt`: pengaturan (kunci sidik jari, sembunyikan nominal, pengingat, app yang tidak dibaca).
- `Ui.kt`: warna, komponen, dan ikon (vektor di `res/drawable`) sesuai desain di Claude Design.
- `MainActivity.kt`: navigasi tab + layar turunan, snackbar "Batalkan", geser kiri/kanan ganti bulan, kunci sidik jari.
- Layar: `HomeScreens.kt` (Beranda, Transaksi), `BudgetMoreScreens.kt` (Anggaran, Pengaturan), `SubScreens.kt` (Perlu dicek, Kalender, Detail, Izin), `AddSheet.kt` (Tambah dengan keypad kalkulator).
- `AssetScreens.kt` (tab Aset, detail utang/aset, lembar tambah), `Wealth.kt` (hitungan kekayaan bersih, diuji), `Reminders.kt` (pengingat jatuh tempo & perbarui aset, sekitar jam 09.00).

## Fitur
- Beranda: sisa anggaran + jatah aman per hari, ringkasan keluar/masuk/selisih, per kategori vs bulan lalu, mata untuk menutup nominal.
- Perlu dicek: notifikasi ber-"Rp" yang formatnya belum dikenali. Bisa dicentang beberapa lalu dicatat sekaligus, diabaikan (bisa dibatalkan), atau "jangan baca app ini lagi".
- Kalender: pengeluaran per tanggal, oranye kalau lewat jatah harian.
- Tambah: keypad dengan + dan −, saran toko yang sering dipakai, pilih tanggal.
- Aset: kekayaan bersih = aset + piutang − utang, grafik 6 bulan. Nilai aset diisi sendiri (tanpa internet); yang tidak diperbarui >30 hari diberi tanda.
- Uangku ada di mana: saldo tiap bank, e-wallet, dan tunai. Saldo awal diisi sekali, lalu ikut berubah tiap ada transaksi; bisa dicocokkan kapan saja.
- Pindah uang: top-up, tarik tunai, dan transfer antar rekening sendiri tidak dihitung sebagai pengeluaran/pemasukan. Kabar dari app bank, email bank, dan app e-wallet disatukan jadi satu perpindahan; biaya top-up (dari email wondr) tetap jadi pengeluaran. Jenisnya bisa diubah di detail transaksi.
- Utang & piutang: jatuh tempo + pengingat H-1, catat cicilan, tandai lunas. Uang pinjaman bisa dicatat di Transaksi sebagai "Pinjaman", tapi tidak dihitung ke anggaran dan ringkasan.
- Email: notifikasi Gmail/Outlook/Samsung Email yang tampak seperti struk (ada Rp, bukan promo) masuk ke "Perlu dicek". Tidak pernah dicatat otomatis, dan hanya subjek + cuplikan yang terbaca.
- Status pembacaan (Pengaturan): kapan notifikasi keuangan terakhir terbaca. Kalau layanan dimatikan penghemat baterai, app mencoba menyambung ulang dan menampilkan peringatan di Beranda.
- Nominal dikenali dalam bentuk "Rp", "Rp." dan "IDR". Teks sama dari app yang sama dianggap duplikat hanya bila muncul dalam 2 menit.
- Pengaturan: kunci sidik jari/PIN, sembunyikan nominal, matikan pengingat, pilih app yang dibaca, hapus kategori per toko hasil koreksi, ekspor CSV.

## Build & install
```
JAVA_HOME="C:/Program Files/Android/Android Studio/jbr" ./gradlew test assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```
Setelah install: buka app dan aktifkan akses notifikasi dari tombol di app. Kalau toggle abu-abu: Info aplikasi, titik tiga, "Izinkan pengaturan terbatas".

## Menambah format notifikasi baru
1. Notifikasi yang mengandung "Rp" tapi tidak terbaca masuk ke layar "Perlu dicek" di app.
2. Salin teksnya (samarkan nama/nomor rekening) ke `LogicTest`/`Fixtures.kt` sebagai kasus baru.
3. Tambahkan `Rule` di parser yang sesuai di `Parsers.kt` (named group `amount` wajib, plus `merchant`, `date`, `time`). Untuk top-up: `move = true`, dan group `other` untuk asal/tujuannya.
4. `./gradlew test assembleDebug`, lalu install ulang (data di HP tetap ada).
