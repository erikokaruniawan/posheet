# POSHEET

Aplikasi kasir Android untuk UMKM. Datanya tersimpan di Google Spreadsheet milik Anda, lewat Google Apps Script.

**[Unduh APK versi terbaru](https://github.com/erikokaruniawan/posheet/releases/latest)** (Android 8.0 ke atas)

<p align="center">
  <img src="docs/promosi/01-kasir.png" width="32%" alt="Layar Kasir dengan foto produk, harga, dan stok">
  <img src="docs/promosi/02-pembayaran.png" width="32%" alt="Pembayaran tunai, QRIS, atau transfer dengan kembalian otomatis">
  <img src="docs/promosi/06-laporan.png" width="32%" alt="Laporan omzet, laba kotor, dan produk terlaris">
</p>

## Kelebihan

- **Gratis, tanpa langganan.** Data tersimpan di Google Spreadsheet milik Anda sendiri.
- **Mendukung foto produk.** Ambil dari kamera atau galeri HP, atau sisipkan langsung di spreadsheet.
- **Mode Admin.** Akses ke semua menu, termasuk produk, laporan, dan pengaturan toko, dilindungi PIN.
- **Mode Kasir.** Hanya menampilkan menu Kasir, Riwayat, dan Atur yang terbatas, tanpa URL dan token.
- **Multi-perangkat.** Beberapa HP memakai satu spreadsheet, dan stoknya tidak saling menimpa.
- **Tetap jalan tanpa internet.** Transaksi terkirim otomatis saat HP kembali online.

## Fitur

| Bagian | Yang bisa dilakukan |
|---|---|
| **Kasir** | Mencari produk, memilih kategori, memberi diskon Rp atau %, menghitung pajak dan kembalian, serta menerima tunai, QRIS, atau transfer |
| **Produk** | Mengatur harga jual, harga modal, stok, SKU, dan foto, di HP maupun langsung di spreadsheet |
| **Riwayat** | Melihat dan membatalkan transaksi; stok ikut kembali |
| **Laporan** | Melihat omzet, laba kotor, dan produk terlaris (60 hari terakhir di HP) |
| **Struk** | Membagikan struk sebagai teks, atau mencetaknya ke printer Bluetooth 58 mm dan 80 mm lengkap dengan logo toko |
| **Mode Admin dan Kasir** | Membatasi menu yang terlihat oleh kasir, dengan PIN |
| **Mode kiosk** | Menyematkan aplikasi di layar Kasir, dengan layar tetap menyala |
| **Tanpa internet** | Tetap bertransaksi; data disimpan di HP lalu dikirim otomatis saat online |
| **Beberapa HP** | Memakai satu spreadsheet bersama; HP lain disambungkan lewat file `.psht` |
| **Warna tampilan** | Memilih satu dari enam warna di menu Atur, berlaku per HP |

## Tampilan lainnya

<p align="center">
  <img src="docs/promosi/03-struk.png" width="24%" alt="Struk dengan logo toko yang siap dibagikan">
  <img src="docs/promosi/04-produk.png" width="24%" alt="Daftar produk dengan foto, harga, dan stok">
  <img src="docs/promosi/05-riwayat.png" width="24%" alt="Riwayat transaksi per hari">
  <img src="docs/promosi/07-warna.png" width="24%" alt="Pilihan warna tampilan aplikasi">
</p>

Panduan ini juga ada di aplikasi: **Atur > Panduan penggunaan**. Di sana `Code.gs` bisa langsung dikirim atau disalin.

## Butuh bantuan?

Bila mengalami kesulitan, hubungi saya lewat email: [eriko@polines.ac.id](mailto:eriko@polines.ac.id). Jangan kirim token, Web app URL, atau PIN di dalam email.

## 1. Siapkan spreadsheet

Ringkasannya di bawah ini, diikuti tutorial bergambar. Tutorial itu juga ada di [halaman terpisah](docs/setup-google-sheets.md).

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

<details open>
<summary><b>Tutorial bergambar: setup Google Sheets</b></summary>

Panduan ini menyiapkan Google Sheets sebagai database aplikasi kasir POSHEET. Hasil akhirnya dua hal yang nanti dimasukkan ke aplikasi: **token** dan **Web app URL**.

Token, URL, dan email pada gambar disamarkan. Kotak merah menandai bagian yang perlu diklik atau diisi. Tampilan Google pada gambar berbahasa Inggris.

#### Yang perlu disiapkan

- Komputer dengan browser yang sudah masuk ke akun Google.
- Isi file `apps-script/Code.gs` dari repositori POSHEET, atau dari aplikasi lewat **Atur > Panduan penggunaan**.
- Akun Google yang menyediakan pilihan akses **Anyone** di langkah 8. Akun Gmail biasa paling aman. Sebagian akun kantor atau kampus tidak menyediakannya.

#### 1. Salin Code.gs

Buka [`apps-script/Code.gs`](apps-script/Code.gs) di GitHub, lalu klik ikon **Copy raw file**. Seluruh isi file tersalin.

![Ikon Copy raw file di halaman Code.gs pada GitHub](docs/gambar/01-salin-kode.png)

#### 2. Buat spreadsheet baru

Buka [sheets.new](https://sheets.new), lalu klik judul di kiri atas dan beri nama, misalnya nama toko Anda.

![Judul spreadsheet diganti di kiri atas](docs/gambar/02-nama-spreadsheet.png)

#### 3. Buka Apps Script

Klik **Extensions > Apps Script**. Editor kode terbuka di tab baru.

![Menu Extensions dengan pilihan Apps Script](docs/gambar/03-menu-apps-script.png)

#### 4. Tempel dan simpan kode

1. Klik di area kode, lalu tekan **Ctrl+A** untuk memilih kode contoh.
2. Tekan **Ctrl+V** untuk menggantinya dengan isi `Code.gs`.
3. Klik ikon simpan atau tekan **Ctrl+S**. Tunggu sampai muncul **Saved to Drive**.

![Editor Apps Script berisi Code.gs, ikon simpan ditandai](docs/gambar/04-tempel-simpan.png)

Tombol **Run** tidak perlu ditekan. Bila mau, klik **Untitled project** untuk mengganti nama proyek menjadi POSHEET.

#### 5. Siapkan sheet lewat menu POSHEET

Kembali ke tab spreadsheet dan muat ulang halamannya (**F5**). Tab Apps Script bisa ikut tertutup; itu tidak masalah karena kodenya sudah tersimpan. Tunggu beberapa detik sampai menu **POSHEET** muncul, lalu pilih **1. Siapkan spreadsheet**.

![Menu POSHEET dengan pilihan 1. Siapkan spreadsheet](docs/gambar/05-menu-posheet.png)

Pada pemakaian pertama, Google meminta izin. Klik **OK**.

![Dialog Authorisation required dengan tombol OK](docs/gambar/06-minta-izin.png)

Di jendela yang terbuka:

1. Pilih akun Google Anda.
2. Bila muncul peringatan aplikasi belum diverifikasi, klik **Advanced**, lalu **Go to … (unsafe)**. Peringatan ini muncul karena skripnya dipasang sendiri. Lanjutkan hanya bila kodenya berasal dari repositori POSHEET.
3. Baca izin yang diminta, lalu klik **Allow**.

Bila sheet belum terbentuk setelah itu, jalankan **POSHEET > 1. Siapkan spreadsheet** sekali lagi. Setelah berhasil, tab Produk, Transaksi, DetailTransaksi, dan Pengaturan muncul di bagian bawah.

![Tab Produk, Transaksi, DetailTransaksi, dan Pengaturan](docs/gambar/07-tab-sheet.png)

#### 6. Catat token

Setelah sheet siap, token ditampilkan. Simpan di tempat aman. Untuk melihatnya lagi, pilih **POSHEET > Tampilkan token**.

![Dialog Token POSHEET, token disamarkan](docs/gambar/08-token.png)

> **Jangan bagikan token dan Web app URL.** Siapa pun yang memegang keduanya bisa membaca dan mengubah data toko. Bila bocor, pilih **POSHEET > Ganti token**, lalu masukkan token baru di semua HP.

#### 7. Isi pengaturan dan produk

Buka sheet **Pengaturan** dan isi kolom **Nilai**: nama toko, alamat, telepon, catatan struk, dan pajak. Isi juga **PIN Admin** dan **PIN Kasir**, masing-masing 4 sampai 8 angka dan harus berbeda.

![Sheet Pengaturan, sel PIN Admin dan PIN Kasir ditandai](docs/gambar/09-pengaturan.png)

Buka sheet **Produk**. Untuk produk baru cukup isi **Nama** dan **Harga**; kolom ID terisi sendiri setelah aplikasi tersambung. Stok yang kosong berarti tidak dilacak.

![Sheet Produk dengan contoh Kopi Susu harga 15.000](docs/gambar/10-produk.png)

Jangan mengubah nama sheet, judul kolom, atau urutan kolom. Isi sheet Transaksi dan DetailTransaksi juga jangan diubah.

#### 8. Deploy sebagai Web app

Buka lagi **Extensions > Apps Script**, lalu klik **Deploy > New deployment**.

![Menu Deploy dengan pilihan New deployment](docs/gambar/11-menu-deploy.png)

Klik ikon roda gigi di samping **Select type**, lalu pilih **Web app**.

![Daftar jenis deployment dengan pilihan Web app](docs/gambar/12-web-app.png)

Isi pengaturannya, lalu klik **Deploy**:

1. **Execute as**: Me
2. **Who has access**: **Anyone**, bukan **Anyone with a Google Account**
3. Klik **Deploy**.

![Pengaturan Execute as Me dan Who has access Anyone](docs/gambar/13-anyone.png)

Google bisa meminta izin sekali lagi untuk Web app. Klik **Authorise access**, lalu setujui seperti di langkah 5.

![Tombol Authorise access pada dialog New deployment](docs/gambar/14-authorise.png)

Setelah selesai, salin **Web app URL** yang berakhiran `/exec`.

![Hasil deploy, tombol Copy di bawah Web app URL ditandai](docs/gambar/15-url.png)

#### 9. Periksa dan sambungkan aplikasi

1. Buka Web app URL di browser. Angka versi yang tampil harus sama dengan `VERSI` di baris atas `Code.gs`.
2. Di aplikasi POSHEET, buka **Atur**, isi URL dan token, lalu ketuk **Simpan & hubungkan**.

Contoh tampilan URL yang sudah aktif:

![Halaman exec menampilkan versi 9 dan pesan Backend aktif](docs/gambar/16-exec.png)

#### Bila ada kendala

| Kendala | Yang dilakukan |
| --- | --- |
| Menu POSHEET tidak muncul | Pastikan kode sudah tersimpan, lalu muat ulang spreadsheet dan tunggu beberapa detik. |
| Pilihan Anyone tidak ada | Akun Anda dibatasi pengelolanya. Ulangi dengan akun Gmail biasa. |
| Muncul pesan judul kolom harus sesuai | Kembalikan judul kolom di sheet yang disebut dalam pesan. |
| Kode diganti, tetapi versi di URL masih lama | Buka **Deploy > Manage deployments**, klik ikon pensil, pilih **New version**, lalu **Deploy**. URL tidak berubah. |

</details>

## 2. Pasang aplikasi

Unduh APK dari [halaman rilis](https://github.com/erikokaruniawan/posheet/releases/latest) di HP, lalu buka filenya (Android 8.0 ke atas). Bila Android meminta, izinkan pemasangan dari sumber ini.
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
