package id.posheet.kasir.ui

import android.content.Intent
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.posheet.kasir.PosViewModel
import id.posheet.kasir.data.AppState
import id.posheet.kasir.data.Sale
import id.posheet.kasir.data.receiptText
import id.posheet.kasir.data.rupiah

@Composable
fun ReceiptDialog(vm: PosViewModel, state: AppState, sale: Sale, onVoid: (() -> Unit)? = null, canShare: Boolean = true, onClose: () -> Unit) {
    val context = LocalContext.current
    val text = receiptText(state.data.settings, sale)
    DisposableEffect(sale.id) { onDispose { vm.printError = null } }
    AlertDialog(
        onDismissRequest = onClose,
        title = {
            Text(when {
                sale.void -> "Transaksi dibatalkan"
                sale.change > 0 -> "Kembalian ${rupiah(sale.change)}"
                else -> "Lunas ${rupiah(sale.totals.total)}"
            })
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                StoreLogo(state, vm.photoStore, Modifier.size(72.dp).align(Alignment.CenterHorizontally))
                Text(text, Modifier.horizontalScroll(rememberScrollState()), fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp, lineHeight = 17.sp, softWrap = false)
                vm.printError?.let { Text(it, Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.error) }
                if (onVoid != null && !sale.void) TextButton(onVoid, Modifier.padding(top = 8.dp),
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) { Text("Batalkan transaksi ini") }
            }
        },
        confirmButton = { Button(onClose) { Text("Selesai") } },
        dismissButton = {
            if (state.config.printer.address.isNotEmpty()) TextButton({ vm.print(sale) }, enabled = !vm.printing) {
                Text(if (vm.printing) "Mencetak…" else "Cetak struk")
            }
            // Saat disematkan, Android memblokir aplikasi lain, jadi tombol ini tidak akan berfungsi.
            if (canShare) TextButton({
                val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
                context.startActivity(Intent.createChooser(send, "Bagikan struk"))
            }) { Text("Bagikan struk") }
        },
    )
}
