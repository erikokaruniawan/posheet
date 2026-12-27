package id.posheet.kasir.print

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothSocket
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.util.UUID

data class PrinterDevice(val address: String, val name: String, val paired: Boolean, val looksLikePrinter: Boolean)

/** Pesannya langsung ditampilkan ke pengguna. */
class PrinterException(message: String) : IOException(message)

/** Printer thermal lewat Bluetooth klasik (SPP). Pemanggil memastikan izin lewat [canConnect] dan [canScan]. */
@SuppressLint("MissingPermission")
class BluetoothPrinter(private val context: Context) {
    private val adapter: BluetoothAdapter? = context.getSystemService(BluetoothManager::class.java)?.adapter

    val available get() = adapter != null
    val enabled get() = adapter?.isEnabled == true
    val canConnect get() = Build.VERSION.SDK_INT < 31 || granted(Manifest.permission.BLUETOOTH_CONNECT)
    val canScan get() = granted(if (Build.VERSION.SDK_INT < 31) Manifest.permission.ACCESS_FINE_LOCATION else Manifest.permission.BLUETOOTH_SCAN)

    private fun granted(p: String) = ContextCompat.checkSelfPermission(context, p) == PackageManager.PERMISSION_GRANTED

    fun paired(): List<PrinterDevice> = adapter?.bondedDevices.orEmpty().filter(::classic).map(::describe)

    /** Perangkat di sekitar; selesai sendiri setelah pencarian Android berakhir (sekitar 12 detik). */
    fun discover(): Flow<PrinterDevice> = callbackFlow {
        val receiver = receive(BluetoothDevice.ACTION_FOUND, BluetoothAdapter.ACTION_DISCOVERY_FINISHED) { intent ->
            if (intent.action == BluetoothAdapter.ACTION_DISCOVERY_FINISHED) close()
            else device(intent)?.takeIf(::classic)?.let { trySend(describe(it)) }
        }
        if (adapter?.startDiscovery() != true) close()
        awaitClose { context.unregisterReceiver(receiver); adapter?.cancelDiscovery() }
    }

    /** Memasangkan (pairing); Android menampilkan permintaan PIN bila printernya memakai PIN. */
    suspend fun pair(address: String) {
        val target = remote(address)
        if (target.bondState == BluetoothDevice.BOND_BONDED) return
        adapter?.cancelDiscovery()
        val bonded = withTimeoutOrNull(60_000) {
            callbackFlow {
                val receiver = receive(BluetoothDevice.ACTION_BOND_STATE_CHANGED) { intent ->
                    if (device(intent)?.address == address) when (intent.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE, 0)) {
                        BluetoothDevice.BOND_BONDED -> trySend(true)
                        BluetoothDevice.BOND_NONE -> trySend(false)
                    }
                }
                if (target.bondState != BluetoothDevice.BOND_BONDING && !target.createBond()) trySend(false)
                awaitClose { context.unregisterReceiver(receiver) }
            }.first()
        }
        if (bonded != true) throw PrinterException("Pairing gagal. Pastikan printer menyala dan PIN-nya benar (biasanya 0000 atau 1234).")
    }

    suspend fun print(address: String, data: ByteArray) {
        withContext(Dispatchers.IO) {
            if (!canConnect) throw PrinterException("Izin Bluetooth belum diberikan. Buka Atur > Printer struk.")
            if (!enabled) throw PrinterException("Bluetooth HP mati. Nyalakan dulu, lalu cetak lagi.")
            val target = remote(address)
            if (canScan) adapter?.cancelDiscovery() // pencarian yang berjalan memperlambat sambungan
            connect(target).use { socket ->
                try {
                    data.asList().chunked(512).forEach { socket.outputStream.write(it.toByteArray()) }
                    socket.outputStream.flush()
                } catch (_: IOException) {
                    throw PrinterException("Sambungan ke printer terputus saat mencetak. Periksa struknya sebelum mencetak lagi.")
                }
                // Menutup sambungan terlalu cepat membuang data yang masih di antrean Bluetooth.
                delay(500L + data.size / 10)
            }
        }
    }

    private fun connect(device: BluetoothDevice): BluetoothSocket {
        // Sebagian printer murah menolak sambungan terenkripsi, jadi dicoba dua cara.
        listOf(device::createRfcommSocketToServiceRecord, device::createInsecureRfcommSocketToServiceRecord).forEach { open ->
            val socket = open(SPP)
            try { socket.connect(); return socket } catch (_: IOException) { socket.close() }
        }
        throw PrinterException("Printer tidak terhubung. Pastikan printer menyala, dekat, dan tidak sedang dipakai HP lain.")
    }

    private fun remote(address: String): BluetoothDevice =
        adapter?.getRemoteDevice(address) ?: throw PrinterException("HP ini tidak punya Bluetooth")

    private fun classic(d: BluetoothDevice) = d.type != BluetoothDevice.DEVICE_TYPE_LE

    private fun describe(d: BluetoothDevice) = PrinterDevice(
        d.address, d.name?.ifBlank { null } ?: d.address, d.bondState == BluetoothDevice.BOND_BONDED,
        d.bluetoothClass?.majorDeviceClass == BluetoothClass.Device.Major.IMAGING,
    )

    private fun device(intent: Intent) = IntentCompat.getParcelableExtra(intent, BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)

    private fun receive(vararg actions: String, block: (Intent) -> Unit): BroadcastReceiver {
        val receiver = object : BroadcastReceiver() { override fun onReceive(c: Context, i: Intent) = block(i) }
        ContextCompat.registerReceiver(context, receiver, IntentFilter().apply { actions.forEach(::addAction) }, ContextCompat.RECEIVER_EXPORTED)
        return receiver
    }

    companion object {
        private val SPP: UUID = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB")

        val PERMISSIONS = if (Build.VERSION.SDK_INT < 31) arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
            else arrayOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_SCAN)
    }
}
