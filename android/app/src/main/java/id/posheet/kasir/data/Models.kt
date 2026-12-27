package id.posheet.kasir.data

import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID
import kotlin.math.roundToLong

val LocaleId: Locale = Locale.forLanguageTag("id-ID")

/** Semua uang dalam rupiah bulat. */
fun rupiah(v: Long): String = (if (v < 0) "-Rp" else "Rp") + String.format(LocaleId, "%,d", kotlin.math.abs(v))

data class Product(
    val id: String,
    val name: String,
    val sku: String = "",
    val category: String = "",
    val price: Long = 0,
    val cost: Long = 0,
    /** null = stok tidak dilacak. */
    val stock: Long? = null,
    val active: Boolean = true,
    /** true = ada gambar di sel kolom Gambar. Isinya disimpan oleh PhotoStore. */
    val hasImage: Boolean = false,
)

data class SaleItem(val productId: String, val name: String, val price: Long, val cost: Long, val qty: Long) {
    val amount get() = price * qty
}

data class Sale(
    val id: String,
    val time: Long,
    val cashier: String,
    val items: List<SaleItem>,
    val totals: Totals,
    val method: String,
    val paid: Long,
    val note: String = "",
    val void: Boolean = false,
) {
    val change get() = paid - totals.total
    val profit get() = items.sumOf { (it.price - it.cost) * it.qty } - totals.discount
}

data class StoreSettings(
    val name: String = "Toko Saya",
    val address: String = "",
    val phone: String = "",
    val footer: String = "Terima kasih atas kunjungan Anda",
    val taxPercent: Double = 0.0,
    /** true = ada gambar di baris Logo sheet Pengaturan. */
    val hasLogo: Boolean = false,
    /** Isi baris PIN Admin apa adanya; pakai [validKioskPin] untuk memeriksa. */
    val kioskPin: String = "",
    /** Isi baris PIN Kasir apa adanya; kosong berarti mode Kasir tidak memakai PIN. */
    val cashierPin: String = "",
) {
    /** null bila kosong atau bukan 4-8 angka, supaya salah ketik di sheet tidak mengunci HP selamanya. */
    val validKioskPin get() = kioskPin.takeIf(::isPin)

    /** Alasan PIN Kasir di sheet tidak bisa dipakai, atau null. PIN yang sama akan membuka mode Admin untuk kasir. */
    val cashierPinProblem get() = when {
        cashierPin.isEmpty() -> null
        !isPin(cashierPin) -> "PIN Kasir di sheet Pengaturan harus 4–8 angka."
        cashierPin == kioskPin -> "PIN Kasir di sheet Pengaturan tidak boleh sama dengan PIN Admin."
        else -> null
    }

    private fun isPin(p: String) = p.length in 4..8 && p.all { it in '0'..'9' }
}

/** Logo menumpang jalur foto produk dengan ID khusus ini (sama dengan ID_LOGO di Code.gs). */
const val LOGO_ID = "@logo"

data class Discount(val value: Long = 0, val percent: Boolean = false)

data class Totals(val subtotal: Long, val discount: Long, val taxPercent: Double, val tax: Long) {
    val total get() = subtotal - discount + tax
}

fun computeTotals(items: List<SaleItem>, discount: Discount, taxPercent: Double): Totals {
    val subtotal = items.sumOf { it.amount }
    val raw = if (discount.percent) (subtotal * discount.value / 100.0).roundToLong() else discount.value
    val cut = raw.coerceIn(0, subtotal)
    return Totals(subtotal, cut, taxPercent, ((subtotal - cut) * taxPercent / 100).roundToLong())
}

val PaymentMethods = listOf("Tunai", "QRIS", "Transfer")

/** Pilihan cepat uang tunai: uang pas lalu pecahan umum di atasnya. */
fun cashSuggestions(total: Long): List<Long> =
    (listOf(total) + listOf(5_000L, 10_000L, 20_000L, 50_000L, 100_000L).map { (total + it - 1) / it * it })
        .distinct().sorted().take(5)

/** Mudah dibaca di struk, tetap unik antar-HP berkat akhiran acak. */
fun newSaleId(now: Long, zone: ZoneId = ZoneId.systemDefault()): String =
    DateTimeFormatter.ofPattern("yyMMdd-HHmmss", Locale.ROOT).withZone(zone).format(Instant.ofEpochMilli(now)) +
        "-" + UUID.randomUUID().toString().take(4).uppercase(Locale.ROOT)

fun localDate(ms: Long, zone: ZoneId = ZoneId.systemDefault()): LocalDate =
    Instant.ofEpochMilli(ms).atZone(zone).toLocalDate()

fun formatTime(ms: Long, pattern: String = "dd MMM yyyy HH:mm"): String =
    DateTimeFormatter.ofPattern(pattern, LocaleId).withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(ms))

// ------------------------------------------------------------------ Laporan

data class Report(
    val revenue: Long,
    val count: Int,
    val profit: Long,
    val byMethod: List<Pair<String, Long>>,
    val topProducts: List<Triple<String, Long, Long>>,
    val daily: List<Triple<LocalDate, Int, Long>>,
)

fun buildReport(sales: List<Sale>, from: LocalDate, to: LocalDate, zone: ZoneId = ZoneId.systemDefault()): Report {
    val byDate = sales.filter { !it.void }.groupBy { localDate(it.time, zone) }
        .filterKeys { !it.isBefore(from) && !it.isAfter(to) }
    val chosen = byDate.values.flatten()
    return Report(
        revenue = chosen.sumOf { it.totals.total },
        count = chosen.size,
        profit = chosen.sumOf { it.profit },
        byMethod = chosen.groupBy { it.method }.map { (m, s) -> m to s.sumOf { it.totals.total } }
            .sortedByDescending { it.second },
        topProducts = chosen.flatMap { it.items }.groupBy { it.productId }
            .map { (_, i) -> Triple(i.last().name, i.sumOf { it.qty }, i.sumOf { it.amount }) }
            .sortedByDescending { it.second }.take(10),
        daily = byDate.toSortedMap(reverseOrder())
            .map { (d, s) -> Triple(d, s.size, s.sumOf { it.totals.total }) },
    )
}

// ------------------------------------------------------------------ Struk

/** Memecah teks per kata agar muat [width] huruf; kata yang lebih panjang dipotong. */
private fun wrap(text: String, width: Int): List<String> = text.lines().flatMap { line ->
    val out = mutableListOf("")
    line.split(' ').filter { it.isNotEmpty() }.flatMap { it.chunked(width) }.forEach { word ->
        if (out.last().isEmpty()) out[out.lastIndex] = word
        else if (out.last().length + 1 + word.length <= width) out[out.lastIndex] += " $word"
        else out += word
    }
    out
}

fun receiptText(store: StoreSettings, sale: Sale, width: Int = 32): String = buildString {
    fun center(s: String) = wrap(s, width).forEach { appendLine(" ".repeat((width - it.length) / 2) + it) }
    fun row(l: String, r: String) {
        val gap = width - l.length - r.length
        if (gap >= 1) appendLine(l + " ".repeat(gap) + r) else { appendLine(l); appendLine(r.padStart(width)) }
    }
    val line = "-".repeat(width)
    center(store.name)
    if (store.address.isNotBlank()) center(store.address)
    if (store.phone.isNotBlank()) center(store.phone)
    appendLine(line)
    appendLine("No: ${sale.id}")
    row(formatTime(sale.time, "dd/MM/yy HH:mm"), sale.cashier)
    if (sale.void) center("*** DIBATALKAN ***")
    appendLine(line)
    sale.items.forEach {
        wrap(it.name, width).forEach(::appendLine)
        row("  ${it.qty} x ${rupiah(it.price)}", rupiah(it.amount))
    }
    appendLine(line)
    val t = sale.totals
    if (t.discount > 0 || t.tax > 0) row("Subtotal", rupiah(t.subtotal))
    if (t.discount > 0) row("Diskon", rupiah(-t.discount))
    if (t.tax > 0) row("Pajak ${percentText(t.taxPercent)}%", rupiah(t.tax))
    row("TOTAL", rupiah(t.total))
    row(sale.method, rupiah(sale.paid))
    if (sale.change > 0) row("Kembali", rupiah(sale.change))
    if (sale.note.isNotBlank()) wrap("Catatan: ${sale.note}", width).forEach(::appendLine)
    if (store.footer.isNotBlank()) { appendLine(line); center(store.footer) }
}.trimEnd()

fun percentText(v: Double): String = if (v % 1.0 == 0.0) v.toLong().toString() else v.toString().replace('.', ',')

// ------------------------------------------------------------------ JSON (kontrak dengan Code.gs)

fun Product.toJson(): JSONObject = JSONObject().put("id", id).put("name", name).put("sku", sku)
    .put("category", category).put("price", price).put("cost", cost)
    .put("stock", stock ?: JSONObject.NULL).put("active", active).put("image", hasImage)

fun JSONObject.toProduct() = Product(
    getString("id"), getString("name"), optString("sku"), optString("category"), optLong("price"), optLong("cost"),
    if (isNull("stock")) null else getLong("stock"), optBoolean("active", true),
    optBoolean("image"),
)

fun Sale.toJson(): JSONObject = JSONObject().put("id", id).put("time", time).put("cashier", cashier)
    .put("items", JSONArray(items.map {
        JSONObject().put("productId", it.productId).put("name", it.name).put("price", it.price)
            .put("cost", it.cost).put("qty", it.qty)
    }))
    .put("subtotal", totals.subtotal).put("discount", totals.discount).put("taxPercent", totals.taxPercent)
    .put("tax", totals.tax).put("total", totals.total).put("method", method).put("paid", paid)
    .put("change", change).put("note", note).put("void", void)

fun JSONObject.toSale(): Sale = Sale(
    id = getString("id"), time = getLong("time"), cashier = optString("cashier"),
    items = getJSONArray("items").objects().map {
        SaleItem(it.getString("productId"), it.getString("name"), it.getLong("price"), it.optLong("cost"), it.getLong("qty"))
    },
    totals = Totals(getLong("subtotal"), optLong("discount"), optDouble("taxPercent", 0.0), optLong("tax")),
    method = optString("method"), paid = getLong("paid"), note = optString("note"), void = optBoolean("void"),
)

fun StoreSettings.toJson(): JSONObject = JSONObject().put("name", name).put("address", address).put("phone", phone)
    .put("footer", footer).put("taxPercent", taxPercent).put("logo", hasLogo).put("kioskPin", kioskPin)
    .put("cashierPin", cashierPin)

fun JSONObject.toSettings() = StoreSettings(
    optString("name"), optString("address"), optString("phone"), optString("footer"), optDouble("taxPercent", 0.0),
    optBoolean("logo"), optString("kioskPin"), optString("cashierPin"),
)

fun JSONArray.objects(): List<JSONObject> = List(length()) { getJSONObject(it) }
