package id.posheet.kasir.data

import android.content.Context
import android.util.Base64
import id.posheet.kasir.print.Paper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.util.UUID
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/** Printer struk milik HP ini; tidak dikirim ke spreadsheet. [address] kosong berarti belum dipilih. */
data class PrinterConfig(val address: String = "", val name: String = "", val paper: Paper = Paper.MM58, val auto: Boolean = false)

/** Mode HP ini setelah terhubung ke spreadsheet. */
enum class Role { Admin, Kasir }

data class Config(
    val url: String = "", val token: String = "", val cashier: String = "Kasir", val kiosk: Boolean = false,
    val printer: PrinterConfig = PrinterConfig(),
    /** null = belum dipilih. */
    val role: Role? = null,
    /** PIN Kasir yang terakhir dimasukkan di HP ini. */
    val enteredCashierPin: String = "",
    /** Warna tampilan HP ini; kosong = bawaan. */
    val theme: String = "",
) {
    /** Menu dan setelan milik pemilik harus disembunyikan. */
    val restricted get() = connected && role != Role.Admin
    val connected get() = url.isNotBlank() && token.isNotBlank()
}

data class AppState(
    val loaded: Boolean = false,
    val data: Snapshot = Snapshot(),
    val config: Config = Config(),
    val syncing: Boolean = false,
    val syncError: String? = null,
    val lastSync: Long = 0,
    /** Skrip di Google lebih lama dari yang dibutuhkan aplikasi ini. */
    val outdatedScript: Boolean = false,
    /** ID produk -> versi foto yang tersimpan di HP. */
    val photos: Map<String, Long> = emptyMap(),
    val photoError: String? = null,
    val loadingPhotos: Boolean = false,
) {
    /** Mode Kasir dan PIN Kasir di sheet (menurut sinkron terakhir) sudah berbeda dari yang tersimpan di HP ini: aplikasi dikunci. */
    val cashierPinExpired get() = config.connected && config.role == Role.Kasir &&
        data.settings.cashierPin.isNotEmpty() && data.settings.cashierPin != config.enteredCashierPin
}

data class OldSales(val before: Long, val count: Int)

sealed interface PhotoChange {
    data object None : PhotoChange
    data object Remove : PhotoChange
    data class New(val draft: String) : PhotoChange
}

/** VERSI minimum di Code.gs. */
const val SCRIPT_VERSION = 9

class Repository(context: Context) {
    private val db = Db(context)
    val photoStore = PhotoStore(context)
    private val photoLock = Mutex()
    private val photoFailedAt = mutableMapOf<String, Long>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val syncLock = Mutex()
    private val refreshLock = Mutex()

    private val _state = MutableStateFlow(AppState())
    val state: StateFlow<AppState> = _state.asStateFlow()

    init { scope.launch { refresh() } }

    private suspend fun refresh() = refreshLock.withLock {
        val snap = db.snapshot(System.currentTimeMillis() - HISTORY_DAYS * 86_400_000L)
        val config = readConfig()
        val last = db.meta("since").toLongOrNull() ?: 0
        val photos = photoStore.versions(photoIds(snap))
        val outdated = last > 0 && (db.meta("serverVersion").toIntOrNull() ?: 0) < SCRIPT_VERSION
        _state.update { it.copy(loaded = true, data = snap, config = config, lastSync = last, photos = photos, outdatedScript = outdated) }
    }

    private fun photoIds(s: Snapshot) =
        s.products.filter { it.hasImage }.map { it.id } + if (s.settings.hasLogo) listOf(LOGO_ID) else emptyList()

    private fun readConfig() =
        Config(db.meta("url"), db.meta("token"), db.meta("cashier").ifBlank { "Kasir" }, db.meta("kioskPin").isNotEmpty(),
            PrinterConfig(db.meta("printer"), db.meta("printerName"), Paper.of(db.meta("paper").toIntOrNull()), db.meta("printAuto") == "1"),
            Role.entries.firstOrNull { it.name == db.meta("role") }, db.meta("cashierPinUsed"), db.meta("theme"))

    private suspend fun write(block: () -> Unit) {
        withContext(Dispatchers.IO) { block(); refresh() }
        requestSync()
    }

    suspend fun addSale(sale: Sale) = write { db.enqueue("sale", sale.toJson()) }

    suspend fun voidSale(id: String) = write { db.enqueue("void", JSONObject().put("id", id)) }

    /** [stockDelta] adalah selisih dari stok yang dilihat pengguna, bukan angka akhir. */
    suspend fun saveProduct(p: Product, stockDelta: Long, photo: PhotoChange) = write {
        val key = if (photo is PhotoChange.New) photoStore.commit(p.id, photo.draft) else null
        db.enqueue("product", p.toJson().put("track", p.stock != null).put("stockDelta", stockDelta))
        if (key != null) db.enqueue("photo", JSONObject().put("id", p.id).put("file", key))
        if (photo == PhotoChange.Remove) db.enqueue("photo", JSONObject().put("id", p.id).put("remove", true))
    }

    suspend fun deleteProduct(id: String) = write { db.enqueue("delete", JSONObject().put("id", id)) }

    // Mode kiosk aktif di HP ini selama kioskPin tersimpan. PIN-nya sendiri milik bersama di sheet Pengaturan;
    // salinan teracak di HP hanya cadangan bila PIN di sheet kosong atau tidak sah.
    suspend fun startKiosk(pin: String) = write {
        val salt = UUID.randomUUID().toString()
        db.setMeta("kioskPin", "$salt:${hash(salt, pin)}")
        if (pin != state.value.data.settings.kioskPin) db.enqueue("settings", JSONObject().put("kioskPin", pin))
    }

    private suspend fun setRole(role: Role) = withContext(Dispatchers.IO) { db.setMeta("role", role.name); refresh() }

    /** Masuk mode Kasir dengan PIN Kasir dari sheet; tanpa PIN bila barisnya kosong. */
    suspend fun becomeCashier(pin: String): Boolean {
        val s = state.value.data.settings
        if (s.cashierPinProblem != null || pin != s.cashierPin) return false
        withContext(Dispatchers.IO) { db.setMeta("cashierPinUsed", pin) }
        setRole(Role.Kasir)
        return true
    }

    /** Masuk mode Admin dengan PIN dari sheet; bila sheet belum punya PIN, [pin] menjadi PIN barunya. */
    suspend fun becomeAdmin(pin: String): Boolean {
        val shared = state.value.data.settings.validKioskPin
        if (shared != null && pin != shared) return false
        if (shared == null) write { db.enqueue("settings", JSONObject().put("kioskPin", pin)) }
        setRole(Role.Admin)
        return true
    }

    /** true bila PIN benar dan mode kiosk dimatikan. */
    suspend fun stopKiosk(pin: String): Boolean = withContext(Dispatchers.IO) {
        val (salt, expected) = db.meta("kioskPin").split(":").takeIf { it.size == 2 } ?: return@withContext true
        val shared = state.value.data.settings.validKioskPin
        if (if (shared != null) pin != shared else hash(salt, pin) != expected) return@withContext false
        db.setMeta("kioskPin", "")
        refresh()
        true
    }

    private fun hash(salt: String, pin: String) = Base64.encodeToString(
        SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(PBEKeySpec(pin.toCharArray(), salt.toByteArray(), 50_000, 256)).encoded, Base64.NO_WRAP
    )

    suspend fun saveSettings(store: StoreSettings) =
        write { db.enqueue("settings", store.toJson().apply { remove("kioskPin"); remove("cashierPin") }) }

    suspend fun saveLogo(logo: PhotoChange) = write {
        when (logo) {
            is PhotoChange.New -> db.enqueue("photo", JSONObject().put("id", LOGO_ID).put("file", photoStore.commit(LOGO_ID, logo.draft)))
            PhotoChange.Remove -> db.enqueue("photo", JSONObject().put("id", LOGO_ID).put("remove", true))
            PhotoChange.None -> Unit
        }
    }

    /** Menghitung transaksi yang lebih tua dari [years] tahun, tanpa menghapus. */
    suspend fun countOldSales(years: Int): OldSales = purge(JSONObject().put("years", years))

    /** Menghapus permanen dari spreadsheet dan HP ini. */
    suspend fun deleteOldSales(old: OldSales): OldSales = purge(JSONObject().put("before", old.before)).also {
        withContext(Dispatchers.IO) { db.deleteSalesBefore(old.before); refresh() }
    }

    private suspend fun purge(args: JSONObject): OldSales = withContext(Dispatchers.IO) {
        val config = readConfig()
        try {
            val res = SheetApi.post(config.url, args.put("token", config.token).put("action", "purge"), 300_000)
            if (!res.has("count")) throw SyncException("Skrip di Google masih versi lama. Terbitkan Versi baru dari Code.gs.")
            OldSales(res.getLong("before"), res.getInt("count"))
        } catch (e: SyncException) {
            throw e
        } catch (e: IOException) {
            throw SyncException("Tidak ada jawaban dari Google. Periksa internet, lalu ketuk Periksa lagi.")
        } catch (e: JSONException) {
            throw SyncException("Jawaban server tidak terbaca")
        }
    }

    suspend fun savePrinter(p: PrinterConfig) = withContext(Dispatchers.IO) {
        db.setMeta("printer", p.address)
        db.setMeta("printerName", p.name)
        db.setMeta("paper", p.paper.mm.toString())
        db.setMeta("printAuto", if (p.auto) "1" else "")
        refresh()
    }

    suspend fun saveTheme(name: String) = withContext(Dispatchers.IO) { db.setMeta("theme", name); refresh() }

    suspend fun saveCashier(name: String) = withContext(Dispatchers.IO) { db.setMeta("cashier", name); refresh() }

    /** Mengembalikan pesan kesalahan, atau null bila berhasil terhubung. */
    suspend fun connect(url: String, token: String): String? = withContext(Dispatchers.IO) {
        SheetApi.validateUrl(url)?.let { return@withContext it }
        syncLock.withLock {
            try {
                SheetApi.post(url, syncBody(token, System.currentTimeMillis(), emptyList()))
            } catch (e: IOException) {
                return@withContext message(e)
            }
            if (url != db.meta("url")) db.resetCache()
            db.setMeta("url", url)
            db.setMeta("token", token)
            db.setMeta("role", "") // ditanyakan lagi setiap kali dihubungkan
        }
        refresh()
        sync()
        null
    }

    suspend fun retryRejected() = write { db.retryRejected() }

    suspend fun discardRejected() = write { db.discardRejected() }

    fun requestSync() { scope.launch { sync() } }

    /** true bila seluruh antrean terkirim (atau memang belum dihubungkan ke spreadsheet). */
    suspend fun sync(): Boolean = withContext(Dispatchers.IO) {
        syncLock.withLock {
            val config = readConfig()
            if (!config.connected) return@withLock true
            _state.update { it.copy(syncing = true) }
            var error: String? = null
            try {
                do {
                    val ops = withPhotos(db.pending(BATCH))
                    val since = db.meta("since").toLongOrNull() ?: 0
                    val res = SheetApi.post(config.url, syncBody(config.token, since, ops))
                    if (res.getJSONArray("results").length() != ops.size) throw SyncException("Jawaban server tidak lengkap")
                    db.applyServer(res)
                    photoStore.keepUploads(db.pendingPhotos().map { it.second }.toSet())
                    refresh()
                } while (db.pending(1).isNotEmpty())
            } catch (e: IOException) {
                error = message(e)
            } catch (e: JSONException) {
                error = "Data dari server tidak terbaca: ${e.message}"
            } finally {
                _state.update { it.copy(syncing = false, syncError = error) }
            }
            error == null
        }.also { if (it) scope.launch { syncPhotos() } }
    }

    /** Isi foto baru dibaca saat dikirim, dan dibatasi per kiriman agar tahan di sinyal lemah. */
    private fun withPhotos(ops: List<Op>): List<Op> {
        var photos = 0
        return ops.takeWhile { it.type != "photo" || ++photos <= PHOTO_UPLOADS }.map { op ->
            val bytes = if (op.type == "photo") photoStore.upload(op.data.optString("file", "-")) else null
            if (bytes == null) op
            else op.copy(data = JSONObject().put("id", op.data.getString("id"))
                .put("data", Base64.encodeToString(bytes, Base64.NO_WRAP)))
        }
    }

    fun reloadPhotos() { scope.launch { syncPhotos(force = true) } }

    /**
     * Mengambil foto yang belum ada, dan memperbarui yang berumur lebih dari sehari karena spreadsheet
     * tidak memberi tanda ketika gambar di sel diganti. Terpisah dari sync() agar penjualan tidak menunggu foto.
     */
    private suspend fun syncPhotos(force: Boolean = false) {
        if (!photoLock.tryLock()) return
        try {
            val config = readConfig()
            if (!config.connected) return
            val wanted = photoIds(_state.value.data)
            photoStore.keepOnly(wanted)
            val now = System.currentTimeMillis()
            val saved = photoStore.versions(wanted)
            val unsent = db.pendingPhotos().map { it.first }.toSet()
            val queue = wanted.filter { it !in unsent }.filter {
                force || (now - (saved[it] ?: 0) > PHOTO_MAX_AGE && now - (photoFailedAt[it] ?: 0) > PHOTO_RETRY)
            }.toMutableList()
            if (queue.isEmpty()) return
            _state.update { it.copy(loadingPhotos = true, photoError = null) }
            var error: String? = null
            while (queue.isNotEmpty()) {
                val batch = queue.take(PHOTO_BATCH)
                val body = JSONObject().put("token", config.token).put("action", "images").put("ids", JSONArray(batch))
                val images = SheetApi.post(config.url, body).optJSONArray("images")?.objects() ?: break
                val answered = images.map { it.getString("id") }
                for (img in images) {
                    val id = img.getString("id")
                    // Pengguna memasang foto baru sementara yang lama sedang diunduh.
                    if (db.pendingPhotos().any { it.first == id }) continue
                    try {
                        if (img.has("error")) throw SyncException(img.getString("error"))
                        photoStore.save(id, Base64.decode(img.getString("data"), Base64.DEFAULT))
                        photoFailedAt -= id
                    } catch (e: IOException) {
                        photoFailedAt[id] = now
                        val name = _state.value.data.products.find { it.id == id }?.name ?: "logo"
                        error = "Foto $name gagal dimuat: ${e.message}"
                    }
                }
                // Tidak ada jawaban sama sekali berarti fotonya baru saja dihapus dari sheet.
                queue -= (answered.ifEmpty { batch }).toSet()
                refresh()
            }
            _state.update { it.copy(photoError = error) }
        } catch (e: IOException) {
            _state.update { it.copy(photoError = "Foto belum dimuat: ${message(e)}") }
        } catch (e: JSONException) {
            _state.update { it.copy(photoError = "Foto belum dimuat: jawaban server tidak terbaca") }
        } finally {
            _state.update { it.copy(loadingPhotos = false) }
            photoLock.unlock()
        }
    }

    private fun message(e: IOException) =
        if (e is SyncException) e.message!! else "Tidak ada koneksi. Data aman di HP dan akan dikirim nanti."

    private companion object {
        const val HISTORY_DAYS = 60
        const val BATCH = 50
        const val PHOTO_BATCH = 5
        const val PHOTO_UPLOADS = 3
        const val PHOTO_MAX_AGE = 24 * 3_600_000L
        const val PHOTO_RETRY = 3_600_000L
    }
}
