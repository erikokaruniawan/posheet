package id.posheet.kasir.ui

import android.bluetooth.BluetoothAdapter
import android.content.ActivityNotFoundException
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import id.posheet.kasir.PosViewModel
import id.posheet.kasir.data.PrinterConfig
import id.posheet.kasir.print.BluetoothPrinter
import id.posheet.kasir.print.Paper
import id.posheet.kasir.print.PrinterDevice

@Composable
fun PrinterSection(vm: PosViewModel, printer: PrinterConfig) {
    var choosing by remember { mutableStateOf(false) }
    val enable = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (vm.bluetooth.enabled) choosing = true else vm.say("Bluetooth harus dinyalakan untuk memakai printer")
    }
    fun open() {
        if (vm.bluetooth.enabled) choosing = true
        else enable.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        // Tanpa izin mencari pun, printer yang sudah dipasangkan lewat setelan HP tetap bisa dipilih.
        if (vm.bluetooth.canConnect) open()
        else vm.say("Izin Bluetooth ditolak. Aktifkan lewat Setelan HP > Aplikasi > POSHEET > Izin.")
    }

    Column {
        Text("Printer struk", style = MaterialTheme.typography.titleLarge)
        Text(
            when {
                !vm.bluetooth.available -> "HP ini tidak punya Bluetooth."
                printer.address.isEmpty() -> "Belum ada printer. Nyalakan printer thermal Bluetooth, lalu ketuk Pilih printer."
                else -> "${printer.name} · ${printer.address}"
            },
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (!vm.bluetooth.available) return@Column
        Text("Lebar kertas", Modifier.padding(top = 12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Paper.entries.forEach {
                FilterChip(printer.paper == it, { vm.savePrinter(printer.copy(paper = it)) }, { Text("${it.mm} mm") })
            }
        }
        if (printer.address.isNotEmpty()) Row(
            Modifier.fillMaxWidth().toggleable(printer.auto, role = Role.Switch) { vm.savePrinter(printer.copy(auto = it)) }.padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Cetak otomatis setelah pembayaran", Modifier.weight(1f))
            Switch(printer.auto, null)
        }
        Row(Modifier.padding(top = 4.dp), Arrangement.spacedBy(8.dp)) {
            val choose = { if (vm.bluetooth.canConnect && vm.bluetooth.canScan) open() else ask.launch(BluetoothPrinter.PERMISSIONS) }
            if (printer.address.isEmpty()) Button(choose) { Text("Pilih printer") }
            else {
                Button(vm::printTest, enabled = !vm.printing) { Text(if (vm.printing) "Mencetak…" else "Cetak uji") }
                OutlinedButton(choose) { Text("Ganti printer") }
            }
        }
        if (printer.address.isNotEmpty()) TextButton({ vm.savePrinter(printer.copy(address = "", name = "", auto = false)) }) {
            Text("Lepas printer")
        }
    }
    if (choosing) ChooseDialog(vm) { choosing = false }
}

@Composable
private fun ChooseDialog(vm: PosViewModel, onClose: () -> Unit) {
    val context = LocalContext.current
    val canScan = vm.bluetooth.canScan
    var paired by remember { mutableStateOf(emptyList<PrinterDevice>()) }
    var found by remember { mutableStateOf(emptyList<PrinterDevice>()) }
    var scan by remember { mutableIntStateOf(0) }
    var scanning by remember { mutableStateOf(canScan) }
    var pairing by remember { mutableStateOf<PrinterDevice?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    // Diperbarui saat kembali dari setelan Bluetooth HP.
    LifecycleResumeEffect(Unit) { paired = vm.bluetooth.paired(); onPauseOrDispose { } }
    LaunchedEffect(scan) {
        if (!canScan) return@LaunchedEffect
        scanning = true
        vm.bluetooth.discover().collect { d -> found = found.filter { it.address != d.address } + d }
        scanning = false
    }
    fun choose(d: PrinterDevice) {
        pairing = d
        error = null
        vm.choosePrinter(d) { message -> pairing = null; error = message; if (message == null) onClose() }
    }

    AlertDialog(
        onDismissRequest = { if (pairing == null) onClose() }, title = { Text("Pilih printer") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                error?.let { Text(it, Modifier.padding(bottom = 8.dp), color = MaterialTheme.colorScheme.error) }
                pairing?.let { Text("Memasangkan ${it.name}… Bila diminta PIN, coba 0000 atau 1234.", Modifier.padding(bottom = 8.dp)) }
                val near = found.filter { d -> paired.none { it.address == d.address } }
                DeviceList("Sudah dipasangkan", paired, pairing == null, ::choose)
                DeviceList("Di sekitar", near, pairing == null, ::choose)
                if (scanning) Row(Modifier.padding(vertical = 12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                    CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                    Text("Mencari printer…")
                } else if (near.isEmpty()) Text(
                    if (canScan) "Tidak ada perangkat baru. Pastikan printer menyala dan dekat. Di Android 11 ke bawah, Lokasi HP juga harus menyala."
                    else "Tanpa izin mencari, pasangkan printer lewat setelan Bluetooth HP, lalu kembali ke sini.",
                    Modifier.padding(vertical = 8.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                TextButton({
                    try { context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS)) }
                    catch (_: ActivityNotFoundException) { error = "Setelan Bluetooth tidak bisa dibuka dari sini" }
                }) { Text("Buka setelan Bluetooth HP") }
            }
        },
        confirmButton = { if (canScan) TextButton({ found = emptyList(); scan++ }, enabled = !scanning && pairing == null) { Text("Cari lagi") } },
        dismissButton = { TextButton(onClose, enabled = pairing == null) { Text("Tutup") } },
    )
}

@Composable
private fun DeviceList(title: String, devices: List<PrinterDevice>, enabled: Boolean, onChoose: (PrinterDevice) -> Unit) {
    if (devices.isEmpty()) return
    Text(title, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
    devices.sortedByDescending { it.looksLikePrinter }.forEach { d ->
        Column(Modifier.fillMaxWidth().clickable(enabled, role = Role.Button) { onChoose(d) }.padding(vertical = 10.dp)) {
            Text(d.name)
            Text(d.address, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
