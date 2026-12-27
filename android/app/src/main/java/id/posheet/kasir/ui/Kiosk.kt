package id.posheet.kasir.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import id.posheet.kasir.PosViewModel
import id.posheet.kasir.data.AppState

@Composable
internal fun PinField(value: String, label: String, error: String? = null, onValue: (String) -> Unit) = OutlinedTextField(
    value, { v -> onValue(v.filter { it in '0'..'9' }.take(8)) }, label = { Text(label) }, singleLine = true,
    isError = error != null, supportingText = error?.let { { Text(it) } },
    visualTransformation = PasswordVisualTransformation(),
    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
)

@Composable
fun KioskSection(vm: PosViewModel, state: AppState) {
    var open by remember { mutableStateOf(false) }
    val settings = state.data.settings
    Column {
        Text("Mode kiosk", style = MaterialTheme.typography.titleLarge)
        Text("Mengunci HP ini di layar Kasir. Produk, Riwayat, Laporan, dan Atur disembunyikan sampai PIN dimasukkan.",
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (settings.kioskPin.isNotEmpty() && settings.validKioskPin == null) Text(
            "PIN Admin di sheet Pengaturan tidak dipakai karena bukan 4–8 angka.", color = MaterialTheme.colorScheme.error)
        OutlinedButton({ open = true }, Modifier.padding(top = 8.dp)) { Text("Aktifkan mode kiosk") }
    }
    if (open) StartDialog(settings.validKioskPin, !state.config.restricted, { open = false }) { open = false; vm.startKiosk(it) }
}

@Composable
private fun StartDialog(sheetPin: String?, canReplace: Boolean, onDismiss: () -> Unit, onStart: (String) -> Unit) {
    var replace by remember { mutableStateOf(sheetPin == null) }
    if (!replace) return AlertDialog(
        onDismissRequest = onDismiss, title = { Text("Aktifkan mode kiosk?") },
        text = { Text("Untuk keluar, pakai PIN Admin yang tersimpan di spreadsheet: sheet Pengaturan, baris PIN Admin.") },
        confirmButton = { TextButton({ onStart(sheetPin!!) }) { Text("Aktifkan") } },
        dismissButton = { if (canReplace) TextButton({ replace = true }) { Text("Ganti PIN") } else TextButton(onDismiss) { Text("Kembali") } },
    )
    var pin by remember { mutableStateOf("") }
    var again by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss, title = { Text("Buat PIN Admin") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("PIN ini untuk masuk mode Admin dan keluar dari mode kiosk di semua HP. Tersimpan di spreadsheet: sheet Pengaturan, baris PIN Admin.")
                PinField(pin, "PIN (4–8 angka)") { pin = it }
                PinField(again, "Ulangi PIN", if (again.length >= pin.length && again != pin) "PIN tidak sama" else null) { again = it }
            }
        },
        confirmButton = { TextButton({ onStart(pin) }, enabled = pin.length >= 4 && pin == again) { Text("Aktifkan") } },
        dismissButton = { TextButton(onDismiss) { Text("Kembali") } },
    )
}

@Composable
fun ExitKioskDialog(vm: PosViewModel, onClose: () -> Unit) {
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onClose, title = { Text("Keluar dari mode kiosk") },
        text = { PinField(pin, "PIN Admin", error) { pin = it; error = null } },
        confirmButton = {
            TextButton({ vm.stopKiosk(pin) { if (it == null) onClose() else { error = it; pin = "" } } },
                enabled = !vm.busy && pin.length >= 4) { Text("Buka") }
        },
        dismissButton = { TextButton(onClose) { Text("Kembali") } },
    )
}
