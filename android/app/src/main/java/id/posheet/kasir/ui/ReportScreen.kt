package id.posheet.kasir.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import id.posheet.kasir.data.AppState
import id.posheet.kasir.data.buildReport
import id.posheet.kasir.data.rupiah
import java.time.LocalDate

private val Periods = listOf("Hari ini" to 0L, "7 hari" to 6L, "30 hari" to 29L)

@Composable
fun ReportScreen(state: AppState) {
    var period by rememberSaveable { mutableIntStateOf(0) }
    val today = LocalDate.now()
    val r = remember(state.data.sales, period, today) {
        buildReport(state.data.sales, today.minusDays(Periods[period].second), today)
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Periods.forEachIndexed { i, p -> FilterChip(period == i, { period = i }, { Text(p.first) }) }
        }
        Spacer(Modifier.height(16.dp))
        Text("Omzet", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(rupiah(r.revenue), style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        AmountRow("Jumlah transaksi", "${r.count}")
        if (r.count > 0) AmountRow("Rata-rata per transaksi", rupiah(r.revenue / r.count))
        AmountRow("Laba kotor", rupiah(r.profit))
        Text("Penjualan dikurangi harga modal dan diskon, belum termasuk pajak dan biaya lain. Produk tanpa harga modal dihitung bermodal nol.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

        if (r.count == 0) Text("Belum ada penjualan pada periode ini.", Modifier.padding(vertical = 24.dp))
        else {
            Section("Metode pembayaran") { r.byMethod.forEach { (m, v) -> AmountRow(m, rupiah(v)) } }
            Section("Produk terlaris") {
                r.topProducts.forEach { (n, q, v) -> AmountRow("$n  ×$q", rupiah(v)) }
            }
            if (period > 0) Section("Per hari") {
                r.daily.forEach { (d, c, v) -> AmountRow("${dayLabel(d)}  ($c)", rupiah(v)) }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    HorizontalDivider(Modifier.padding(vertical = 16.dp))
    Text(title, Modifier.padding(bottom = 4.dp), style = MaterialTheme.typography.titleMedium)
    Column(content = content)
}
