package id.posheet.kasir.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import id.posheet.kasir.PosViewModel
import id.posheet.kasir.data.*

@Composable
fun SettingsScreen(vm: PosViewModel, state: AppState) {
    var guide by rememberSaveable { mutableStateOf(false) }
    val scroll = rememberScrollState()
    if (guide) GuideScreen(state.config.connected, vm::say) { guide = false }
    else Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = 16.dp)) {
        SettingsSections(vm, state) { guide = true }
    }
}

@Composable
private fun SettingsSections(vm: PosViewModel, state: AppState, onGuide: () -> Unit) {
    OutlinedCard(onGuide, Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 20.dp)) {
        Column(Modifier.padding(16.dp)) {
            Text("Panduan penggunaan", style = MaterialTheme.typography.titleMedium)
            Text("Cara menyiapkan Google Spreadsheet, memakai aplikasi, dan mengatasi masalah",
                color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
        }
    }
    // Mode Kasir: token, data toko, dan penghapusan data hanya untuk admin.
    val restricted = state.config.restricted
    ConnectionSection(vm, state)
    SectionDivider()
    if (state.config.connected) { ModeSection(vm, state); SectionDivider() }
    if (restricted) CashierNameSection(vm, state) else StoreSection(vm, state)
    SectionDivider()
    ThemeSection(vm, state)
    SectionDivider()
    PrinterSection(vm, state.config.printer)
    if (state.config.connected && !restricted) { SectionDivider(); OldSalesSection(vm) }
    if (!restricted || state.data.settings.validKioskPin != null) { SectionDivider(); KioskSection(vm, state) }
    Spacer(Modifier.height(24.dp))
}

@Composable
private fun SectionDivider() = HorizontalDivider(Modifier.padding(vertical = 24.dp))

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ThemeSection(vm: PosViewModel, state: AppState) {
    val chosen = ThemeColor.of(state.config.theme)
    Text("Warna tampilan", style = MaterialTheme.typography.titleLarge)
    Text("Berlaku di HP ini saja.", color = MaterialTheme.colorScheme.onSurfaceVariant)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        ThemeColor.entries.forEach {
            FilterChip(it == chosen, { vm.saveTheme(it.name) }, { Text(it.label) },
                leadingIcon = { Box(Modifier.size(20.dp).background(it.main, CircleShape).border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)) })
        }
    }
}

@Composable
private fun CashierNameSection(vm: PosViewModel, state: AppState) {
    var cashier by rememberSaveable(state.config.cashier) { mutableStateOf(state.config.cashier) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Nama kasir", style = MaterialTheme.typography.titleLarge)
        OutlinedTextField(cashier, { cashier = it }, Modifier.fillMaxWidth(), label = { Text("Nama kasir di HP ini") }, singleLine = true)
        Button({ vm.saveSettings(state.data.settings, cashier) }, enabled = !vm.busy) { Text("Simpan nama") }
    }
}

@Composable
private fun ConnectionSection(vm: PosViewModel, state: AppState) {
    val c = state.config
    var url by rememberSaveable(c.url) { mutableStateOf(c.url) }
    var token by rememberSaveable(c.token) { mutableStateOf(c.token) }
    var showToken by remember { mutableStateOf(false) }
    var confirmDiscard by remember { mutableStateOf(false) }
    val rejected = state.data.rejected.map {
        if (it.startsWith("Jenis operasi tidak dikenal")) "skrip di Google masih versi lama, terbitkan Versi baru dari Code.gs lalu ketuk Coba lagi" else it
    }

    Text("Google Spreadsheet", style = MaterialTheme.typography.titleLarge)
    Text(
        when {
            !c.connected -> "Belum terhubung. Kasir tetap bisa dipakai; data disimpan di HP ini sampai dihubungkan."
            state.syncError != null -> state.syncError
            state.lastSync > 0 -> "Terakhir sinkron ${formatTime(state.lastSync)}"
            else -> "Menunggu sinkronisasi pertama"
        },
        color = if (state.syncError != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
    )
    if (state.outdatedScript) Text(
        "Skrip di Google masih versi lama, sebagian fitur belum berfungsi. Ikuti \"Memperbarui skrip\" di Panduan penggunaan.",
        color = MaterialTheme.colorScheme.error,
    )
    if (state.data.pending > 0) Text("${state.data.pending} perubahan belum terkirim")
    if (rejected.isNotEmpty()) {
        Text("${rejected.size} perubahan ditolak spreadsheet: ${rejected.distinct().take(3).joinToString("; ")}",
            color = MaterialTheme.colorScheme.error)
        Row {
            TextButton(vm::retryRejected) { Text("Coba lagi") }
            if (!c.restricted) TextButton({ confirmDiscard = true }) { Text("Buang") }
        }
    }
    if (!c.restricted) {
        OutlinedTextField(url, { url = it.trim() }, Modifier.fillMaxWidth().padding(top = 8.dp),
            label = { Text("URL Web app") }, placeholder = { Text("https://script.google.com/…/exec") }, singleLine = true,
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Uri))
        OutlinedTextField(token, { token = it.trim() }, Modifier.fillMaxWidth().padding(top = 8.dp),
            label = { Text("Token") }, singleLine = true,
            visualTransformation = if (showToken) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, keyboardType = KeyboardType.Password),
            trailingIcon = { TextButton({ showToken = !showToken }) { Text(if (showToken) "Tutup" else "Lihat") } })
    }
    Row(Modifier.padding(top = 12.dp), Arrangement.spacedBy(8.dp)) {
        if (!c.restricted) Button({ vm.connect(url, token) }, enabled = !vm.busy && url.isNotBlank() && token.isNotBlank()) {
            Text(if (vm.busy) "Menghubungkan…" else "Simpan & hubungkan")
        }
        if (c.connected) OutlinedButton(vm::sync, enabled = !state.syncing) { Text("Sinkronkan") }
    }
    if (!c.restricted) ConnectionFileButtons(vm, state)
    if (c.connected && (state.data.settings.hasLogo || state.data.products.any { it.hasImage })) {
        state.photoError?.let { Text(it, Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.error) }
        TextButton(vm::reloadPhotos, enabled = !state.loadingPhotos) {
            Text(if (state.loadingPhotos) "Memuat foto…" else "Muat ulang foto & logo")
        }
    }
    if (confirmDiscard) ConfirmDialog("Buang perubahan yang ditolak?",
        "Perubahan ini tidak akan pernah masuk ke spreadsheet.", "Buang", { confirmDiscard = false }, vm::discardRejected)
}

@Composable
private fun StoreSection(vm: PosViewModel, state: AppState) {
    val s = state.data.settings
    var cashier by rememberSaveable(state.config.cashier) { mutableStateOf(state.config.cashier) }
    var name by rememberSaveable(s.name) { mutableStateOf(s.name) }
    var address by rememberSaveable(s.address) { mutableStateOf(s.address) }
    var phone by rememberSaveable(s.phone) { mutableStateOf(s.phone) }
    var footer by rememberSaveable(s.footer) { mutableStateOf(s.footer) }
    var tax by rememberSaveable(s.taxPercent) { mutableStateOf(percentText(s.taxPercent)) }
    val taxValue = tax.ifBlank { "0" }.replace(',', '.').toDoubleOrNull()?.takeIf { it in 0.0..100.0 }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val fill = Modifier.fillMaxWidth()
        Text("Toko & struk", style = MaterialTheme.typography.titleLarge)
        Text("Logo toko", color = MaterialTheme.colorScheme.onSurfaceVariant)
        PhotoPicker(vm, Product(LOGO_ID, name, hasImage = s.hasLogo), state.photos[LOGO_ID], PhotoChange.None, ContentScale.Fit, vm::saveLogo)
        Text("Logo langsung tersimpan setelah dipilih.", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        OutlinedTextField(name, { name = it }, fill, label = { Text("Nama toko") }, singleLine = true)
        OutlinedTextField(address, { address = it }, fill, label = { Text("Alamat") })
        OutlinedTextField(phone, { phone = it }, fill, label = { Text("Telepon") }, singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone))
        OutlinedTextField(footer, { footer = it }, fill, label = { Text("Catatan di bawah struk") })
        OutlinedTextField(tax, { tax = it.take(5) }, fill, label = { Text("Pajak (%)") }, singleLine = true, isError = taxValue == null,
            supportingText = { Text("Isi 0 bila tidak memungut pajak") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
        OutlinedTextField(cashier, { cashier = it }, fill, label = { Text("Nama kasir di HP ini") }, singleLine = true)
        Button({
            vm.saveSettings(s.copy(name = name.trim(), address = address.trim(), phone = phone.trim(), footer = footer.trim(), taxPercent = taxValue!!), cashier)
        }, enabled = !vm.busy && taxValue != null && name.isNotBlank()) { Text("Simpan pengaturan") }
    }
}

@Composable
private fun OldSalesSection(vm: PosViewModel) {
    var years by rememberSaveable { mutableIntStateOf(2) }
    var found by remember { mutableStateOf<OldSales?>(null) }
    Column {
        Text("Hapus transaksi lama", style = MaterialTheme.typography.titleLarge)
        Text("Meringankan spreadsheet dengan menghapus transaksi yang lebih tua dari:", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(1, 2, 3, 5).forEach { FilterChip(years == it, { years = it }, { Text("$it tahun") }) }
        }
        OutlinedButton({ vm.countOldSales(years) { found = it } }, enabled = !vm.busy) {
            Text(if (vm.busy) "Memeriksa…" else "Periksa transaksi lama")
        }
    }
    found?.let { old ->
        val date = formatTime(old.before, "d MMMM yyyy")
        if (old.count == 0) AlertDialog({ found = null }, { TextButton({ found = null }) { Text("Tutup") } },
            title = { Text("Tidak ada yang perlu dihapus") }, text = { Text("Tidak ada transaksi sebelum $date.") })
        else ConfirmDialog("Hapus ${old.count} transaksi?",
            "Semua transaksi sebelum $date beserta detailnya dihapus permanen dari spreadsheet. Produk dan stok tidak berubah. " +
                "Bila masih diperlukan untuk pajak atau pembukuan, salin dulu lewat File > Buat salinan di Google Sheets.",
            "Hapus permanen", { found = null }) { vm.deleteOldSales(old) }
    }
}
