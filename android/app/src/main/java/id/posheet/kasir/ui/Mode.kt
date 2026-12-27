package id.posheet.kasir.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import id.posheet.kasir.PosViewModel
import id.posheet.kasir.data.AppState
import id.posheet.kasir.data.Role

/** Muncul setelah HP terhubung ke spreadsheet dan tidak bisa dilewati. */
@Composable
fun ChooseRoleDialog(vm: PosViewModel, state: AppState) {
    var picked by remember { mutableStateOf<Role?>(null) }
    if (picked == Role.Admin) return AdminPinDialog(vm, state, canCreate = true) { picked = null }
    if (picked == Role.Kasir) return CashierPinDialog(vm, state) { picked = null }
    val cashierPin = state.data.settings.cashierPin
    val ready = state.lastSync > 0
    AlertDialog(
        onDismissRequest = {}, title = { Text("HP ini dipakai sebagai apa?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                RoleCard("Kasir", "Hanya menu Kasir, Riwayat, dan Atur." + if (cashierPin.isEmpty()) "" else " Memerlukan PIN Kasir.", ready) {
                    vm.sync()
                    if (cashierPin.isEmpty()) vm.becomeCashier("") {} else picked = Role.Kasir
                }
                RoleCard("Admin", "Semua menu. Memerlukan PIN Admin.", ready) { vm.sync(); picked = Role.Admin }
                if (!ready) Text(if (state.syncing) "Mengambil data dari spreadsheet…" else state.syncError ?: "Menunggu data dari spreadsheet",
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = { if (!ready && !state.syncing) TextButton(vm::sync) { Text("Coba lagi") } },
    )
}

@Composable
private fun RoleCard(title: String, body: String, enabled: Boolean = true, onClick: () -> Unit) =
    OutlinedCard(onClick, Modifier.fillMaxWidth(), enabled) {
        Column(Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(body, style = MaterialTheme.typography.bodyMedium)
        }
    }

/**
 * [canCreate] hanya saat HP baru dihubungkan. Dari mode Kasir PIN tidak boleh dibuat di sini,
 * supaya kasir tidak bisa mengangkat dirinya sendiri menjadi admin.
 */
@Composable
private fun AdminPinDialog(vm: PosViewModel, state: AppState, canCreate: Boolean, onClose: () -> Unit) {
    var pin by remember { mutableStateOf("") }
    var again by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val exists = state.data.settings.validKioskPin != null
    val valid = pin.length >= 4 && (exists || pin == again)
    AlertDialog(
        onDismissRequest = onClose, title = { Text(if (exists || !canCreate) "Masuk mode Admin" else "Buat PIN Admin") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (exists) PinField(pin, "PIN Admin", error) { pin = it; error = null }
                else if (!canCreate) Text("Belum ada PIN Admin. Pemilik perlu mengisi PIN Admin (4–8 angka) di sheet Pengaturan, lalu buka lagi menu ini.")
                else {
                    Text("Spreadsheet ini belum punya PIN Admin. PIN yang dibuat disimpan di sheet Pengaturan, baris PIN Admin, dan juga dipakai untuk keluar dari mode kiosk.")
                    PinField(pin, "PIN (4–8 angka)", error) { pin = it; error = null }
                    PinField(again, "Ulangi PIN", if (again.length >= pin.length && again != pin) "PIN tidak sama" else null) { again = it }
                }
            }
        },
        confirmButton = {
            if (exists || canCreate) TextButton({
                vm.becomeAdmin(pin) { if (it == null) onClose() else { error = it; pin = "" } }
            }, enabled = !vm.busy && valid) { Text(if (exists) "Masuk" else "Buat & masuk") }
        },
        dismissButton = { TextButton(onClose) { Text("Kembali") } },
    )
}

@Composable
private fun CashierPinDialog(vm: PosViewModel, state: AppState, onClose: () -> Unit) {
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val problem = state.data.settings.cashierPinProblem
    AlertDialog(
        onDismissRequest = onClose, title = { Text("Masuk mode Kasir") },
        text = {
            if (problem != null) Text("$problem Minta pemilik memperbaikinya, lalu buka lagi menu ini.")
            else PinField(pin, "PIN Kasir", error) { pin = it; error = null }
        },
        confirmButton = {
            if (problem == null) TextButton({
                vm.becomeCashier(pin) { if (it == null) onClose() else { error = it; pin = "" } }
            }, enabled = !vm.busy && pin.length >= 4) { Text("Masuk") }
        },
        dismissButton = { TextButton(onClose) { Text("Kembali") } },
    )
}

/** Mengunci seluruh aplikasi selama PIN Kasir di HP berbeda dari sheet. Tidak bisa ditutup tanpa PIN yang benar. */
@Composable
fun CashierLock(vm: PosViewModel, state: AppState) {
    var admin by remember { mutableStateOf(false) }
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    if (admin) return AdminPinDialog(vm, state, canCreate = false) { admin = false }
    val problem = state.data.settings.cashierPinProblem
    AlertDialog(
        onDismissRequest = {}, title = { Text("Aplikasi terkunci") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(if (problem == null) "PIN Kasir di spreadsheet sudah diganti. Masukkan PIN yang baru untuk melanjutkan."
                    else "$problem Minta pemilik memperbaikinya, lalu ketuk Periksa lagi.")
                if (problem == null) PinField(pin, "PIN Kasir", error) { pin = it; error = null }
            }
        },
        confirmButton = {
            if (problem != null) TextButton(vm::sync, enabled = !state.syncing) { Text(if (state.syncing) "Memeriksa…" else "Periksa lagi") }
            else TextButton({
                // PIN salah: ambil ulang dari sheet, siapa tahu baru saja diganti lagi.
                vm.becomeCashier(pin) { if (it != null) { error = it; pin = ""; vm.sync() } }
            }, enabled = !vm.busy && pin.length >= 4) { Text("Buka") }
        },
        dismissButton = { TextButton({ admin = true }) { Text("Masuk sebagai Admin") } },
    )
}

@Composable
fun ModeSection(vm: PosViewModel, state: AppState) {
    val cashier = state.config.role == Role.Kasir
    var asking by remember { mutableStateOf(false) }
    val settings = state.data.settings
    Column {
        Text("Mode ${if (cashier) "Kasir" else "Admin"}", style = MaterialTheme.typography.titleLarge)
        Text(if (cashier) "Produk, Laporan, dan pengaturan toko disembunyikan." else "Semua menu terbuka. Pakai mode Kasir untuk HP karyawan.",
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (!cashier) settings.cashierPinProblem?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        OutlinedButton({
            vm.sync()
            if (!cashier && settings.cashierPin.isEmpty()) vm.becomeCashier("") {} else asking = true
        }, Modifier.padding(top = 8.dp)) {
            Text(if (cashier) "Masuk mode Admin" else "Ganti ke mode Kasir")
        }
    }
    // Dialog hilang bersama perpindahan mode, jadi penandanya ikut dibersihkan.
    LaunchedEffect(cashier) { asking = false }
    if (asking) if (cashier) AdminPinDialog(vm, state, canCreate = false) { asking = false } else CashierPinDialog(vm, state) { asking = false }
}
