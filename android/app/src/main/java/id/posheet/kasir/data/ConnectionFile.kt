package id.posheet.kasir.data

import org.json.JSONException
import org.json.JSONObject
import java.security.GeneralSecurityException
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Berkas .psht: URL Web app dan token, terenkripsi AES-256-GCM.
 * Isi: "PSHT" | versi (2) | iv (12) | data terenkripsi. Kepala berkas ikut diperiksa keasliannya.
 *
 * Kuncinya tertanam di aplikasi, jadi tidak perlu kata sandi. Akibatnya siapa pun yang punya berkas ini dan
 * aplikasi POSHEET bisa terhubung; enkripsi hanya mencegah isinya terbaca langsung atau diubah.
 * Jangan ganti KEY: berkas yang sudah beredar tidak akan bisa dibuka lagi.
 */
object ConnectionFile {
    const val MAX_BYTES = 16 * 1024
    private val MAGIC = "PSHT".toByteArray()
    private const val VERSION: Byte = 2
    private const val IV = 12
    private val KEY = MessageDigest.getInstance("SHA-256").digest("id.posheet.kasir/psht/2/9f1c6d0b7e42a835".toByteArray())

    fun encrypt(url: String, token: String): ByteArray {
        val header = MAGIC + VERSION + ByteArray(IV).also(SecureRandom()::nextBytes)
        return header + cipher(Cipher.ENCRYPT_MODE, header)
            .doFinal(JSONObject().put("url", url).put("token", token).toString().toByteArray())
    }

    /** Pasangan URL dan token. */
    fun decrypt(file: ByteArray): Pair<String, String> {
        val size = MAGIC.size + 1 + IV
        if (file.size <= size || file.size > MAX_BYTES || !file.copyOf(MAGIC.size).contentEquals(MAGIC))
            throw SyncException("Ini bukan file koneksi POSHEET (.psht)")
        when {
            file[MAGIC.size] < VERSION -> throw SyncException("File ini dari versi lama yang memakai kata sandi. Simpan ulang filenya dari HP admin.")
            file[MAGIC.size] > VERSION -> throw SyncException("File ini dibuat oleh versi POSHEET yang lebih baru. Perbarui aplikasinya.")
        }
        try {
            val json = JSONObject(String(cipher(Cipher.DECRYPT_MODE, file.copyOf(size)).doFinal(file, size, file.size - size)))
            return json.getString("url") to json.getString("token")
        } catch (_: GeneralSecurityException) {
            throw SyncException("File koneksi rusak. Simpan ulang dari HP admin.")
        } catch (_: JSONException) {
            throw SyncException("Isi file tidak lengkap")
        }
    }

    private fun cipher(mode: Int, header: ByteArray): Cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
        init(mode, SecretKeySpec(KEY, "AES"), GCMParameterSpec(128, header, MAGIC.size + 1, IV))
        updateAAD(header)
    }
}
