package id.posheet.kasir.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import id.posheet.kasir.PosViewModel
import id.posheet.kasir.R
import id.posheet.kasir.data.AppState
import id.posheet.kasir.data.LOGO_ID

enum class Tab(val label: String) { Kasir("Kasir"), Produk("Produk"), Riwayat("Riwayat"), Laporan("Laporan"), Atur("Atur") }

@Composable
private fun Tab.icon(): Painter = when (this) {
    Tab.Kasir -> rememberVectorPainter(Icons.Filled.ShoppingCart)
    Tab.Produk -> rememberVectorPainter(Icons.AutoMirrored.Filled.List)
    Tab.Riwayat -> painterResource(R.drawable.ic_receipt)
    Tab.Laporan -> painterResource(R.drawable.ic_chart)
    Tab.Atur -> rememberVectorPainter(Icons.Filled.Settings)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PosheetApp(vm: PosViewModel) {
    val state by vm.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var chosen by rememberSaveable { mutableStateOf(Tab.Kasir) }
    val kiosk = state.config.kiosk
    val tabs = when {
        kiosk -> listOf(Tab.Kasir)
        state.config.restricted -> listOf(Tab.Kasir, Tab.Riwayat, Tab.Atur)
        else -> Tab.entries
    }
    val tab = if (chosen in tabs) chosen else Tab.Kasir
    var paying by rememberSaveable { mutableStateOf(false) }
    // Pembayaran memakai layar penuh supaya tombol angkanya besar.
    val fullScreen = tab == Tab.Kasir && paying && vm.cartItems(state.data.products).isNotEmpty()
    var unlocking by remember { mutableStateOf(false) }
    LaunchedEffect(kiosk) { if (kiosk) chosen = Tab.Kasir }

    LaunchedEffect(Unit) {
        vm.messages.collect { snackbar.currentSnackbarData?.dismiss(); snackbar.showSnackbar(it) }
    }
    // Di mode kiosk tombol Kembali tidak boleh menutup aplikasi.
    BackHandler(kiosk || tab != Tab.Kasir) { chosen = Tab.Kasir }

    Scaffold(
        // Menerima fokus awal; tanpa ini Android 8 memfokuskan pencarian dan memunculkan keyboard.
        modifier = Modifier.focusable(),
        topBar = {
            if (!fullScreen) TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (tab == Tab.Kasir && LOGO_ID in state.photos) {
                            StoreLogo(state, vm.photoStore, Modifier.size(40.dp).clip(MaterialTheme.shapes.small))
                            Spacer(Modifier.width(12.dp))
                        }
                        Text(if (tab == Tab.Kasir) state.data.settings.name.ifBlank { "Kasir" } else tab.label,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                },
                actions = {
                    SyncButton(state, vm::sync) { if (!kiosk) chosen = Tab.Atur }
                    // Sinkron dulu, siapa tahu pemilik baru saja mengganti PIN di spreadsheet.
                    if (kiosk) IconButton({ vm.sync(); unlocking = true }) { Icon(Icons.Filled.Lock, "Keluar dari mode kiosk") }
                },
            )
        },
        bottomBar = {
            // Sembunyikan navigasi ketika keyboard tampil agar ruang ketik lega.
            if (!kiosk && !fullScreen && WindowInsets.ime.getBottom(androidx.compose.ui.platform.LocalDensity.current) == 0) NavigationBar {
                tabs.forEach {
                    NavigationBarItem(tab == it, { chosen = it }, { Icon(it.icon(), null) }, label = { Text(it.label) },
                        colors = NavigationBarItemDefaults.colors(selectedTextColor = MaterialTheme.colorScheme.primary))
                }
            }
        },
    ) { pad ->
        Box(Modifier.padding(pad).consumeWindowInsets(pad).imePadding().fillMaxSize()) {
            if (state.loaded) when (tab) {
                Tab.Kasir -> CashierScreen(vm, state, paying, { paying = it }) { chosen = Tab.Produk }
                Tab.Produk -> ProductsScreen(vm, state)
                Tab.Riwayat -> HistoryScreen(vm, state)
                Tab.Laporan -> ReportScreen(state)
                Tab.Atur -> SettingsScreen(vm, state)
            }
        }
    }
    // Pesan tampil di atas judul, bukan di bawah, supaya tombol keranjang dan Bayar tidak tertutup.
    Box(Modifier.fillMaxWidth().statusBarsPadding(), Alignment.TopCenter) { SnackbarHost(snackbar) }
    if (state.loaded && !kiosk && state.config.connected && state.config.role == null && !vm.connecting) ChooseRoleDialog(vm, state)
    if (kiosk && unlocking) ExitKioskDialog(vm) { unlocking = false }
    vm.receipt?.let { sale -> ReceiptDialog(vm, state, sale, canShare = !kiosk) { vm.receipt = null } }
    // Terakhir, supaya tampil di atas dialog lain.
    if (state.cashierPinExpired && !vm.connecting) CashierLock(vm, state)
}

@Composable
private fun SyncButton(state: AppState, onSync: () -> Unit, onSetup: () -> Unit) {
    val pending = state.data.pending
    val problem = state.syncError != null || state.data.rejected.isNotEmpty()
    val label = when {
        !state.config.connected -> "Hubungkan Sheet"
        state.syncing -> "Mengirim…"
        state.data.rejected.isNotEmpty() -> "Perlu dicek"
        pending > 0 -> "$pending belum terkirim"
        problem -> "Gagal sinkron"
        else -> "Tersinkron"
    }
    val open = !state.config.connected || problem
    TextButton(
        onClick = { if (state.config.connected) onSync(); if (open) onSetup() },
        enabled = !state.syncing,
        colors = ButtonDefaults.textButtonColors(
            contentColor = if (open || pending > 0) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
        ),
    ) {
        if (state.syncing) { CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp); Spacer(Modifier.width(8.dp)) }
        Text(label)
    }
}
