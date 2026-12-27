package id.posheet.kasir

import android.app.Application
import android.graphics.Bitmap
import android.net.Uri
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import id.posheet.kasir.data.*
import id.posheet.kasir.print.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.IOException

class PosViewModel(app: Application) : AndroidViewModel(app) {
    private val repo = (app as PosApp).repo
    val state = repo.state

    private val messageChannel = Channel<String>(Channel.BUFFERED)
    val messages = messageChannel.receiveAsFlow()

    /** ID produk -> jumlah, urut sesuai waktu ditambahkan. */
    var cart by mutableStateOf<Map<String, Long>>(emptyMap())
        private set
    var discount by mutableStateOf(Discount())
    var note by mutableStateOf("")
    var receipt by mutableStateOf<Sale?>(null)
    var busy by mutableStateOf(false)
        private set

    fun cartItems(products: List<Product>): List<SaleItem> {
        val byId = products.associateBy { it.id }
        return cart.mapNotNull { (id, qty) -> byId[id]?.let { SaleItem(id, it.name, it.price, it.cost, qty) } }
    }

    fun add(p: Product) {
        val qty = (cart[p.id] ?: 0) + 1
        setQty(p.id, qty)
        // Stok di UMKM sering belum dicatat tepat waktu, jadi hanya diperingatkan, tidak dihalangi.
        if (p.stock != null && qty > p.stock) say("Stok ${p.name} tercatat ${p.stock}")
    }

    fun setQty(id: String, qty: Long) {
        cart = if (qty <= 0) cart - id else cart + (id to qty.coerceAtMost(9_999))
    }

    fun clearCart() { cart = emptyMap(); discount = Discount(); note = "" }

    fun pay(method: String, paid: Long, onDone: () -> Unit) {
        val s = state.value
        val items = cartItems(s.data.products)
        if (busy || items.isEmpty()) return
        val now = System.currentTimeMillis()
        val totals = computeTotals(items, discount, s.data.settings.taxPercent)
        if (paid < totals.total) return say("Uang diterima kurang")
        if (s.cashierPinExpired) return // layar kunci PIN sedang tampil
        val sale = Sale(newSaleId(now), now, s.config.cashier, items, totals, method, paid, note.trim())
        run {
            repo.addSale(sale)
            clearCart()
            printError = null
            receipt = sale
            if (s.config.printer.auto && s.config.printer.address.isNotEmpty()) print(sale)
            onDone()
        }
    }

    fun voidSale(id: String) {
        if (state.value.cashierPinExpired) return
        run { repo.voidSale(id); say("Transaksi dibatalkan, stok dikembalikan") }
    }

    fun saveProduct(p: Product, stockDelta: Long, photo: PhotoChange) = run {
        repo.saveProduct(p, stockDelta, photo)
        say("${p.name} disimpan")
    }

    fun countOldSales(years: Int, onResult: (OldSales) -> Unit) = run {
        try { onResult(repo.countOldSales(years)) } catch (e: SyncException) { say(e.message!!) }
    }

    fun deleteOldSales(old: OldSales) = run {
        try { say("${repo.deleteOldSales(old).count} transaksi lama dihapus") } catch (e: SyncException) { say(e.message!!) }
    }

    fun deleteProduct(p: Product) = run {
        repo.deleteProduct(p.id)
        cart = cart - p.id
        say("${p.name} dihapus")
    }

    fun startKiosk(pin: String) = run { repo.startKiosk(pin) }

    private var wrongPins = 0
    private var pinBlockedUntil = 0L

    fun stopKiosk(pin: String, onResult: (String?) -> Unit) = checkPin(onResult) { repo.stopKiosk(pin) }

    fun becomeAdmin(pin: String, onResult: (String?) -> Unit) = checkPin(onResult) { repo.becomeAdmin(pin) }

    fun becomeCashier(pin: String, onResult: (String?) -> Unit) = checkPin(onResult) { repo.becomeCashier(pin) }

    private fun checkPin(onResult: (String?) -> Unit, check: suspend () -> Boolean) {
        val wait = (pinBlockedUntil - SystemClock.elapsedRealtime() + 999) / 1000
        if (wait > 0) return onResult("Terlalu sering salah. Tunggu $wait detik.")
        run {
            if (check()) { wrongPins = 0; onResult(null) }
            else {
                if (++wrongPins % 5 == 0) pinBlockedUntil = SystemClock.elapsedRealtime() + 30_000
                onResult("PIN salah")
            }
        }
    }

    /** Menyiapkan foto dari kamera/galeri; null bila gagal dibaca. */
    suspend fun draftPhoto(uri: Uri): String? = withContext(Dispatchers.IO) {
        try { photoStore.draft(uri) }
        catch (e: IOException) { say("Foto gagal dibaca: ${e.message}"); null }
        catch (e: SecurityException) { say("Foto itu tidak boleh dibaca aplikasi"); null }
    }

    fun noCamera() = say("Aplikasi kamera tidak ditemukan")

    fun saveSettings(s: StoreSettings, cashier: String) = run {
        repo.saveCashier(cashier.trim().ifBlank { "Kasir" })
        if (s != state.value.data.settings) repo.saveSettings(s)
        say("Pengaturan disimpan")
    }

    /** Logo disimpan begitu dipilih; dulu menunggu tombol Simpan dan hilang bila pengguna pindah menu. */
    fun saveLogo(logo: PhotoChange) {
        if (busy) return say("Masih memproses. Pilih logonya sekali lagi.")
        run {
            repo.saveLogo(logo)
            say(if (logo == PhotoChange.Remove) "Logo dihapus" else "Logo disimpan")
        }
    }

    /** Pilihan mode baru ditampilkan setelah data (termasuk PIN) dari sheet baru selesai diambil. */
    var connecting by mutableStateOf(false)
        private set

    fun connect(url: String, token: String) = run { connectNow(url, token) }

    private suspend fun connectNow(url: String, token: String) {
        connecting = true
        try { say(repo.connect(url.trim(), token.trim().uppercase()) ?: "Terhubung ke spreadsheet") }
        finally { connecting = false }
    }

    // ---------------------------------------------- berkas koneksi .psht

    private val files = app.contentResolver

    fun saveConnection(uri: Uri) = run {
        val c = state.value.config
        say(withContext(Dispatchers.IO) {
            try {
                val bytes = ConnectionFile.encrypt(c.url, c.token)
                (files.openOutputStream(uri, "wt") ?: throw IOException("lokasi tidak bisa ditulis")).use { it.write(bytes) }
                "File koneksi disimpan"
            } catch (e: IOException) { "File gagal disimpan: ${e.message}" }
            catch (_: SecurityException) { "Lokasi itu tidak boleh ditulis aplikasi" }
        })
    }

    fun loadConnection(uri: Uri) = run {
        val loaded = withContext(Dispatchers.IO) {
            try {
                val bytes = (files.openInputStream(uri) ?: throw SyncException("File tidak bisa dibuka")).use { input ->
                    val out = java.io.ByteArrayOutputStream()
                    val buffer = ByteArray(4096)
                    while (out.size() <= ConnectionFile.MAX_BYTES) { val n = input.read(buffer); if (n < 0) break; out.write(buffer, 0, n) }
                    out.toByteArray()
                }
                Result.success(ConnectionFile.decrypt(bytes))
            } catch (e: IOException) { Result.failure(e) } catch (e: SecurityException) { Result.failure(e) }
        }
        loaded.fold({ (url, token) -> connectNow(url, token) },
            { say((it as? SyncException)?.message ?: "File tidak bisa dibaca") })
    }

    // ---------------------------------------------- printer struk

    val bluetooth = BluetoothPrinter(app)
    var printing by mutableStateOf(false)
        private set
    /** Ditampilkan di dialog struk, karena pesan biasa tertutup dialog. */
    var printError by mutableStateOf<String?>(null)

    fun saveTheme(name: String) = run { repo.saveTheme(name) }

    fun savePrinter(p: PrinterConfig) = run { repo.savePrinter(p) }

    fun choosePrinter(d: PrinterDevice, onResult: (String?) -> Unit) {
        viewModelScope.launch {
            onResult(try {
                bluetooth.pair(d.address)
                repo.savePrinter(state.value.config.printer.copy(address = d.address, name = d.name))
                null
            } catch (e: PrinterException) { e.message }
            catch (_: SecurityException) { "Izin Bluetooth belum diberikan" })
        }
    }

    fun print(sale: Sale) {
        val s = state.value
        val paper = s.config.printer.paper
        sendToPrinter { EscPos.receipt(receiptText(s.data.settings, sale, paper.columns), paper, logoRaster(s, paper)) }
    }

    fun printTest() {
        val s = state.value
        val paper = s.config.printer.paper
        val ruler = "1234567890".repeat(5).take(paper.columns)
        val text = "Cetak uji ${paper.mm} mm\n$ruler\nAngka di atas harus pas satu baris.\nJika terpotong ke baris kedua,\npilih lebar kertas yang lain."
        sendToPrinter { EscPos.receipt(text, paper, logoRaster(s, paper)) }
    }

    private fun logoRaster(s: AppState, paper: Paper): Raster? {
        val logo = s.photos[LOGO_ID]?.let { photoStore.load(LOGO_ID, it) } ?: return null
        val scale = minOf(paper.dots / 2f / logo.width, 200f / logo.height)
        val w = (logo.width * scale).toInt().coerceAtLeast(1)
        val h = (logo.height * scale).toInt().coerceAtLeast(1)
        val pixels = IntArray(w * h)
        Bitmap.createScaledBitmap(logo, w, h, true).getPixels(pixels, 0, w, 0, 0, w, h)
        return EscPos.raster(pixels, w, h)
    }

    private val printQueue = Mutex()

    private fun sendToPrinter(build: () -> ByteArray) {
        val address = state.value.config.printer.address
        viewModelScope.launch {
            printQueue.withLock {
                printing = true
                printError = null
                try {
                    bluetooth.print(address, withContext(Dispatchers.Default) { build() })
                } catch (e: PrinterException) {
                    printError = e.message
                    say(e.message!!)
                } catch (_: SecurityException) {
                    printError = "Izin Bluetooth belum diberikan. Buka Atur > Printer struk."
                    say(printError!!)
                } finally { printing = false }
            }
        }
    }

    fun sync() = repo.requestSync()
    fun reloadPhotos() = repo.reloadPhotos()
    val photoStore get() = repo.photoStore
    fun retryRejected() = run { repo.retryRejected() }
    fun discardRejected() = run { repo.discardRejected() }

    fun say(text: String) { messageChannel.trySend(text) }

    private fun run(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        viewModelScope.launch {
            try { block() }
            catch (e: IOException) { say("Gagal menyimpan foto: ${e.message}") }
            catch (e: android.database.SQLException) { say("Gagal menyimpan di HP: ${e.message}") }
            finally { busy = false }
        }
    }
}
