# Tutorial setup Google Sheets untuk POSHEET

27 Des 2026 · Code.gs versi 9 (POSHEET 1.12)

Panduan ini menyiapkan Google Sheets sebagai database aplikasi kasir POSHEET. Hasil akhirnya dua hal yang nanti dimasukkan ke aplikasi: **token** dan **Web app URL**.

Token, URL, dan email pada gambar disamarkan. Kotak merah menandai bagian yang perlu diklik atau diisi. Tampilan Google pada gambar berbahasa Inggris.

## Yang perlu disiapkan

- Komputer dengan browser yang sudah masuk ke akun Google.
- Isi file `apps-script/Code.gs` dari repositori POSHEET, atau dari aplikasi lewat **Atur > Panduan penggunaan**.
- Akun Google yang menyediakan pilihan akses **Anyone** di langkah 8. Akun Gmail biasa paling aman. Sebagian akun kantor atau kampus tidak menyediakannya.

## 1. Salin Code.gs

Buka [`apps-script/Code.gs`](../apps-script/Code.gs) di GitHub, lalu klik ikon **Copy raw file**. Seluruh isi file tersalin.

![Ikon Copy raw file di halaman Code.gs pada GitHub](gambar/01-salin-kode.png)

## 2. Buat spreadsheet baru

Buka [sheets.new](https://sheets.new), lalu klik judul di kiri atas dan beri nama, misalnya nama toko Anda.

![Judul spreadsheet diganti di kiri atas](gambar/02-nama-spreadsheet.png)

## 3. Buka Apps Script

Klik **Extensions > Apps Script**. Editor kode terbuka di tab baru.

![Menu Extensions dengan pilihan Apps Script](gambar/03-menu-apps-script.png)

## 4. Tempel dan simpan kode

1. Klik di area kode, lalu tekan **Ctrl+A** untuk memilih kode contoh.
2. Tekan **Ctrl+V** untuk menggantinya dengan isi `Code.gs`.
3. Klik ikon simpan atau tekan **Ctrl+S**. Tunggu sampai muncul **Saved to Drive**.

![Editor Apps Script berisi Code.gs, ikon simpan ditandai](gambar/04-tempel-simpan.png)

Tombol **Run** tidak perlu ditekan. Bila mau, klik **Untitled project** untuk mengganti nama proyek menjadi POSHEET.

## 5. Siapkan sheet lewat menu POSHEET

Kembali ke tab spreadsheet dan muat ulang halamannya (**F5**). Tab Apps Script bisa ikut tertutup; itu tidak masalah karena kodenya sudah tersimpan. Tunggu beberapa detik sampai menu **POSHEET** muncul, lalu pilih **1. Siapkan spreadsheet**.

![Menu POSHEET dengan pilihan 1. Siapkan spreadsheet](gambar/05-menu-posheet.png)

Pada pemakaian pertama, Google meminta izin. Klik **OK**.

![Dialog Authorisation required dengan tombol OK](gambar/06-minta-izin.png)

Di jendela yang terbuka:

1. Pilih akun Google Anda.
2. Bila muncul peringatan aplikasi belum diverifikasi, klik **Advanced**, lalu **Go to … (unsafe)**. Peringatan ini muncul karena skripnya dipasang sendiri. Lanjutkan hanya bila kodenya berasal dari repositori POSHEET.
3. Baca izin yang diminta, lalu klik **Allow**.

Bila sheet belum terbentuk setelah itu, jalankan **POSHEET > 1. Siapkan spreadsheet** sekali lagi. Setelah berhasil, tab Produk, Transaksi, DetailTransaksi, dan Pengaturan muncul di bagian bawah.

![Tab Produk, Transaksi, DetailTransaksi, dan Pengaturan](gambar/07-tab-sheet.png)

## 6. Catat token

Setelah sheet siap, token ditampilkan. Simpan di tempat aman. Untuk melihatnya lagi, pilih **POSHEET > Tampilkan token**.

![Dialog Token POSHEET, token disamarkan](gambar/08-token.png)

> **Jangan bagikan token dan Web app URL.** Siapa pun yang memegang keduanya bisa membaca dan mengubah data toko. Bila bocor, pilih **POSHEET > Ganti token**, lalu masukkan token baru di semua HP.

## 7. Isi pengaturan dan produk

Buka sheet **Pengaturan** dan isi kolom **Nilai**: nama toko, alamat, telepon, catatan struk, dan pajak. Isi juga **PIN Admin** dan **PIN Kasir**, masing-masing 4 sampai 8 angka dan harus berbeda.

![Sheet Pengaturan, sel PIN Admin dan PIN Kasir ditandai](gambar/09-pengaturan.png)

Buka sheet **Produk**. Untuk produk baru cukup isi **Nama** dan **Harga**; kolom ID terisi sendiri setelah aplikasi tersambung. Stok yang kosong berarti tidak dilacak.

![Sheet Produk dengan contoh Kopi Susu harga 15.000](gambar/10-produk.png)

Jangan mengubah nama sheet, judul kolom, atau urutan kolom. Isi sheet Transaksi dan DetailTransaksi juga jangan diubah.

## 8. Deploy sebagai Web app

Buka lagi **Extensions > Apps Script**, lalu klik **Deploy > New deployment**.

![Menu Deploy dengan pilihan New deployment](gambar/11-menu-deploy.png)

Klik ikon roda gigi di samping **Select type**, lalu pilih **Web app**.

![Daftar jenis deployment dengan pilihan Web app](gambar/12-web-app.png)

Isi pengaturannya, lalu klik **Deploy**:

1. **Execute as**: Me
2. **Who has access**: **Anyone**, bukan **Anyone with a Google Account**
3. Klik **Deploy**.

![Pengaturan Execute as Me dan Who has access Anyone](gambar/13-anyone.png)

Google bisa meminta izin sekali lagi untuk Web app. Klik **Authorise access**, lalu setujui seperti di langkah 5.

![Tombol Authorise access pada dialog New deployment](gambar/14-authorise.png)

Setelah selesai, salin **Web app URL** yang berakhiran `/exec`.

![Hasil deploy, tombol Copy di bawah Web app URL ditandai](gambar/15-url.png)

## 9. Periksa dan sambungkan aplikasi

1. Buka Web app URL di browser. Angka versi yang tampil harus sama dengan `VERSI` di baris atas `Code.gs`.
2. Di aplikasi POSHEET, buka **Atur**, isi URL dan token, lalu ketuk **Simpan & hubungkan**.

Contoh tampilan URL yang sudah aktif:

![Halaman exec menampilkan versi 9 dan pesan Backend aktif](gambar/16-exec.png)

## Bila ada kendala

| Kendala | Yang dilakukan |
| --- | --- |
| Menu POSHEET tidak muncul | Pastikan kode sudah tersimpan, lalu muat ulang spreadsheet dan tunggu beberapa detik. |
| Pilihan Anyone tidak ada | Akun Anda dibatasi pengelolanya. Ulangi dengan akun Gmail biasa. |
| Muncul pesan judul kolom harus sesuai | Kembalikan judul kolom di sheet yang disebut dalam pesan. |
| Kode diganti, tetapi versi di URL masih lama | Buka **Deploy > Manage deployments**, klik ikon pensil, pilih **New version**, lalu **Deploy**. URL tidak berubah. |
