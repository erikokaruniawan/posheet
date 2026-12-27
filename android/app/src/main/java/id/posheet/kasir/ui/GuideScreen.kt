package id.posheet.kasir.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import id.posheet.kasir.data.SCRIPT_VERSION
import java.io.File

/** Teks di antara tanda * ditebalkan: nama tombol, menu, atau kolom yang harus dicari pengguna. */
private class Topic(val title: String, val steps: List<String>, val note: String? = null, val script: Boolean = false)

private class Group(val title: String, val topics: List<Topic>)

private val GUIDE = listOf(
    Group("Menyiapkan Google Spreadsheet", listOf(
        Topic("1. Pasang skrip di spreadsheet", listOf(
            "Kirim Code.gs ke komputer lewat tombol di bawah, misalnya ke email atau WhatsApp Anda sendiri.",
            "Di komputer, buat spreadsheet baru dengan *akun Gmail biasa*: buka *drive.google.com*, lalu klik *Baru > Google Spreadsheet*. Beri nama di kiri atas.",
            "Pilih *Ekstensi > Apps Script* (Extensions > Apps Script).",
            "Hapus semua isi editor, tempel seluruh isi Code.gs, lalu simpan dengan *Ctrl+S*. Tombol *Jalankan* (Run) tidak perlu ditekan.",
        ), "Akun kampus atau kantor sering tidak mengizinkan akses \"Siapa saja\", sehingga aplikasi tidak bisa terhubung.", script = true),
        Topic("2. Siapkan tab dan token", listOf(
            "Muat ulang halaman spreadsheet, lalu tunggu menu *POSHEET* muncul di sebelah menu Bantuan.",
            "Pilih *POSHEET > 1. Siapkan spreadsheet*.",
            "Beri izin. Bila muncul peringatan \"belum diverifikasi\", pilih *Lanjutan > Buka … (tidak aman) > Izinkan*. Ini wajar karena skripnya Anda pasang sendiri.",
            "Salin *token* yang ditampilkan. Bila belum tampil, jalankan menu itu sekali lagi.",
        ), "Token seperti kata sandi. Jangan bagikan ke orang yang tidak berkepentingan."),
        Topic("3. Isi PIN Admin dan PIN Kasir", listOf(
            "Di spreadsheet, buka tab *Pengaturan*.",
            "Pada baris *PIN Admin*, klik kolom *Nilai* dan ketik 4–8 angka. PIN ini untuk masuk mode Admin dan keluar dari mode kiosk.",
            "Pada baris *PIN Kasir*, isi 4–8 angka yang *berbeda*. PIN ini untuk masuk mode Kasir.",
            "Bila aplikasi sudah terhubung, buka *Atur* lalu ketuk *Sinkronkan* supaya PIN-nya berlaku.",
        ), "Bila barisnya tidak ada, jalankan POSHEET > 1. Siapkan spreadsheet. Beri tahu kasir PIN Kasir saja, dan jangan bagikan spreadsheet ke kasir karena kedua PIN terlihat di sana."),
        Topic("4. Buat URL Web app", listOf(
            "Di Apps Script, pilih *Terapkan > Deployment baru* (Deploy > New deployment).",
            "Klik ikon roda gigi, lalu pilih *Aplikasi web* (Web app).",
            "Jalankan sebagai (Execute as): *Saya* (Me).",
            "Yang memiliki akses (Who has access): *Siapa saja* (Anyone). Jangan pilih \"Siapa saja yang memiliki Akun Google\".",
            "Klik *Terapkan*, lalu salin URL yang berakhiran */exec*.",
        ), "Spreadsheet tidak perlu dibagikan ke publik. Biarkan aksesnya Dibatasi."),
        Topic("5. Hubungkan aplikasi", listOf(
            "Kembali ke menu *Atur*, lalu isi *URL Web app* dan *Token*.",
            "Ketuk *Simpan & hubungkan*.",
            "Pilih *Admin* untuk HP pemilik (memakai PIN Admin) atau *Kasir* untuk HP karyawan (memakai PIN Kasir).",
            "Tunggu sampai kanan atas bertuliskan *Tersinkron*.",
        ), "Untuk HP lain, cukup muat file .psht atau isi URL dan token yang sama. Pakai Wi-Fi saat pertama kali, karena semua data diambil sekaligus."),
        Topic("Memindahkan koneksi lewat file .psht", listOf(
            "Di HP admin, buka *Atur* lalu ketuk *Simpan file .psht*.",
            "Pilih lokasi penyimpanan, lalu kirim filenya ke HP lain.",
            "Di HP lain, buka *Atur*, ketuk *Muat file .psht*, lalu pilih filenya. Aplikasi langsung terhubung.",
        ), "File ini tidak memakai kata sandi, jadi kirim hanya ke orang yang dipercaya dan hapus setelah dipakai. Bila file jatuh ke orang lain, pilih POSHEET > Ganti token di spreadsheet."),
        Topic("Mengisi data langsung di spreadsheet", listOf(
            "Di tab *Produk*, isi *Nama* dan *Harga*. ID terisi sendiri, jadi biarkan kosong.",
            "Kosongkan *Stok* bila tidak ingin dilacak.",
            "Untuk foto, klik sel *Gambar*, lalu pilih *Sisipkan > Gambar > Sisipkan gambar di dalam sel*.",
            "Data toko diisi di tab *Pengaturan*, kolom *Nilai*.",
            "Di aplikasi, buka *Atur* lalu ketuk *Sinkronkan*.",
        ), "Jangan ubah nama tab, judul kolom, atau urutannya. Jangan ubah isi tab Transaksi dan DetailTransaksi; batalkan transaksi lewat aplikasi supaya stok ikut kembali."),
        Topic("Memperbarui skrip", listOf(
            "Pasang aplikasi terbaru di semua HP kasir lebih dulu.",
            "Kirim Code.gs dari tombol di bawah, lalu tempel menggantikan semua isi lama di Apps Script dan simpan.",
            "Muat ulang spreadsheet, lalu jalankan *POSHEET > 1. Siapkan spreadsheet* dan setujui izin bila diminta.",
            "Pilih *Terapkan > Kelola deployment* (Manage deployments), lalu klik ikon pensil.",
            "Ubah *Versi* menjadi *Versi baru* (New version), lalu klik *Terapkan*.",
            "Buka URL /exec di browser. Harus tertulis *\"versi\":$SCRIPT_VERSION*.",
        ), "Jangan pilih Deployment baru, karena URL-nya akan berbeda dari yang dipakai aplikasi.", script = true),
    )),
    Group("Memakai aplikasi", listOf(
        Topic("Berjualan", listOf(
            "Di *Kasir*, ketuk produk atau tombol *+* untuk memasukkannya. Ketuk angkanya untuk mengetik jumlah.",
            "Pilihan *Dipilih* menampilkan barang yang sudah masuk. Ketuk *Rincian & diskon* di bawah untuk memberi diskon atau catatan.",
            "Ketuk *Bayar*, pilih cara pembayaran, lalu ketik uang yang diterima bila tunai.",
            "Ketuk *Selesaikan transaksi*. Struknya bisa dikirim lewat *Bagikan struk*.",
        ), "Tetap bisa berjualan tanpa internet. Transaksi tersimpan di HP dan terkirim sendiri saat online."),
        Topic("Produk, stok, dan foto", listOf(
            "Buka *Produk*, lalu ketuk *Tambah produk* atau pilih produk yang ada.",
            "Pasang foto lewat *Ambil foto* atau *Pilih dari galeri*. Foto diperkecil otomatis.",
            "Ketuk *Simpan produk*.",
            "Untuk produk yang berhenti dijual sementara, matikan *Dijual*. *Hapus produk* menghapusnya permanen.",
        )),
        Topic("Membatalkan transaksi dan melihat laporan", listOf(
            "Buka *Riwayat*, pilih transaksinya, lalu ketuk *Batalkan transaksi ini*. Stoknya kembali otomatis.",
            "Buka *Laporan* untuk melihat omzet, laba kotor, dan produk terlaris.",
        ), "HP menyimpan transaksi 60 hari terakhir. Data yang lebih lama tetap ada di spreadsheet."),
        Topic("Nama toko, logo, dan struk", listOf(
            "Di *Atur*, gulir ke *Toko & struk*.",
            "Pilih logo. Logo langsung tersimpan tanpa tombol simpan.",
            "Isi nama toko, alamat, dan catatan struk, lalu ketuk *Simpan pengaturan*.",
        ), "Nama kasir hanya berlaku di HP ini. Data lainnya dipakai bersama oleh semua HP."),
        Topic("Mode Admin dan Kasir", listOf(
            "*Kasir* hanya menampilkan menu Kasir, Riwayat, dan Atur. URL, token, dan data toko disembunyikan.",
            "*Admin* menampilkan semua menu.",
            "Atur PIN-nya di sheet *Pengaturan*, kolom *Nilai*: baris *PIN Admin* untuk Admin dan baris *PIN Kasir* untuk Kasir, masing-masing 4–8 angka.",
            "Untuk berganti, buka *Atur*, lalu ketuk *Masuk mode Admin* atau *Ganti ke mode Kasir*, dan isi PIN-nya.",
        ), "PIN Admin dan PIN Kasir harus berbeda. Bila PIN Kasir dikosongkan, mode Kasir bisa dibuka tanpa PIN. Bila PIN Kasir diganti di sheet, HP kasir terkunci setelah sinkron sampai PIN yang baru dimasukkan."),
        Topic("Printer struk Bluetooth", listOf(
            "Nyalakan printer thermal dan dekatkan ke HP.",
            "Di *Atur*, gulir ke *Printer struk* dan pilih lebar kertas *58 mm* atau *80 mm*.",
            "Ketuk *Pilih printer*, beri izin, lalu ketuk nama printernya. Bila diminta PIN, coba *0000* atau *1234*.",
            "Ketuk *Cetak uji*. Deretan angkanya harus pas satu baris.",
            "Setelah itu ketuk *Cetak struk* di setiap struk, atau nyalakan *Cetak otomatis setelah pembayaran*.",
        ), "Struk lama bisa dicetak ulang dari Riwayat. Printer yang hanya mendukung Bluetooth LE, USB, atau Wi-Fi belum didukung."),
        Topic("Mengganti warna tampilan", listOf(
            "Buka *Atur*, lalu gulir ke *Warna tampilan*.",
            "Ketuk warna yang diinginkan. Tampilannya langsung berubah.",
        ), "Pilihan warna berlaku per HP, jadi setiap HP kasir bisa memakai warna berbeda."),
        Topic("Mode kiosk", listOf(
            "Di bagian bawah *Atur*, ketuk *Aktifkan mode kiosk*, lalu ketuk *Aktifkan*. Bila PIN Admin belum ada, Anda diminta membuatnya.",
            "Setujui saat Android meminta menyematkan layar.",
            "Untuk keluar, ketuk ikon gembok lalu masukkan *PIN Admin*.",
        ), "Bila lupa PIN, lihat atau ganti di baris PIN Admin (4–8 angka), lalu ketuk ikon gembok lagi. HP harus tersambung internet. Jangan bagikan akses spreadsheet ke kasir, karena PIN-nya terlihat di sana."),
        Topic("Menghapus transaksi lama", listOf(
            "Di Google Sheets, buat cadangan lewat *File > Buat salinan*.",
            "Di *Atur*, gulir ke *Hapus transaksi lama* dan pilih umurnya.",
            "Ketuk *Periksa transaksi lama*, baca jumlahnya, lalu ketuk *Hapus permanen*.",
        )),
    )),
    Group("Kalau ada masalah", listOf(
        Topic("Google meminta login atau menolak akses", listOf(
            "Di Apps Script, pilih *Terapkan > Kelola deployment*, lalu klik ikon pensil.",
            "Ubah *Yang memiliki akses* menjadi *Siapa saja*, *Versi* menjadi *Versi baru*, lalu klik *Terapkan*.",
            "Bila pilihan *Siapa saja* tidak ada, buat spreadsheet-nya dengan akun Gmail biasa.",
        )),
        Topic("Token salah", listOf(
            "Di spreadsheet, pilih *POSHEET > Tampilkan token*.",
            "Salin ke kolom *Token* di menu *Atur*, lalu ketuk *Simpan & hubungkan*.",
        ), "Bila HP hilang atau token bocor, pilih POSHEET > Ganti token, lalu isi token baru di semua HP."),
        Topic("Status \"Perlu dicek\"", listOf(
            "Buka *Atur* dan baca tulisan merahnya.",
            "Bila disebutkan skrip masih versi lama, ikuti *Memperbarui skrip* di atas, lalu ketuk *Coba lagi*.",
            "Ketuk *Buang* hanya bila perubahan itu memang tidak diperlukan.",
        )),
        Topic("Printer tidak mencetak", listOf(
            "Pastikan printer menyala, kertasnya ada, dan tidak sedang tersambung ke HP lain.",
            "Pastikan Bluetooth HP menyala. Matikan lalu nyalakan lagi printernya, kemudian coba *Cetak uji*.",
            "Bila printer tidak ditemukan, pasangkan dulu lewat setelan Bluetooth HP, lalu pilih di *Sudah dipasangkan*. Di Android 11 ke bawah, nyalakan juga *Lokasi*.",
            "Bila tulisannya terpotong, ganti *Lebar kertas*.",
        )),
        Topic("Foto tidak muncul", listOf(
            "Pastikan gambar disisipkan *di dalam sel*, bukan di atas sel.",
            "Di *Atur*, ketuk *Sinkronkan*.",
            "Bila foto baru saja diganti di spreadsheet, ketuk *Muat ulang foto & logo*.",
        )),
    )),
)

@Composable
fun GuideScreen(connected: Boolean, onMessage: (String) -> Unit, onClose: () -> Unit) {
    BackHandler(onBack = onClose)
    var open by rememberSaveable { mutableStateOf(if (connected) null else GUIDE[0].topics[0].title) }
    Column(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClose) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Kembali ke Atur") }
            Text("Panduan penggunaan", style = MaterialTheme.typography.titleLarge)
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
            GUIDE.forEach { group ->
                Text(group.title, Modifier.padding(top = 20.dp, bottom = 4.dp),
                    style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                group.topics.forEach { topic ->
                    TopicRow(topic, open == topic.title, onMessage) { open = if (open == topic.title) null else topic.title }
                    HorizontalDivider()
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun TopicRow(topic: Topic, open: Boolean, onMessage: (String) -> Unit, onToggle: () -> Unit) = Column {
    Row(
        Modifier.fillMaxWidth().clickable(onClickLabel = if (open) "Tutup" else "Buka", role = Role.Button, onClick = onToggle)
            .heightIn(min = 52.dp).padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(topic.title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
        Icon(if (open) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, null)
    }
    AnimatedVisibility(open) {
        Column(Modifier.padding(bottom = 16.dp), Arrangement.spacedBy(8.dp)) {
            topic.steps.forEachIndexed { i, step ->
                Row {
                    Text("${i + 1}.", Modifier.width(24.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(remember(step) { emphasize(step) }, Modifier.weight(1f))
                }
            }
            topic.note?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium) }
            if (topic.script) ScriptButtons(onMessage)
        }
    }
}

@Composable
private fun ScriptButtons(onMessage: (String) -> Unit) {
    val context = LocalContext.current
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button({ shareScript(context) }) { Text("Kirim Code.gs") }
        OutlinedButton({
            context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Code.gs", script(context)))
            onMessage("Isi Code.gs disalin")
        }) { Text("Salin isinya") }
    }
}

private fun emphasize(text: String): AnnotatedString = buildAnnotatedString {
    text.split('*').forEachIndexed { i, part ->
        if (i % 2 == 1) withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(part) } else append(part)
    }
}

/** Code.gs ikut di dalam APK (lihat build.gradle.kts), jadi versinya selalu cocok dengan aplikasi ini. */
private fun script(context: Context) = context.assets.open("Code.gs").bufferedReader().use { it.readText() }

private fun shareScript(context: Context) {
    // Berakhiran .txt supaya bisa langsung dibuka di komputer dan diterima semua aplikasi pengirim.
    val file = File(context.cacheDir, "skrip/Code.gs.txt").apply { parentFile!!.mkdirs(); writeText(script(context)) }
    val uri = FileProvider.getUriForFile(context, context.packageName + ".files", file)
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_STREAM, uri)
        .putExtra(Intent.EXTRA_SUBJECT, "Code.gs POSHEET").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    send.clipData = ClipData.newRawUri("Code.gs", uri)
    context.startActivity(Intent.createChooser(send, "Kirim Code.gs"))
}
