package id.posheet.kasir.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import id.posheet.kasir.PosViewModel
import id.posheet.kasir.data.*
import java.time.LocalDate

fun dayLabel(d: LocalDate): String = when (d) {
    LocalDate.now() -> "Hari ini"
    LocalDate.now().minusDays(1) -> "Kemarin"
    else -> d.format(java.time.format.DateTimeFormatter.ofPattern("EEEE, d MMM yyyy", LocaleId))
}

@Composable
fun HistoryScreen(vm: PosViewModel, state: AppState) {
    var openId by rememberSaveable { mutableStateOf<String?>(null) }
    var voidId by rememberSaveable { mutableStateOf<String?>(null) }
    val sales = state.data.sales
    if (sales.isEmpty()) return EmptyState("Belum ada transaksi", "Transaksi 60 hari terakhir akan tampil di sini.")

    val groups = remember(sales) { sales.groupBy { localDate(it.time) } }
    LazyColumn {
        groups.forEach { (day, list) ->
            item(key = "d$day") {
                AmountRow(dayLabel(day), rupiah(list.filter { !it.void }.sumOf { it.totals.total }), strong = true,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            }
            items(list, key = { it.id }) { s ->
                ListItem(
                    overlineContent = {
                        Text(listOf(formatTime(s.time, "HH:mm"), s.method, s.cashier).joinToString(" · "))
                    },
                    headlineContent = {
                        Text(s.items.joinToString { "${it.qty} ${it.name}" }, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    },
                    trailingContent = {
                        Column(horizontalAlignment = Alignment.End) {
                            Text(rupiah(s.totals.total), style = MaterialTheme.typography.titleSmall,
                                textDecoration = if (s.void) TextDecoration.LineThrough else null)
                            if (s.void) Text("Dibatalkan", color = MaterialTheme.colorScheme.error)
                            else if (s.id in state.data.unsynced) Text("Belum terkirim", color = MaterialTheme.colorScheme.secondary)
                        }
                    },
                    modifier = Modifier.clickable { openId = s.id },
                )
                HorizontalDivider()
            }
        }
    }
    sales.find { it.id == openId }?.let {
        ReceiptDialog(vm, state, it, onVoid = { voidId = it.id; openId = null }) { openId = null }
    }
    voidId?.let { id ->
        ConfirmDialog("Batalkan transaksi?", "Transaksi $id tidak dihitung dalam laporan dan stoknya dikembalikan. Tindakan ini tidak dapat diurungkan.",
            "Batalkan transaksi", { voidId = null }) { vm.voidSale(id) }
    }
}
