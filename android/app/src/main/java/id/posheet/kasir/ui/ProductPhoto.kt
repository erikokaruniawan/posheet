package id.posheet.kasir.ui

import android.content.ActivityNotFoundException
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import id.posheet.kasir.PosViewModel
import id.posheet.kasir.data.AppState
import id.posheet.kasir.data.LOGO_ID
import id.posheet.kasir.data.PhotoChange
import id.posheet.kasir.data.PhotoStore
import id.posheet.kasir.data.Product
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Logo disimpan berlatar putih, jadi sisa bingkainya juga putih. */
@Composable
private fun frameColor(scale: ContentScale) =
    if (scale == ContentScale.Fit) Color.White else MaterialTheme.colorScheme.surfaceContainerHighest

/** Foto produk, atau huruf awal namanya bila foto tidak ada / belum dimuat. */
@Composable
fun ProductPhoto(
    p: Product, version: Long?, store: PhotoStore, modifier: Modifier = Modifier, scale: ContentScale = ContentScale.Crop,
) {
    val image by produceState<ImageBitmap?>(null, p.id, version) {
        value = version?.let { v -> withContext(Dispatchers.IO) { store.load(p.id, v)?.asImageBitmap() } }
    }
    Box(modifier.background(frameColor(scale)), Alignment.Center) {
        val shown = image
        if (shown != null) Image(shown, null, Modifier.fillMaxSize(), contentScale = scale)
        else Text(p.name.take(1).uppercase(), style = MaterialTheme.typography.headlineMedium,
            color = if (scale == ContentScale.Fit) Color.DarkGray else MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Foto di formulir produk: pratinjau, kamera, galeri, dan hapus. */
@Composable
fun PhotoPicker(
    vm: PosViewModel, product: Product, version: Long?, change: PhotoChange,
    scale: ContentScale = ContentScale.Crop, onChange: (PhotoChange) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken ->
        if (taken) scope.launch { vm.draftPhoto(vm.photoStore.cameraUri())?.let { onChange(PhotoChange.New(it)) } }
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) scope.launch { vm.draftPhoto(uri)?.let { onChange(PhotoChange.New(it)) } }
    }
    val hasPhoto = change is PhotoChange.New || (change == PhotoChange.None && product.hasImage)

    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        val frame = Modifier.size(112.dp).clip(MaterialTheme.shapes.medium)
        if (change is PhotoChange.New) DraftPhoto(change.draft, scale, frame)
        else ProductPhoto(product, version.takeIf { hasPhoto }, vm.photoStore, frame, scale)
        Column {
            TextButton({
                try { camera.launch(vm.photoStore.cameraUri()) } catch (_: ActivityNotFoundException) { vm.noCamera() }
            }) { Text("Ambil foto") }
            TextButton({ gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                Text("Pilih dari galeri")
            }
            if (hasPhoto) TextButton({ onChange(if (product.hasImage) PhotoChange.Remove else PhotoChange.None) }) {
                Text("Hapus foto", color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@Composable
private fun DraftPhoto(path: String, scale: ContentScale, modifier: Modifier) {
    val image by produceState<ImageBitmap?>(null, path) {
        value = withContext(Dispatchers.IO) { BitmapFactory.decodeFile(path)?.asImageBitmap() }
    }
    Box(modifier.background(frameColor(scale))) {
        image?.let { Image(it, "Foto baru", Modifier.fillMaxSize(), contentScale = scale) }
    }
}

/** Logo toko; tidak menampilkan apa pun bila belum dipasang atau belum terunduh. */
@Composable
fun StoreLogo(state: AppState, store: PhotoStore, modifier: Modifier = Modifier) {
    val version = state.photos[LOGO_ID] ?: return
    ProductPhoto(Product(LOGO_ID, state.data.settings.name), version, store, modifier, ContentScale.Fit)
}
