package id.posheet.kasir.ui

import android.content.ActivityNotFoundException
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import id.posheet.kasir.PosViewModel
import id.posheet.kasir.data.AppState

/** Menyimpan dan memuat URL + token sebagai berkas .psht terenkripsi. */
@Composable
fun ConnectionFileButtons(vm: PosViewModel, state: AppState) {
    val create = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { it?.let(vm::saveConnection) }
    // Jenis berkas .psht tidak dikenal Android, jadi semua berkas harus ditampilkan.
    val open = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(vm::loadConnection) }
    fun launch(block: () -> Unit) = try { block() } catch (_: ActivityNotFoundException) { vm.say("Aplikasi pengelola file tidak ditemukan") }

    Column {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton({ launch { open.launch(arrayOf("*/*")) } }, enabled = !vm.busy) { Text("Muat file .psht") }
            if (state.config.connected) TextButton({
                val name = state.data.settings.name.filter { it.isLetterOrDigit() || it == ' ' }.trim().ifEmpty { "posheet" }
                launch { create.launch("$name.psht") }
            }, enabled = !vm.busy) { Text("Simpan file .psht") }
        }
        if (state.config.connected) Text("Siapa pun yang punya file ini bisa terhubung ke spreadsheet Anda. Kirim hanya ke orang yang dipercaya.",
            color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
    }
}
