package id.posheet.kasir.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import id.posheet.kasir.PosViewModel
import id.posheet.kasir.data.AppState
import id.posheet.kasir.data.PhotoChange
import id.posheet.kasir.data.Product
import id.posheet.kasir.data.rupiah
import java.util.UUID

@Composable
fun ProductsScreen(vm: PosViewModel, state: AppState) {
    var query by rememberSaveable { mutableStateOf("") }
    var editingId by rememberSaveable { mutableStateOf<String?>(null) }

    editingId?.let { id ->
        BackHandler { editingId = null }
        // Form memakai nilai saat dibuka; sinkronisasi di latar tidak mengganggu ketikan.
        val initial = remember(id) { state.data.products.find { it.id == id } }
        val categories = state.data.products.map { it.category }.filter { it.isNotBlank() }.distinct().sorted()
        return ProductForm(vm, id, initial, state.photos[id], categories, { editingId = null },
            onDelete = { initial?.let(vm::deleteProduct); editingId = null }) { p, delta, photo ->
            vm.saveProduct(p, delta, photo)
            editingId = null
        }
    }

    Box(Modifier.fillMaxSize()) {
        Column {
            SearchField(query, "Cari produk") { query = it }
            val withPhotos = state.data.products.any { it.hasImage }
            val shown = state.data.products.filter { it.matches(query) }.sortedBy { !it.active }
            if (shown.isEmpty()) EmptyState(
                if (query.isBlank()) "Belum ada produk" else "Tidak ditemukan",
                "Ketuk Tambah produk untuk membuat yang baru.",
            ) else LazyColumn(contentPadding = PaddingValues(bottom = 88.dp)) {
                items(shown, key = { it.id }) { p ->
                    ListItem(
                        leadingContent = if (withPhotos) { {
                            ProductPhoto(p, state.photos[p.id], vm.photoStore, Modifier.size(56.dp).clip(MaterialTheme.shapes.small))
                        } } else null,
                        headlineContent = { Text(p.name) },
                        supportingContent = {
                            Text(listOf(p.category, p.sku, if (p.active) "" else "Nonaktif").filter { it.isNotBlank() }.joinToString(" · "))
                        },
                        trailingContent = {
                            Column(horizontalAlignment = Alignment.End) {
                                Text(rupiah(p.price), style = MaterialTheme.typography.titleSmall); StockText(p)
                            }
                        },
                        modifier = Modifier.clickable { editingId = p.id },
                    )
                    HorizontalDivider()
                }
            }
        }
        ExtendedFloatingActionButton({ Text("Tambah produk") }, { Icon(Icons.Filled.Add, null) },
            { editingId = UUID.randomUUID().toString() }, Modifier.align(Alignment.BottomEnd).padding(16.dp))
    }
}

@Composable
private fun ProductForm(
    vm: PosViewModel, id: String, initial: Product?, photoVersion: Long?, categories: List<String>,
    onBack: () -> Unit, onDelete: () -> Unit, onSave: (Product, Long, PhotoChange) -> Unit,
) {
    fun Long?.field() = if (this == null || this == 0L) "" else toString()
    var name by rememberSaveable { mutableStateOf(initial?.name ?: "") }
    var sku by rememberSaveable { mutableStateOf(initial?.sku ?: "") }
    var category by rememberSaveable { mutableStateOf(initial?.category ?: "") }
    var price by rememberSaveable { mutableStateOf(initial?.price.field()) }
    var cost by rememberSaveable { mutableStateOf(initial?.cost.field()) }
    var track by rememberSaveable { mutableStateOf(initial?.stock != null) }
    var active by rememberSaveable { mutableStateOf(initial?.active ?: true) }
    val oldStock = rememberSaveable { initial?.stock ?: 0 }
    var stock by rememberSaveable { mutableStateOf(oldStock.toString()) }
    val newStock = stock.toLongOrNull()
    var confirmDelete by remember { mutableStateOf(false) }
    if (confirmDelete) ConfirmDialog("Hapus ${initial?.name}?",
        "Produk dan fotonya dihapus dari HP dan spreadsheet, dan tidak bisa dikembalikan. Riwayat penjualannya tetap ada. " +
            "Bila hanya habis sementara, cukup matikan Dijual.", "Hapus", { confirmDelete = false }, onDelete)
    // Disimpan sebagai teks agar bertahan bila aplikasi ditutup sistem saat kamera terbuka.
    var draft by rememberSaveable { mutableStateOf<String?>(null) }
    var removed by rememberSaveable { mutableStateOf(false) }
    val photo = draft?.let { PhotoChange.New(it) } ?: if (removed) PhotoChange.Remove else PhotoChange.None

    Column(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Kembali") }
            Text(if (initial == null) "Produk baru" else "Ubah produk", style = MaterialTheme.typography.titleLarge)
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val fill = Modifier.fillMaxWidth()
            PhotoPicker(vm, (initial ?: Product(id, "")).copy(name = name), photoVersion, photo) {
                draft = (it as? PhotoChange.New)?.draft
                removed = it == PhotoChange.Remove
            }
            OutlinedTextField(name, { name = it.take(100) }, fill, label = { Text("Nama produk") }, singleLine = true)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MoneyField(price, { price = it }, "Harga jual", Modifier.weight(1f))
                MoneyField(cost, { cost = it }, "Harga modal", Modifier.weight(1f))
            }
            OutlinedTextField(category, { category = it.take(50) }, fill, label = { Text("Kategori (opsional)") }, singleLine = true)
            if (categories.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
                categories.forEach { FilterChip(it == category, { category = it }, { Text(it) }) }
            }
            OutlinedTextField(sku, { sku = it.take(50) }, fill, label = { Text("SKU / barcode (opsional)") }, singleLine = true)
            SwitchRow("Lacak stok", "Berkurang otomatis setiap penjualan", track) { track = it }
            if (track) OutlinedTextField(stock, { v -> stock = v.filterIndexed { i, c -> c in '0'..'9' || (c == '-' && i == 0) }.take(7) },
                fill, label = { Text("Jumlah stok") }, singleLine = true, isError = newStock == null,
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                    keyboardType = androidx.compose.ui.text.input.KeyboardType.Number))
            SwitchRow("Dijual", "Matikan untuk menyembunyikan dari kasir", active) { active = it }
            if (initial != null) TextButton({ confirmDelete = true }) {
                Text("Hapus produk", color = MaterialTheme.colorScheme.error)
            }
        }
        Button({
            val p = Product(id, name.trim(), sku.trim(), category.trim(), price.toLongOrNull() ?: 0, cost.toLongOrNull() ?: 0,
                if (track) newStock else null, active, initial?.hasImage ?: false)
            onSave(p, if (track) newStock!! - oldStock else 0, photo)
        }, Modifier.fillMaxWidth().padding(16.dp).heightIn(min = 52.dp),
            enabled = !vm.busy && name.isNotBlank() && price.isNotEmpty() && (!track || newStock != null),
        ) { Text("Simpan produk") }
    }
}

@Composable
private fun SwitchRow(title: String, body: String, checked: Boolean, onChange: (Boolean) -> Unit) =
    Row(Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked, onChange)
    }
