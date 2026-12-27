package id.posheet.kasir

import android.app.ActivityManager
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import id.posheet.kasir.ui.PosheetApp
import id.posheet.kasir.ui.PosheetTheme
import id.posheet.kasir.ui.ThemeColor
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val vm: PosViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                vm.state.filter { it.loaded }.map { it.config.kiosk }.distinctUntilChanged().collect(::applyKiosk)
            }
        }
        setContent {
            val state by vm.state.collectAsStateWithLifecycle()
            PosheetTheme(ThemeColor.of(state.config.theme)) { PosheetApp(vm) }
        }
    }

    /** Menyematkan aplikasi di layar (screen pinning) dan menjaga layar tetap menyala. */
    private fun applyKiosk(on: Boolean) {
        val pinned = getSystemService(ActivityManager::class.java).lockTaskModeState != ActivityManager.LOCK_TASK_MODE_NONE
        if (on) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        try {
            if (on && !pinned) startLockTask()
            if (!on && pinned) stopLockTask()
        } catch (_: RuntimeException) {
            // Sebagian HP mematikan fitur sematkan; menu tetap terkunci PIN.
        }
    }

    override fun onStart() {
        super.onStart()
        vm.sync()
    }
}
