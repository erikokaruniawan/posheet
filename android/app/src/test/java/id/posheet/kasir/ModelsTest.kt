package id.posheet.kasir

import id.posheet.kasir.data.*
import id.posheet.kasir.print.*
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class ModelsTest {
    private val wib = ZoneId.of("Asia/Jakarta")
    private val items = listOf(
        SaleItem("a", "Kopi Susu", 12_000, 6_000, 2),
        SaleItem("b", "Nasi Goreng Spesial Telur Dadar", 18_000, 10_000, 1),
    )

    private fun sale(day: LocalDate, hour: Int, void: Boolean = false) = Sale(
        "x$day$hour", day.atTime(hour, 0).atZone(wib).toInstant().toEpochMilli(), "Ani", items,
        computeTotals(items, Discount(), 0.0), "Tunai", 50_000, void = void,
    )

    @Test fun `berkas psht terenkripsi, bisa dibuka lagi, dan menolak isi yang diubah`() {
        val url = "https://script.google.com/x/exec"
        val file = ConnectionFile.encrypt(url, "TOKENRAHASIA")
        assertEquals(url to "TOKENRAHASIA", ConnectionFile.decrypt(file))
        val teks = String(file, Charsets.ISO_8859_1)
        assertTrue(!teks.contains("TOKENRAHASIA") && !teks.contains("script.google"))
        assertTrue(!file.contentEquals(ConnectionFile.encrypt(url, "TOKENRAHASIA")))
        fun pesan(f: ByteArray) = try { ConnectionFile.decrypt(f); "" } catch (e: SyncException) { e.message!! }
        for (i in listOf(6, 20, file.size - 1)) assertTrue(pesan(file.clone().also { it[i] = (it[i].toInt() xor 1).toByte() }).contains("rusak"))
        assertTrue(pesan(file.clone().also { it[4] = 1 }).contains("kata sandi"))
        assertTrue(pesan("bukan file kami, hanya teks biasa yang panjang".toByteArray()).contains("bukan file"))
    }

    @Test fun `PIN Kasir yang salah format atau sama dengan PIN admin ditolak`() {
        val s = StoreSettings(kioskPin = "1234")
        assertEquals(null, s.cashierPinProblem)
        assertEquals(null, s.copy(cashierPin = "0077").cashierPinProblem)
        assertTrue(s.copy(cashierPin = "12").cashierPinProblem!!.contains("4–8"))
        assertTrue(s.copy(cashierPin = "1234").cashierPinProblem!!.contains("sama"))
        assertEquals("0077", s.copy(cashierPin = "0077").toJson().toSettings().cashierPin)
    }

    @Test fun `diskon dihitung sebelum pajak`() {
        val t = computeTotals(items, Discount(10, percent = true), 11.0)
        assertEquals(42_000, t.subtotal)
        assertEquals(4_200, t.discount)
        assertEquals(4_158, t.tax)
        assertEquals(41_958, t.total)
    }

    @Test fun `diskon tidak pernah melebihi subtotal`() {
        assertEquals(0, computeTotals(items, Discount(99_000), 11.0).total)
        assertEquals(0, computeTotals(items, Discount(150, percent = true), 0.0).total)
    }

    @Test fun `saran uang tunai`() {
        assertEquals(listOf(42_000L, 45_000L, 50_000L, 60_000L, 100_000L), cashSuggestions(42_000))
        assertEquals(listOf(100_000L), cashSuggestions(100_000))
    }

    @Test fun `transaksi utuh setelah bolak-balik JSON`() {
        val s = sale(LocalDate.of(2026, 1, 1), 9, void = true)
        assertEquals(s, JSONObject(s.toJson().toString()).toSale())
        val p = Product("1", "Teh", stock = null)
        assertEquals(p, JSONObject(p.toJson().toString()).toProduct())
    }

    @Test fun `laporan mengabaikan pembatalan dan memakai tanggal lokal`() {
        val d = LocalDate.of(2026, 1, 2)
        val r = buildReport(listOf(sale(d, 0), sale(d, 23), sale(d, 12, void = true), sale(d.minusDays(1), 23)), d, d, wib)
        assertEquals(2, r.count)
        assertEquals(84_000, r.revenue)
        assertEquals(40_000, r.profit)
        assertEquals("Kopi Susu", r.topProducts.first().first)
        assertEquals(4, r.topProducts.first().second)
    }

    @Test fun `baris struk tidak melebihi lebar kertas`() {
        val s = receiptText(StoreSettings(name = "Warung Bu Tini"), sale(LocalDate.of(2026, 1, 1), 9))
        assertTrue(s, s.lines().all { it.length <= 32 })
        assertTrue(s, s.contains("Kembali" + " ".repeat(18) + "Rp8.000"))
    }

    @Test fun `struk pas di kertas 58 dan 80 mm walau teksnya panjang`() {
        val panjang = sale(LocalDate.of(2026, 1, 1), 9).copy(
            items = listOf(SaleItem("a", "Paket Nasi Ayam Geprek Sambal Matah Extra Pedas Level 5 + Es Teh", 18_000, 0, 2)),
            note = "Bungkus, sambal dipisah, sendok plastik dua")
        val toko = StoreSettings(name = "Warung Bu Tini", address = "Jl. Prof. Sudarto No. 13, Tembalang, Kota Semarang\nJawa Tengah")
        for (p in Paper.entries) {
            val s = receiptText(toko, panjang, p.columns)
            assertTrue(s, s.lines().all { it.length <= p.columns })
            assertTrue(s, s.lines().any { it.length == p.columns })
            assertTrue("kata tidak terpotong: $s", s.contains("Tembalang") && s.contains("Geprek"))
        }
    }

    @Test fun `data printer hanya ASCII dan hanya 80 mm yang memotong kertas`() {
        assertEquals("Cafe - \"Es\" 2x ?", EscPos.ascii("Caf\u00e9 \u2013 \u201cEs\u201d 2\u00d7 \u8336"))
        val potong = listOf<Byte>(0x1D, 0x56, 0x42, 0)
        assertEquals(potong, EscPos.receipt("a", Paper.MM80).takeLast(4))
        assertTrue(EscPos.receipt("a", Paper.MM58).toList().windowed(4).none { it == potong })
    }

    @Test fun `logo menjadi titik hitam putih dengan baris genap byte`() {
        val hitam = 0xFF000000.toInt(); val putih = -1
        val r = EscPos.raster(IntArray(20) { if (it % 10 == 0 || it % 10 == 9) hitam else putih }, 10, 2)
        assertEquals(listOf(0x80, 0x40, 0x80, 0x40), r.bits.map { it.toInt() and 255 })
        val b = EscPos.receipt("a", Paper.MM58, r).map { it.toInt() and 255 }
        assertEquals(listOf(0x1D, 0x76, 0x30, 0, 2, 0, 2, 0, 0x80, 0x40, 0x80, 0x40), b.subList(5, 17))
    }
}
