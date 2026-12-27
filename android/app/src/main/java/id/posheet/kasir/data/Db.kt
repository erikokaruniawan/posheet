package id.posheet.kasir.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** Perubahan yang belum sampai ke spreadsheet. */
data class Op(val id: String, val type: String, val data: JSONObject)

data class Snapshot(
    val products: List<Product> = emptyList(),
    val sales: List<Sale> = emptyList(),
    val settings: StoreSettings = StoreSettings(),
    /** ID transaksi yang masih antre dikirim. */
    val unsynced: Set<String> = emptySet(),
    val pending: Int = 0,
    val rejected: List<String> = emptyList(),
)

/**
 * Cache lokal + antrean (outbox). Setiap perubahan ditulis ke antrean dan langsung diterapkan ke cache.
 * Setelah server menjawab, cache ditimpa data server lalu sisa antrean diterapkan ulang di atasnya.
 */
class Db(context: Context) : SQLiteOpenHelper(context, "posheet.db", null, 1) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE products(id TEXT PRIMARY KEY, json TEXT NOT NULL)")
        db.execSQL("CREATE TABLE sales(id TEXT PRIMARY KEY, time INTEGER NOT NULL, json TEXT NOT NULL)")
        db.execSQL("CREATE INDEX sales_time ON sales(time)")
        db.execSQL(
            "CREATE TABLE outbox(seq INTEGER PRIMARY KEY AUTOINCREMENT, opId TEXT NOT NULL UNIQUE, " +
                "type TEXT NOT NULL, json TEXT NOT NULL, error TEXT)"
        )
        db.execSQL("CREATE TABLE meta(k TEXT PRIMARY KEY, v TEXT NOT NULL)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    fun meta(key: String): String = readableDatabase.one("SELECT v FROM meta WHERE k=?", key) ?: ""

    fun setMeta(key: String, value: String) = writableDatabase.put("meta", "k" to key, "v" to value)

    fun enqueue(type: String, data: JSONObject) = writableDatabase.tx {
        // Foto terbaru menggantikan foto lama yang belum terkirim, agar "Coba lagi" tidak menimpanya.
        if (type == "photo" || type == "delete") {
            val old = rawQuery("SELECT opId, json FROM outbox WHERE type='photo'", null).use { c ->
                buildList { while (c.moveToNext()) add(c.getString(0) to JSONObject(c.getString(1)).getString("id")) }
            }
            old.filter { it.second == data.getString("id") }.forEach { delete("outbox", "opId=?", arrayOf(it.first)) }
        }
        insertOrThrow("outbox", null, ContentValues().apply {
            put("opId", UUID.randomUUID().toString()); put("type", type); put("json", data.toString())
        })
        applyOp(type, data)
    }

    fun pending(limit: Int): List<Op> = readableDatabase.rawQuery(
        "SELECT opId, type, json FROM outbox WHERE error IS NULL ORDER BY seq LIMIT $limit", null
    ).use { c -> buildList { while (c.moveToNext()) add(Op(c.getString(0), c.getString(1), JSONObject(c.getString(2)))) } }

    /** Foto yang menunggu dikirim: ID produk -> kunci berkasnya (kosong untuk penghapusan). */
    fun pendingPhotos(): List<Pair<String, String>> =
        readableDatabase.list("SELECT json FROM outbox WHERE type='photo'") { it.getString("id") to it.optString("file") }

    fun deleteSalesBefore(time: Long) = writableDatabase.execSQL("DELETE FROM sales WHERE time<$time")

    fun retryRejected() = writableDatabase.execSQL("UPDATE outbox SET error=NULL")

    fun discardRejected() = writableDatabase.execSQL("DELETE FROM outbox WHERE error IS NOT NULL")

    /** Pindah ke spreadsheet lain: buang data dari yang lama, pertahankan yang belum terkirim. */
    fun resetCache() = writableDatabase.tx {
        execSQL("DELETE FROM products"); execSQL("DELETE FROM sales"); execSQL("DELETE FROM meta WHERE k='since'")
        replayOutbox()
    }

    fun applyServer(response: JSONObject) = writableDatabase.tx {
        response.getJSONArray("results").objects().forEach { r ->
            if (r.getBoolean("ok")) delete("outbox", "opId=?", arrayOf(r.getString("opId")))
            else execSQL("UPDATE outbox SET error=? WHERE opId=?", arrayOf(r.optString("error"), r.getString("opId")))
        }
        delete("products", null, null)
        response.getJSONArray("products").objects().forEach { putProduct(it.toProduct()) }
        response.getJSONArray("sales").objects().forEach { putSale(it.toSale()) }
        put("meta", "k" to "settings", "v" to response.getJSONObject("settings").toString())
        put("meta", "k" to "serverVersion", "v" to response.optInt("versi").toString())
        put("meta", "k" to "since", "v" to response.getLong("serverTime").toString())
        replayOutbox()
    }

    fun snapshot(salesSince: Long): Snapshot = with(readableDatabase) {
        val unsynced = mutableSetOf<String>()
        val rejected = mutableListOf<String>()
        var pending = 0
        rawQuery("SELECT type, json, error FROM outbox", null).use { c ->
            while (c.moveToNext()) {
                if (c.isNull(2)) pending++ else rejected += c.getString(2)
                if (c.getString(0) == "sale" || c.getString(0) == "void") unsynced += JSONObject(c.getString(1)).getString("id")
            }
        }
        Snapshot(
            products = list("SELECT json FROM products") { it.toProduct() }
                .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.name }),
            sales = list("SELECT json FROM sales WHERE time>=$salesSince ORDER BY time DESC") { it.toSale() },
            settings = one("SELECT v FROM meta WHERE k=?", "settings")?.let { JSONObject(it).toSettings() } ?: StoreSettings(),
            unsynced = unsynced, pending = pending, rejected = rejected,
        )
    }

    // -------------------------------------------------------------- internal

    private fun SQLiteDatabase.replayOutbox() {
        val ops = rawQuery("SELECT type, json FROM outbox ORDER BY seq", null).use { c ->
            buildList { while (c.moveToNext()) add(c.getString(0) to JSONObject(c.getString(1))) }
        }
        ops.forEach { (type, data) -> applyOp(type, data) }
    }

    /** Cermin dari terapkan_() di Code.gs. */
    private fun SQLiteDatabase.applyOp(type: String, d: JSONObject) {
        when (type) {
            "sale" -> d.toSale().let { s ->
                putSale(s)
                s.items.forEach { moveStock(it.productId, -it.qty) }
            }
            "void" -> one("SELECT json FROM sales WHERE id=?", d.getString("id"))?.let { json ->
                val s = JSONObject(json).toSale()
                putSale(s.copy(void = true))
                s.items.forEach { moveStock(it.productId, it.qty) }
            }
            "product" -> {
                val base = product(d.getString("id"))?.stock ?: 0
                putProduct(d.toProduct().copy(stock = if (d.getBoolean("track")) base + d.getLong("stockDelta") else null))
            }
            "photo" -> if (d.getString("id") == LOGO_ID) {
                val s = one("SELECT v FROM meta WHERE k=?", "settings")?.let { JSONObject(it).toSettings() } ?: StoreSettings()
                put("meta", "k" to "settings", "v" to s.copy(hasLogo = !d.optBoolean("remove")).toJson().toString())
            } else product(d.getString("id"))?.let { putProduct(it.copy(hasImage = !d.optBoolean("remove"))) }
            "delete" -> delete("products", "id=?", arrayOf(d.getString("id")))
            "settings" -> {
                // Hanya kunci yang dikirim yang berubah, sama seperti simpanPengaturan_ di Code.gs.
                val s = one("SELECT v FROM meta WHERE k=?", "settings")?.let(::JSONObject) ?: StoreSettings().toJson()
                d.keys().forEach { if (it != "logo") s.put(it, d.get(it)) }
                put("meta", "k" to "settings", "v" to s.toString())
            }
        }
    }

    private fun SQLiteDatabase.moveStock(id: String, delta: Long) {
        val p = product(id) ?: return
        if (p.stock != null) putProduct(p.copy(stock = p.stock + delta))
    }

    private fun SQLiteDatabase.product(id: String) =
        one("SELECT json FROM products WHERE id=?", id)?.let { JSONObject(it).toProduct() }

    private fun SQLiteDatabase.putProduct(p: Product) = put("products", "id" to p.id, "json" to p.toJson().toString())

    private fun SQLiteDatabase.putSale(s: Sale) =
        put("sales", "id" to s.id, "time" to s.time.toString(), "json" to s.toJson().toString())

    private fun SQLiteDatabase.put(table: String, vararg v: Pair<String, String>) {
        insertWithOnConflict(table, null, ContentValues().apply { v.forEach { (k, x) -> put(k, x) } },
            SQLiteDatabase.CONFLICT_REPLACE).also { check(it != -1L) { "Gagal menyimpan ke $table" } }
    }

    private fun SQLiteDatabase.one(sql: String, arg: String): String? =
        rawQuery(sql, arrayOf(arg)).use { if (it.moveToFirst()) it.getString(0) else null }

    private fun <T> SQLiteDatabase.list(sql: String, map: (JSONObject) -> T): List<T> =
        rawQuery(sql, null).use { c -> buildList { while (c.moveToNext()) add(map(JSONObject(c.getString(0)))) } }

    private inline fun SQLiteDatabase.tx(block: SQLiteDatabase.() -> Unit) {
        beginTransaction()
        try { block(); setTransactionSuccessful() } finally { endTransaction() }
    }
}

fun syncBody(token: String, since: Long, ops: List<Op>): JSONObject = JSONObject()
    .put("token", token).put("since", since)
    .put("ops", JSONArray(ops.map { JSONObject().put("opId", it.id).put("type", it.type).put("data", it.data) }))
