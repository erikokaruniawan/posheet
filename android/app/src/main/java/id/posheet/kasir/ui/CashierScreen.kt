package id.posheet.kasir.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import id.posheet.kasir.PosViewModel
import id.posheet.kasir.data.*

@Composable
fun CashierScreen(vm: PosViewModel, state: AppState, paying: Boolean, onPaying: (Boolean) -> Unit, onAddProduct: () -> Unit) {
    var showCart by rememberSaveable { mutableStateOf(false) }
    val items = vm.cartItems(state.data.products)
    val totals = computeTotals(items, vm.discount, state.data.settings.taxPercent)

    if (paying && items.isNotEmpty()) {
        BackHandler { onPaying(false) }
        PaymentPane(vm, totals, onBack = { onPaying(false) }) { onPaying(false); showCart = false }
        return
    }
    BoxWithConstraints {
        if (maxWidth >= 700.dp) Row {
            Box(Modifier.weight(1f)) { Catalog(vm, state, onAddProduct) }
            VerticalDivider()
            Box(Modifier.width(360.dp)) { CartPane(vm, items, totals, null) { onPaying(true) } }
        } else if (showCart && items.isNotEmpty()) {
            BackHandler { showCart = false }
            CartPane(vm, items, totals, { showCart = false }) { onPaying(true) }
        } else Column {
            Box(Modifier.weight(1f)) { Catalog(vm, state, onAddProduct) }
            if (items.isNotEmpty()) CheckoutBar(items.sumOf { it.qty }, totals.total, { showCart = true }) { onPaying(true) }
        }
    }
}

/** Total dan tombol Bayar yang selalu terlihat; ketuk totalnya untuk rincian, diskon, dan catatan. */
@Composable
private fun CheckoutBar(count: Long, total: Long, onDetail: () -> Unit, onPay: () -> Unit) =
    Surface(color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column {
            HorizontalDivider()
            Row(Modifier.padding(start = 4.dp, end = 16.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).clip(MaterialTheme.shapes.medium).clickable(onClickLabel = "Buka rincian", onClick = onDetail)
                    .padding(horizontal = 12.dp, vertical = 4.dp)) {
                    Text("$count item · Rincian & diskon", style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(rupiah(total), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, maxLines = 1)
                }
                Button(onPay, Modifier.widthIn(min = 128.dp).heightIn(min = 56.dp), shape = MaterialTheme.shapes.large) {
                    Text("Bayar", style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }

@Composable
private fun Catalog(vm: PosViewModel, state: AppState, onAddProduct: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var picked by rememberSaveable { mutableStateOf<String?>(null) }
    var onlyChosen by rememberSaveable { mutableStateOf(false) }
    val active = state.data.products.filter { it.active }
    if (active.isEmpty()) return EmptyState(
        "Belum ada produk", "Tambahkan produk pertama Anda, atau hubungkan spreadsheet yang sudah berisi produk.",
    ) { if (!state.config.kiosk && !state.config.restricted) Button(onAddProduct) { Text("Tambah produk") } }

    val categories = active.map { it.category }.filter { it.isNotBlank() }.distinct().sorted()
    val chosenCount = active.count { it.id in vm.cart }
    if (chosenCount == 0 && onlyChosen) SideEffect { onlyChosen = false }
    val category = picked?.takeIf { it in categories && !onlyChosen }
    val shown = active.filter {
        (if (onlyChosen && chosenCount > 0) it.id in vm.cart else category == null || it.category == category) && it.matches(query)
    }

    Column {
        SearchField(query, "Cari nama atau SKU") { query = it }
        if (categories.isNotEmpty() || chosenCount > 0) LazyRow(
            contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item { FilterChip(category == null && !onlyChosen, { picked = null; onlyChosen = false }, { Text("Semua") }, colors = solidChip()) }
            if (chosenCount > 0) item { FilterChip(onlyChosen, { onlyChosen = !onlyChosen }, { Text("Dipilih $chosenCount") }, colors = solidChip()) }
            items(categories) { FilterChip(category == it, { picked = it; onlyChosen = false }, { Text(it) }, colors = solidChip()) }
        }
        if (shown.isEmpty()) EmptyState("Tidak ditemukan", "Coba kata kunci atau kategori lain.")
        else LazyColumn(contentPadding = PaddingValues(vertical = 4.dp)) {
            items(shown, key = { it.id }) { p ->
                ProductRow(p, vm.cart[p.id] ?: 0, state.photos[p.id], vm)
                HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = .5f))
            }
        }
    }
}

@Composable
private fun solidChip() = FilterChipDefaults.filterChipColors(
    selectedContainerColor = MaterialTheme.colorScheme.primary, selectedLabelColor = MaterialTheme.colorScheme.onPrimary)

fun Product.matches(query: String) = query.isBlank() ||
    name.contains(query.trim(), ignoreCase = true) || sku.contains(query.trim(), ignoreCase = true)

@Composable
fun SearchField(query: String, hint: String, onQuery: (String) -> Unit) = OutlinedTextField(
    query, onQuery, Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp), singleLine = true,
    placeholder = { Text(hint) }, leadingIcon = { Icon(Icons.Filled.Search, null) },
    trailingIcon = if (query.isEmpty()) null else { { IconButton({ onQuery("") }) { Icon(Icons.Filled.Close, "Hapus pencarian") } } },
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProductRow(p: Product, inCart: Long, photo: Long?, vm: PosViewModel) = Row(
    Modifier.fillMaxWidth().clickable(onClickLabel = "Tambah") { vm.add(p) }.heightIn(min = 68.dp).padding(horizontal = 16.dp, vertical = 6.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    ProductPhoto(p, photo, vm.photoStore, Modifier.size(48.dp).clip(MaterialTheme.shapes.medium))
    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
        Text(p.name, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(rupiah(p.price), style = MaterialTheme.typography.bodyMedium)
            StockText(p)
        }
    }
    if (inCart > 0) QtyStepper(p.name, inCart, { vm.add(p) }) { vm.setQty(p.id, it) }
    else FilledTonalIconButton({ vm.add(p) }) { Icon(Icons.Filled.Add, "Tambah ${p.name}") }
}

@Composable
private fun QtyStepper(name: String, qty: Long, onAdd: () -> Unit, onQty: (Long) -> Unit) {
    var editing by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        FilledTonalIconButton({ onQty(qty - 1) }) {
            if (qty == 1L) Icon(Icons.Filled.Delete, "Hapus $name")
            else Text("−", Modifier.semantics { contentDescription = "Kurangi $name" }, style = MaterialTheme.typography.titleLarge)
        }
        Text("$qty", Modifier.widthIn(min = 36.dp).clickable(onClickLabel = "Ketik jumlah") { editing = true }
            .padding(vertical = 12.dp), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium)
        FilledIconButton(onAdd) { Icon(Icons.Filled.Add, "Tambah $name") }
    }
    if (editing) {
        var text by remember { mutableStateOf("$qty") }
        AlertDialog({ editing = false }, title = { Text(name) },
            text = { MoneyField(text, { text = it.take(4) }, "Jumlah", prefix = null) },
            confirmButton = { TextButton({ onQty(text.toLongOrNull() ?: 0); editing = false }) { Text("Simpan") } },
            dismissButton = { TextButton({ editing = false }) { Text("Kembali") } })
    }
}

@Composable
fun StockText(p: Product) {
    val stock = p.stock ?: return
    Text(
        if (stock <= 0) "Stok habis" else "Stok $stock", style = MaterialTheme.typography.bodySmall,
        color = when {
            stock <= 0 -> MaterialTheme.colorScheme.error
            stock <= 5 -> MaterialTheme.colorScheme.secondary
            else -> MaterialTheme.colorScheme.onSurfaceVariant
        },
    )
}

@Composable
private fun PaneHeader(title: String, onBack: (() -> Unit)?, action: @Composable () -> Unit = {}) =
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) IconButton(onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Kembali") }
        else Spacer(Modifier.width(16.dp))
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
        action()
    }

@Composable
private fun CartPane(vm: PosViewModel, items: List<SaleItem>, totals: Totals, onBack: (() -> Unit)?, onPay: () -> Unit) {
    var confirmClear by remember { mutableStateOf(false) }
    if (items.isEmpty()) return EmptyState("Keranjang kosong", "Ketuk produk untuk menambahkannya.")
    Column {
        PaneHeader("Keranjang", onBack) { TextButton({ confirmClear = true }) { Text("Kosongkan") } }
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 16.dp)) {
            items(items, key = { it.productId }) { CartLine(it) { qty -> vm.setQty(it.productId, qty) } }
            item { DiscountAndNote(vm) }
        }
        HorizontalDivider()
        Column(Modifier.padding(16.dp)) {
            if (totals.discount > 0 || totals.tax > 0) AmountRow("Subtotal", rupiah(totals.subtotal))
            if (totals.discount > 0) AmountRow("Diskon", rupiah(-totals.discount))
            if (totals.tax > 0) AmountRow("Pajak ${percentText(totals.taxPercent)}%", rupiah(totals.tax))
            Spacer(Modifier.height(8.dp))
            Button(onPay, Modifier.fillMaxWidth().heightIn(min = 56.dp), shape = MaterialTheme.shapes.large) {
                Text("Bayar", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                Text(rupiah(totals.total), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }
        }
    }
    if (confirmClear) ConfirmDialog("Kosongkan keranjang?", "Semua item akan dihapus.", "Kosongkan",
        { confirmClear = false }) { vm.clearCart(); onBack?.invoke() }
}

@Composable
private fun CartLine(item: SaleItem, onQty: (Long) -> Unit) =
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(item.name, style = MaterialTheme.typography.bodyLarge)
            Text("${rupiah(item.price)} · ${rupiah(item.amount)}", style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        QtyStepper(item.name, item.qty, { onQty(item.qty + 1) }, onQty)
    }

@Composable
private fun DiscountAndNote(vm: PosViewModel) = Column(Modifier.padding(vertical = 8.dp)) {
    val d = vm.discount
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        MoneyField(if (d.value == 0L) "" else "${d.value}", {
            val v = it.toLongOrNull() ?: 0
            vm.discount = d.copy(value = if (d.percent) v.coerceAtMost(100) else v)
        }, "Diskon", Modifier.weight(1f), prefix = null)
        FilterChip(!d.percent, { vm.discount = Discount() }, { Text("Rp") })
        FilterChip(d.percent, { vm.discount = Discount(percent = true) }, { Text("%") })
    }
    OutlinedTextField(vm.note, { vm.note = it.take(200) }, Modifier.fillMaxWidth().padding(top = 8.dp),
        label = { Text("Catatan (opsional)") })
}

@Composable
private fun PaymentPane(vm: PosViewModel, totals: Totals, onBack: () -> Unit, onDone: () -> Unit) {
    var method by rememberSaveable { mutableStateOf(PaymentMethods.first()) }
    var cash by rememberSaveable { mutableStateOf("") }
    val total = totals.total
    val tunai = method == PaymentMethods.first()
    val paid = if (tunai) cash.toLongOrNull() ?: 0 else total
    val enough = paid >= total

    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        PaneHeader("Pembayaran", onBack)
        BoxWithConstraints(Modifier.widthIn(max = 520.dp).weight(1f)) {
            // Tombol angka mengisi sisa layar; di layar pendek isinya bisa digulir.
            val keyHeight = ((maxHeight - 300.dp) / 4).coerceIn(48.dp, 84.dp)
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
                Text("Total tagihan", Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                Text(rupiah(total), Modifier.fillMaxWidth(), style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                Spacer(Modifier.height(12.dp))
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    PaymentMethods.forEachIndexed { i, m ->
                        SegmentedButton(method == m, { method = m }, SegmentedButtonDefaults.itemShape(i, PaymentMethods.size),
                            colors = SegmentedButtonDefaults.colors(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.onPrimary)) { Text(m) }
                    }
                }
                Spacer(Modifier.height(12.dp))
                if (tunai) {
                    Surface(Modifier.fillMaxWidth(), MaterialTheme.shapes.large, MaterialTheme.colorScheme.surfaceContainerHigh) {
                        Row(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                            CashFigure("Uang diterima", rupiah(paid), MaterialTheme.colorScheme.onSurface, Alignment.Start, Modifier.weight(1f))
                            if (cash.isEmpty()) Unit
                            else if (enough) CashFigure("Kembalian", rupiah(paid - total), MaterialTheme.colorScheme.primary, Alignment.End)
                            else CashFigure("Masih kurang", rupiah(total - paid), MaterialTheme.colorScheme.error, Alignment.End)
                        }
                    }
                    Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 4.dp), Arrangement.spacedBy(8.dp)) {
                        cashSuggestions(total).forEach {
                            SuggestionChip({ cash = "$it" }, { Text(if (it == total) "Uang pas" else rupiah(it)) })
                        }
                    }
                    Keypad(keyHeight) { key -> cash = if (key == null) cash.dropLast(1) else (cash + key).digits() }
                } else Text("Pastikan pembayaran $method sebesar ${rupiah(total)} sudah masuk sebelum menyelesaikan transaksi.",
                    Modifier.padding(vertical = 16.dp), style = MaterialTheme.typography.bodyLarge)
            }
        }
        Button({ vm.pay(method, paid, onDone) },
            Modifier.widthIn(max = 520.dp).fillMaxWidth().padding(16.dp).heightIn(min = 56.dp),
            enabled = !vm.busy && enough && (!tunai || cash.isNotEmpty() || total == 0L), shape = MaterialTheme.shapes.large,
        ) { Text("Selesaikan transaksi", style = MaterialTheme.typography.titleMedium) }
    }
}

@Composable
private fun CashFigure(label: String, value: String, color: Color, align: Alignment.Horizontal, modifier: Modifier = Modifier) =
    Column(modifier, horizontalAlignment = align) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = color)
    }

/** Tombol angka; null berarti hapus satu angka. */
@Composable
private fun Keypad(keyHeight: Dp, onKey: (String?) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("000", "0", null)).forEach { row ->
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            row.forEach { key ->
                OutlinedButton({ onKey(key) }, Modifier.weight(1f).height(keyHeight), shape = MaterialTheme.shapes.large,
                    contentPadding = PaddingValues(0.dp),
                    colors = ButtonDefaults.outlinedButtonColors(MaterialTheme.colorScheme.surfaceContainerLow, MaterialTheme.colorScheme.onSurface)) {
                    Text(key ?: "Hapus", style = if (key == null) MaterialTheme.typography.titleMedium else MaterialTheme.typography.headlineSmall)
                }
            }
        }
    }
}
