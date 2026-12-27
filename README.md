# POSHEET

Aplikasi kasir Android untuk UMKM. Datanya tersimpan di Google Spreadsheet milik Anda, lewat Google Apps Script.

- **Kasir**: cari produk, kategori, diskon Rp/%, pajak, tunai/QRIS/transfer, kembalian, bagikan struk
- **Warna tampilan**: enam pilihan di menu Atur, berlaku per HP
- **Produk**: harga jual, harga modal, stok, SKU; bisa diedit di HP maupun langsung di spreadsheet
- **Riwayat & laporan**: pembatalan transaksi, omzet, laba kotor, produk terlaris (60 hari terakhir di HP)
- **Tetap jalan tanpa internet**: transaksi disimpan di HP lalu dikirim otomatis saat online
- **Beberapa HP** dapat memakai satu spreadsheet

Panduan ini juga ada di aplikasi: **Atur > Panduan penggunaan**. Di sana `Code.gs` bisa langsung dikirim atau disalin.

## 1. Siapkan spreadsheet

Versi bergambar langkah demi langkah: [Tutorial setup Google Sheets](docs/setup-google-sheets.md).

1. Buat spreadsheet baru dengan akun Gmail biasa: buka [drive.google.com](https://drive.google.com), lalu klik **Baru > Google Spreadsheet**.
2. Buka **Extensions > Apps Script**, hapus isinya, tempel seluruh isi `apps-script/Code.gs`, lalu simpan. Tombol **Run** tidak perlu ditekan.
3. Muat ulang halaman spreadsheet. Setelah menu **POSHEET** muncul, pilih **1. Siapkan spreadsheet**.
4. Google meminta izin. Karena skrip ini buatan sendiri, muncul peringatan "belum diverifikasi": pilih **Advanced > Go to … (unsafe) > Allow**. Bila sheet belum terbentuk, jalankan menu itu sekali lagi.
5. Catat **token** yang ditampilkan. Di sheet **Pengaturan**, isi **PIN Admin** dan **PIN Kasir** (4-8 angka, harus berbeda).
6. Kembali ke Apps Script: **Deploy > New deployment > Web app**.
   - Execute as: **Me**
   - Who has access: **Anyone** (bukan "Anyone with Google account")
7. Salin **Web app URL** yang berakhiran `/exec`.

> Akun kantor/kampus (Google Workspace) sering tidak menyediakan pilihan **Anyone**. Pakai akun Gmail biasa.

## 2. Pasang aplikasi

Salin `android/app/build/outputs/apk/debug/app-debug.apk` ke HP lalu buka (Android 8.0 ke atas).
Di aplikasi buka **Atur**, isi URL dan token, lalu ketuk **Simpan & hubungkan**.

## Mengedit langsung di spreadsheet

| Sheet | Boleh diedit? |
|---|---|
| Produk | Ya. Untuk produk baru cukup isi Nama dan Harga; ID terisi sendiri. **Stok kosong = tidak dilacak.** |
| Pengaturan | Ya, kolom Nilai |
| Transaksi, DetailTransaksi | Jangan diubah. Batalkan lewat aplikasi supaya stok ikut kembali. Aman dipakai untuk pivot dan grafik. |
| LogSync (tersembunyi) | Jangan. Mencegah data tercatat dua kali. |

Jangan mengubah nama sheet, judul kolom, atau urutan kolom.

## Foto produk

**Dari aplikasi:** buka **Produk**, pilih produknya, lalu **Ambil foto** atau **Pilih dari galeri** dan simpan. Foto diperkecil menjadi maksimal 300x300 piksel (proporsi tetap) lalu dimasukkan ke sel **Gambar**.

**Dari spreadsheet** (ukuran aslinya tidak diperkecil di sheet, jadi pilih gambar yang kecil)**:** klik sel kolom **Gambar** pada baris produknya, lalu pilih **Insert > Image > Insert image in cell**
(Sisipkan > Gambar > Sisipkan gambar di dalam sel). Jangan pilih "over cells / di atas sel": gambar seperti itu tidak menempel ke produk.

- Foto muncul di HP setelah sinkronisasi berikutnya, diperkecil, dan tetap tampil saat offline. Maksimal 8 MB per foto.
- Setelah **mengganti** foto di spreadsheet, ketuk **Atur > Muat ulang foto produk**. Tanpa itu, foto baru muncul paling lambat sekitar sehari.
- Foto yang diambil saat offline ikut antre dan terkirim saat online.

## Logo toko

Pasang lewat **Atur > Logo toko**, atau di sheet Pengaturan: sisipkan gambar **di dalam sel** kolom Nilai pada baris **Logo**. Logo tampil di layar Kasir dan di atas struk pada layar. Struk yang dibagikan berupa teks, jadi tidak memuat logo.

## Menghapus transaksi lama

**Atur > Hapus transaksi lama**: pilih 1, 2, 3, atau 5 tahun, ketuk **Periksa**, lalu konfirmasi. Transaksi dan detailnya dihapus permanen dari spreadsheet; produk dan stok tidak berubah. Buat salinan spreadsheet dulu bila datanya masih diperlukan.

## Menghapus produk

**Produk > pilih produk > Hapus produk.** Barisnya ikut hilang dari spreadsheet; riwayat penjualan tetap ada. Untuk produk yang hanya berhenti sementara, matikan **Dijual**.

## Mode Admin dan Kasir

Setelah **Simpan & hubungkan**, pilih mode untuk HP itu. **Kasir** hanya melihat menu Kasir, Riwayat, dan Atur (tanpa URL, token, dan data toko). **Admin** melihat semua menu dan harus memasukkan **PIN Admin** dari sheet Pengaturan; bila belum ada, PIN dibuat saat itu. Mode Kasir memakai **PIN Kasir** dari sheet yang sama (4-8 angka, harus berbeda dari PIN Admin; kosong = tanpa PIN). Bila PIN Kasir di sheet diganti, HP dalam mode Kasir terkunci setelah sinkron berikutnya sampai PIN yang baru (atau PIN Admin) dimasukkan. Ganti mode lewat **Atur**.

Mode ini membatasi tampilan aplikasi. Kasir tidak boleh diberi akses ke spreadsheet, token, atau file `.psht`.

## File koneksi .psht

**Atur > Simpan file .psht** menyimpan URL dan token. Di HP lain, pakai **Muat file .psht**; aplikasi langsung terhubung. Isinya terenkripsi AES-256-GCM dengan kunci yang tertanam di aplikasi, tanpa kata sandi: tidak terbaca langsung, tetapi siapa pun yang punya file dan aplikasinya bisa terhubung. Kirim hanya ke orang yang dipercaya. Bila bocor, pilih **Ganti token**, lalu buat file baru.

## Printer struk Bluetooth

**Atur > Printer struk**: pilih kertas **58 mm** (32 huruf) atau **80 mm** (48 huruf), ketuk **Pilih printer**, pasangkan, lalu **Cetak uji**. Struk dicetak lewat tombol **Cetak struk** atau otomatis setelah pembayaran, lengkap dengan logo.

- Untuk printer ESC/POS dengan Bluetooth klasik (SPP). PIN pairing biasanya `0000` atau `1234`.
- Bluetooth LE, USB, dan Wi-Fi belum didukung.
- Setelan printer berlaku per HP dan tidak dikirim ke spreadsheet.

## Mode kiosk

**Atur > Aktifkan mode kiosk**, lalu buat PIN. Hanya layar Kasir yang tersedia, layar tetap menyala, dan aplikasi disematkan. Keluar lewat ikon gembok dan PIN.

- Android menampilkan konfirmasi "sematkan layar"; setujui.
- Sematan Android masih bisa dilepas lewat gerakan tombol sistem (misalnya tahan Kembali + Ringkasan). Aktifkan **Setelan HP > Keamanan > Sematkan aplikasi > Minta PIN sebelum melepas** agar HP langsung terkunci. Menu POSHEET sendiri tetap meminta PIN.
- Berbagi struk tidak tersedia selama mode kiosk.
- PIN berlaku untuk semua HP dan tersimpan di sheet **Pengaturan**, baris **PIN Admin** (4-8 angka, terbaca siapa pun yang bisa membuka spreadsheet).
- Lupa PIN: lihat atau ganti di baris itu, lalu ketuk ikon gembok lagi selagi HP online. Bila baris itu kosong, yang berlaku adalah PIN terakhir yang dipakai mengaktifkan kiosk di HP tersebut.

## Keamanan

Siapa pun yang memegang URL **dan** token dapat membaca dan mengubah data. Jangan bagikan keduanya.
Bila HP hilang atau token bocor, pilih menu **POSHEET > Ganti token**.

## Memperbarui Code.gs

Setelah menempel kode baru, jalankan **POSHEET > 1. Siapkan spreadsheet** sekali agar izin baru (mengunduh foto) disetujui.

Setelah mengganti kode: **Deploy > Manage deployments > Edit (ikon pensil) > Version: New version > Deploy**. URL tidak berubah.

Buka URL `/exec` di browser untuk memastikan: angka `versi` harus sama dengan `VERSI` di baris atas `Code.gs`.

## Untuk pengembang

```
apps-script/Code.gs      backend
apps-script/test/        tes backend + server tiruan
android/                 aplikasi (Kotlin, Jetpack Compose, SQLite)
```

Tes backend: `node --test apps-script/test/code.test.js`
Build dan tes aplikasi (di folder `android`): `./gradlew assembleDebug testDebugUnitTest`
Uji di emulator tanpa Google: `node apps-script/test/server.js`, lalu hubungkan build debug ke `http://10.0.2.2:8787/exec` dengan token `UJI123`.

**Protokol.** Satu `POST {token, since, ops:[{opId, type, data}]}`. Server menerapkan operasi di bawah lock, melewati `opId` yang pernah diproses, lalu membalas seluruh produk, pengaturan, dan transaksi yang berubah sejak `since`. Stok dikirim sebagai selisih agar beberapa HP tidak saling menimpa.

**APK rilis.** Buat keystore (`keytool -genkeypair -v -keystore posheet.jks -alias posheet -keyalg RSA -validity 10000`), simpan di folder `android`, lalu buat `android/keystore.properties`:

```
storeFile=posheet.jks
storePassword=...
keyAlias=posheet
keyPassword=...
```

Jalankan `./gradlew assembleRelease`. Simpan cadangan keystore: tanpa berkas itu aplikasi tidak bisa diperbarui. APK rilis tidak bisa dipasang menimpa versi debug; pastikan semua data sudah terkirim, lalu hapus versi debug lebih dulu.
