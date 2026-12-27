package id.posheet.kasir.print

import java.io.ByteArrayOutputStream
import java.text.Normalizer

/** Lebar kertas thermal: jumlah huruf per baris (font A) dan titik cetak pada kepala printer 203 dpi. */
enum class Paper(val mm: Int, val columns: Int, val dots: Int) {
    MM58(58, 32, 384), MM80(80, 48, 576);
    companion object { fun of(mm: Int?) = entries.firstOrNull { it.mm == mm } ?: MM58 }
}

/** Gambar hitam-putih, 1 bit per titik, baris digenapkan ke byte. */
class Raster(val width: Int, val height: Int, val bits: ByteArray) { val stride get() = (width + 7) / 8 }

/** Perintah ESC/POS, bahasa yang dipakai hampir semua printer thermal. */
object EscPos {
    private const val ESC = 0x1B
    private const val GS = 0x1D

    fun receipt(text: String, paper: Paper, logo: Raster? = null): ByteArray = ByteArrayOutputStream().apply {
        cmd(ESC, '@'.code)
        if (logo != null) {
            cmd(ESC, 'a'.code, 1)
            cmd(GS, 'v'.code, '0'.code, 0, logo.stride and 255, logo.stride shr 8, logo.height and 255, logo.height shr 8)
            write(logo.bits)
            cmd('\n'.code, ESC, 'a'.code, 0)
        }
        text.lines().forEach { line ->
            val total = line.startsWith("TOTAL ")
            if (total) cmd(ESC, 'E'.code, 1)
            write((ascii(line) + "\n").toByteArray(Charsets.US_ASCII))
            if (total) cmd(ESC, 'E'.code, 0)
        }
        cmd(ESC, 'd'.code, 4) // maju melewati pisau/gerigi sobekan
        if (paper == Paper.MM80) cmd(GS, 'V'.code, 'B'.code, 0) // printer 58 mm umumnya tanpa pemotong
    }.toByteArray()

    private fun ByteArrayOutputStream.cmd(vararg b: Int) = b.forEach { write(it) }

    /** Printer murah hanya mengenal ASCII; panjang teks dijaga tetap sama supaya kolom tidak bergeser. */
    fun ascii(s: String): String = buildString {
        s.forEach { c ->
            append(when (c) {
                in ' '..'~' -> c
                '\u2013', '\u2014', '\u2212' -> '-'
                '\u2018', '\u2019' -> '\''
                '\u201C', '\u201D' -> '"'
                '\u00B7', '\u2022' -> '*'
                '\u00D7' -> 'x'
                '\u00A0', '\t' -> ' '
                else -> Normalizer.normalize(c.toString(), Normalizer.Form.NFD)[0].takeIf { it in ' '..'~' } ?: '?'
            })
        }
    }

    /** Mengubah piksel ARGB menjadi titik hitam-putih (Floyd-Steinberg) agar logo berwarna tetap terbaca. */
    fun raster(argb: IntArray, width: Int, height: Int): Raster {
        val gray = FloatArray(argb.size) {
            val p = argb[it]
            0.299f * (p shr 16 and 255) + 0.587f * (p shr 8 and 255) + 0.114f * (p and 255)
        }
        val stride = (width + 7) / 8
        val bits = ByteArray(stride * height)
        for (y in 0 until height) for (x in 0 until width) {
            val i = y * width + x
            val black = gray[i] < 128
            if (black) bits[y * stride + x / 8] = (bits[y * stride + x / 8].toInt() or (0x80 shr (x % 8))).toByte()
            val error = gray[i] - if (black) 0f else 255f
            if (x + 1 < width) gray[i + 1] += error * 7 / 16
            if (y + 1 < height) {
                if (x > 0) gray[i + width - 1] += error * 3 / 16
                gray[i + width] += error * 5 / 16
                if (x + 1 < width) gray[i + width + 1] += error / 16
            }
        }
        return Raster(width, height, bits)
    }
}
