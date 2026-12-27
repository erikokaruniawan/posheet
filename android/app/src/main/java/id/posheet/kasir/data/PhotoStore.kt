package id.posheet.kasir.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.util.LruCache
import androidx.core.content.FileProvider
import java.io.File
import java.io.IOException
import java.util.UUID

/** Foto produk di penyimpanan aplikasi, diperkecil supaya ringan dan tetap tampil saat offline. */
class PhotoStore(private val context: Context) {
    private val dir = File(context.filesDir, "photos").apply { mkdirs() }
    private val uploads = File(context.filesDir, "uploads").apply { mkdirs() }
    private val memory = object : LruCache<String, Bitmap>(24 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.byteCount
    }

    // ID bisa diketik bebas di spreadsheet, jadi tidak dipakai langsung sebagai nama berkas.
    private fun file(id: String) = File(dir, UUID.nameUUIDFromBytes(id.toByteArray()).toString() + ".jpg")

    /** ID produk -> waktu foto disimpan. */
    fun versions(ids: List<String>): Map<String, Long> =
        ids.mapNotNull { id -> file(id).lastModified().takeIf { it > 0 }?.let { id to it } }.toMap()

    fun load(id: String, version: Long): Bitmap? {
        val key = "$version/$id"
        return memory[key] ?: BitmapFactory.decodeFile(file(id).path)?.also { memory.put(key, it) }
    }

    fun save(id: String, bytes: ByteArray) = write(decode(bytes, MAX_SIDE), file(id))

    // ---------------------------------------------- foto dari kamera / galeri

    fun cameraUri(): Uri {
        val target = File(context.cacheDir, "camera/foto.jpg").apply { parentFile?.mkdirs() }
        return FileProvider.getUriForFile(context, context.packageName + ".files", target)
    }

    /** Memperkecil foto pilihan pengguna menjadi berkas sementara; dipakai bila formulir disimpan. */
    fun draft(uri: Uri): String {
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IOException("foto tidak bisa dibuka")
        context.cacheDir.listFiles { f -> f.name.startsWith("draft-") }?.forEach { it.delete() }
        val out = File(context.cacheDir, "draft-${UUID.randomUUID()}.jpg")
        write(decode(bytes, UPLOAD_SIDE), out)
        return out.path
    }

    /** Menjadikan draf sebagai foto produk di HP dan menyiapkannya untuk dikirim; hasilnya kunci berkas kirim. */
    fun commit(id: String, draft: String): String {
        val bytes = File(draft).readBytes()
        val key = UUID.randomUUID().toString()
        File(uploads, key).writeBytes(bytes)
        save(id, bytes)
        return key
    }

    fun upload(key: String): ByteArray? {
        val f = File(uploads, key).takeIf { it.exists() } ?: return null
        // Foto yang mengantre dari versi aplikasi sebelumnya masih berukuran besar.
        val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(f.path, size)
        if (maxOf(size.outWidth, size.outHeight) > UPLOAD_SIDE) write(decode(f.readBytes(), UPLOAD_SIDE), f)
        return f.readBytes()
    }

    fun keepUploads(keys: Set<String>) {
        uploads.listFiles()?.filter { it.name !in keys }?.forEach { it.delete() }
    }

    private fun decode(bytes: ByteArray, maxSide: Int): Bitmap {
        val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, size)
        val options = BitmapFactory.Options().apply {
            inSampleSize = 1
            while (maxOf(size.outWidth, size.outHeight) / inSampleSize > 2 * maxSide) inSampleSize *= 2
        }
        val source = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
            ?: throw SyncException("format gambar tidak didukung")
        val scale = minOf(1f, maxSide.toFloat() / maxOf(source.width, source.height))
        val scaled = Bitmap.createScaledBitmap(
            source, (source.width * scale).toInt().coerceAtLeast(1), (source.height * scale).toInt().coerceAtLeast(1), true
        )
        // JPEG tidak mengenal transparansi; tanpa latar putih area kosong menjadi hitam.
        val flat = Bitmap.createBitmap(scaled.width, scaled.height, Bitmap.Config.ARGB_8888)
        Canvas(flat).apply { drawColor(Color.WHITE); drawBitmap(scaled, 0f, 0f, null) }
        val degrees = rotation(bytes)
        return if (degrees == 0f) flat
        else Bitmap.createBitmap(flat, 0, 0, flat.width, flat.height, Matrix().apply { postRotate(degrees) }, true)
    }

    /** Kamera HP sering menyimpan foto miring dan hanya menandai arahnya di EXIF. */
    private fun rotation(bytes: ByteArray): Float = try {
        when (ExifInterface(bytes.inputStream()).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }
    } catch (_: IOException) { 0f }

    private fun write(image: Bitmap, target: File) {
        val temp = File(target.path + ".tmp")
        temp.outputStream().use { image.compress(Bitmap.CompressFormat.JPEG, 80, it) }
        if (!temp.renameTo(target)) throw SyncException("penyimpanan HP penuh")
    }

    fun keepOnly(ids: List<String>) {
        val keep = ids.map { file(it).name }.toSet()
        dir.listFiles()?.filter { it.name !in keep }?.forEach { it.delete() }
    }

    private companion object {
        const val MAX_SIDE = 480
        /** Sisi terpanjang foto yang dikirim; harus sama dengan MAKS_SISI_FOTO di Code.gs. */
        const val UPLOAD_SIDE = 300
    }
}
