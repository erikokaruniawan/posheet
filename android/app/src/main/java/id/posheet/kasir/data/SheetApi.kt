package id.posheet.kasir.data

import id.posheet.kasir.BuildConfig
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Pesan yang aman ditampilkan langsung ke pengguna. */
class SyncException(message: String) : IOException(message)

object SheetApi {
    fun validateUrl(url: String): String? = when {
        BuildConfig.DEBUG && url.startsWith("http://10.0.2.2") -> null
        !url.startsWith("https://script.google.com/") -> "URL harus diawali https://script.google.com/"
        !url.endsWith("/exec") -> "URL harus berakhiran /exec (hasil Deploy sebagai Web app)"
        else -> null
    }

    fun post(url: String, body: JSONObject, readTimeoutMs: Int = 60_000): JSONObject {
        // Apps Script membalas POST dengan 302; jawabannya diambil lewat GET di alamat baru.
        var target = URL(url)
        var payload: ByteArray? = body.toString().toByteArray()
        repeat(6) {
            val c = target.openConnection() as HttpURLConnection
            try {
                c.instanceFollowRedirects = false
                c.connectTimeout = 15_000
                c.readTimeout = readTimeoutMs
                payload?.let { bytes ->
                    c.requestMethod = "POST"
                    c.doOutput = true
                    c.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    c.setFixedLengthStreamingMode(bytes.size)
                    c.outputStream.use { it.write(bytes) }
                }
                val code = c.responseCode
                if (code in 300..399) {
                    target = URL(target, c.getHeaderField("Location") ?: throw SyncException("Pengalihan server tidak valid"))
                    if (target.host == "accounts.google.com") throw SyncException(
                        "Google meminta login. Atur akses deployment ke \"Anyone / Siapa saja\"."
                    )
                    payload = null
                    return@repeat
                }
                if (code == 401 || code == 403) throw SyncException(
                    "Google menolak akses (kode $code). Di Apps Script: Deploy > Manage deployments > Edit, " +
                        "ubah Who has access menjadi \"Anyone / Siapa saja\"."
                )
                if (code == 404) throw SyncException("URL Web app tidak ditemukan. Periksa kembali URL-nya.")
                if (code !in 200..299) throw SyncException("Server menjawab kode $code")
                return parse(c.inputStream.bufferedReader().use { it.readText() })
            } finally {
                c.disconnect()
            }
        }
        throw SyncException("Terlalu banyak pengalihan dari server")
    }

    private fun parse(text: String): JSONObject {
        val json = try {
            JSONObject(text)
        } catch (_: JSONException) {
            throw SyncException("Jawaban server bukan data POSHEET. Periksa URL dan akses deployment.")
        }
        if (!json.optBoolean("ok")) throw SyncException(json.optString("error", "Kesalahan server"))
        if (!json.has("results")) throw SyncException("Versi Apps Script tidak cocok. Deploy ulang Code.gs.")
        return json
    }
}
