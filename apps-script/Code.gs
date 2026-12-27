/**
 * POSHEET - backend kasir di atas Google Spreadsheet.
 *
 * Pasang lewat Extensions > Apps Script pada spreadsheet Anda, lalu ikuti README.md.
 * Aplikasi Android memanggil satu endpoint: POST {token, since, ops:[...]}.
 */

var VERSI = 9; // tampil saat URL /exec dibuka di browser; naikkan setiap kode berubah

var SHEET = {
  PRODUK: 'Produk',
  TRANSAKSI: 'Transaksi',
  DETAIL: 'DetailTransaksi',
  PENGATURAN: 'Pengaturan',
  LOG: 'LogSync'
};

// Urutan kolom adalah kontrak: jangan diubah tanpa mengubah indeks P/T di bawah.
var HEADER = {};
HEADER[SHEET.PRODUK] = ['ID', 'Nama', 'SKU', 'Kategori', 'Harga', 'Modal', 'Stok', 'Aktif', 'Diubah', 'Gambar'];
HEADER[SHEET.TRANSAKSI] = ['ID', 'Tanggal', 'Kasir', 'Subtotal', 'Diskon', 'Pajak', 'Total', 'Metode',
  'Dibayar', 'Kembalian', 'Laba Kotor', 'Catatan', 'Status', 'UpdatedAt', 'Data'];
HEADER[SHEET.DETAIL] = ['TransaksiID', 'Tanggal', 'ProdukID', 'Nama', 'Harga', 'Modal', 'Qty', 'Jumlah', 'Status'];
HEADER[SHEET.PENGATURAN] = ['Kunci', 'Nilai'];
HEADER[SHEET.LOG] = ['OpID', 'Waktu', 'Jenis'];

var P = { ID: 0, NAMA: 1, SKU: 2, KATEGORI: 3, HARGA: 4, MODAL: 5, STOK: 6, AKTIF: 7, DIUBAH: 8, GAMBAR: 9 };
var T = { ID: 0, STATUS: 12, UPDATED: 13, DATA: 14 };

// Kolom teks (nomor kolom mulai 1) supaya SKU/barcode "0899..." tidak kehilangan angka nol.
var KOLOM_TEKS = {};
KOLOM_TEKS[SHEET.PRODUK] = [1, 2, 3, 4, 8];
KOLOM_TEKS[SHEET.TRANSAKSI] = [1, 3, 8, 12, 13, 15];
KOLOM_TEKS[SHEET.DETAIL] = [1, 3, 4, 9];
KOLOM_TEKS[SHEET.PENGATURAN] = [1, 2];
KOLOM_TEKS[SHEET.LOG] = [1, 3];

var PENGATURAN = [
  ['Nama Toko', 'name', 'Toko Saya'],
  ['Alamat', 'address', ''],
  ['Telepon', 'phone', ''],
  ['Catatan Struk', 'footer', 'Terima kasih atas kunjungan Anda'],
  ['Pajak (%)', 'taxPercent', '0'],
  ['PIN Admin', 'kioskPin', ''], // 4-8 angka, untuk mode Admin dan keluar dari mode kiosk di semua HP
  ['PIN Kasir', 'cashierPin', ''] // 4-8 angka, untuk masuk mode Kasir; kosong = tanpa PIN
];

// Logo disimpan sebagai gambar di dalam sel Nilai; di jalur foto ia memakai ID khusus ini.
var KUNCI_LOGO = 'Logo';
var ID_LOGO = '@logo';

var STATUS_LUNAS = 'LUNAS';
var STATUS_BATAL = 'BATAL';
var HARI_TARIK_AWAL = 60; // perangkat baru menerima transaksi sekian hari terakhir
var MAKS_LOG = 5000;
var MAKS_SISI_FOTO = 300; // piksel, untuk foto kiriman HP (sama dengan UPLOAD_SIDE di aplikasi)
var MAKS_FOTO = 8 * 1024 * 1024; // byte, per foto dan per jawaban

// ---------------------------------------------------------------- Menu & setup

function onOpen() {
  SpreadsheetApp.getUi().createMenu('POSHEET')
    .addItem('1. Siapkan spreadsheet', 'siapkan')
    .addItem('Tampilkan token', 'tampilkanToken')
    .addItem('Ganti token', 'gantiToken')
    .addToUi();
}

function siapkan() {
  siapkanSheet_();
  tampilkanToken();
}

function tampilkanToken() {
  SpreadsheetApp.getUi().alert('Token POSHEET',
    'Masukkan token ini di menu Atur pada aplikasi:\n\n' + token_() +
    '\n\nJangan bagikan ke orang yang tidak berkepentingan.', SpreadsheetApp.getUi().ButtonSet.OK);
}

function gantiToken() {
  var ui = SpreadsheetApp.getUi();
  var jawab = ui.alert('Ganti token?', 'Semua HP kasir harus memasukkan token baru.', ui.ButtonSet.YES_NO);
  if (jawab !== ui.Button.YES) return;
  PropertiesService.getScriptProperties().deleteProperty('TOKEN');
  tampilkanToken();
}

function token_() {
  var props = PropertiesService.getScriptProperties();
  var token = props.getProperty('TOKEN');
  if (!token) {
    token = Utilities.getUuid().replace(/-/g, '').slice(0, 20).toUpperCase();
    props.setProperty('TOKEN', token);
  }
  return token;
}

/** Membuat sheet yang belum ada. Sheet yang sudah ada tidak disentuh. */
function siapkanSheet_() {
  var ss = SpreadsheetApp.getActiveSpreadsheet();
  if (!ss.getSheetByName(SHEET.PRODUK)) {
    // Agar "15.000" yang diketik manual terbaca lima belas ribu, bukan 15.
    try { ss.setSpreadsheetLocale('in_ID'); } catch (e) { ss.setSpreadsheetLocale('id_ID'); }
  }

  Object.keys(HEADER).forEach(function (nama) {
    if (ss.getSheetByName(nama)) { sheet_(nama); return; }
    var sh = ss.insertSheet(nama);
    var header = HEADER[nama];
    KOLOM_TEKS[nama].forEach(function (k) {
      sh.getRange(1, k, sh.getMaxRows(), 1).setNumberFormat('@');
    });
    sh.getRange(1, 1, 1, header.length).setValues([header]).setFontWeight('bold');
    sh.setFrozenRows(1);
    if (nama === SHEET.PRODUK) {
      sh.getRange(2, P.HARGA + 1, sh.getMaxRows() - 1, 3).setNumberFormat('#,##0');
      sh.getRange(2, P.DIUBAH + 1, sh.getMaxRows() - 1, 1).setNumberFormat('dd/mm/yyyy hh:mm');
      sh.getRange(2, P.AKTIF + 1, sh.getMaxRows() - 1, 1).setDataValidation(
        SpreadsheetApp.newDataValidation().requireValueInList(['YA', 'TIDAK'], true).build());
    }
    if (nama === SHEET.TRANSAKSI) {
      sh.getRange(2, 2, sh.getMaxRows() - 1, 1).setNumberFormat('dd/mm/yyyy hh:mm');
      sh.getRange(2, 4, sh.getMaxRows() - 1, 4).setNumberFormat('#,##0');
      sh.getRange(2, 9, sh.getMaxRows() - 1, 3).setNumberFormat('#,##0');
      sh.hideColumns(T.UPDATED + 1, 2);
    }
    if (nama === SHEET.DETAIL) {
      sh.getRange(2, 2, sh.getMaxRows() - 1, 1).setNumberFormat('dd/mm/yyyy hh:mm');
      sh.getRange(2, 5, sh.getMaxRows() - 1, 4).setNumberFormat('#,##0');
    }
    if (nama === SHEET.LOG) sh.hideSheet();
  });
  // Juga melengkapi sheet lama yang belum punya baris pengaturan baru.
  var pengaturan = sheet_(SHEET.PENGATURAN);
  var kunci = kunciPengaturan_(pengaturan);
  var kurang = PENGATURAN.filter(function (p) { return kunci.indexOf(p[0]) < 0; });
  if (kurang.length) tambah_(pengaturan, kurang.map(function (p) { return [p[0], p[2]]; }));
  selLogo_();
}

// ---------------------------------------------------------------- HTTP

/** Untuk cek cepat lewat browser: tidak membocorkan data apa pun. */
function doGet() {
  return json_({ ok: true, app: 'POSHEET', versi: VERSI, pesan: 'Backend aktif. Pakai URL ini di aplikasi.' });
}

function doPost(e) {
  try {
    var body = JSON.parse(e.postData.contents);
    var benar = PropertiesService.getScriptProperties().getProperty('TOKEN');
    if (!benar) return json_({ ok: false, error: 'Spreadsheet belum disiapkan. Jalankan menu POSHEET > Siapkan spreadsheet.' });
    if (String(body.token || '') !== benar) return json_({ ok: false, error: 'Token salah.' });

    if (body.action === 'images') return json_(ambilFoto_(body.ids || []));

    var lock = LockService.getScriptLock();
    if (!lock.tryLock(25000)) return json_({ ok: false, error: 'Server sedang sibuk, coba lagi.' });
    try {
      var hasil = body.action === 'purge' ? hapusLama_(body) : sync_(body);
      SpreadsheetApp.flush();
      return json_(hasil);
    } finally {
      lock.releaseLock();
    }
  } catch (err) {
    return json_({ ok: false, error: String((err && err.message) || err) });
  }
}

function json_(obj) {
  return ContentService.createTextOutput(JSON.stringify(obj)).setMimeType(ContentService.MimeType.JSON);
}

// ---------------------------------------------------------------- Sinkronisasi

/** Kesalahan isi data: operasi ditolak permanen, bukan untuk dicoba ulang otomatis. */
function Tolak_(pesan) { this.tolak = true; this.message = pesan; }

/**
 * Menerapkan operasi dari HP lalu mengembalikan keadaan terbaru.
 * Aman diulang: opId yang sudah tercatat di LogSync tidak diterapkan dua kali,
 * jadi HP boleh mengirim ulang bila jawaban server hilang di jalan.
 */
function sync_(body) {
  var now = Date.now();
  var ctx = { now: now, produk: bacaProduk_(), trxBaris: null };
  var ops = body.ops || [];
  var results = [];

  if (ops.length) {
    var shLog = sheet_(SHEET.LOG);
    var sudah = {};
    kolom_(shLog, 1).forEach(function (id) { sudah[id] = true; });
    var logBaru = [];
    try {
      ops.forEach(function (op) {
        if (!sudah[op.opId]) {
          try {
            terapkan_(ctx, op);
          } catch (err) {
            if (!err || !err.tolak) throw err;
            results.push({ opId: op.opId, ok: false, error: err.message });
            return;
          }
          sudah[op.opId] = true;
          logBaru.push([String(op.opId), new Date(now), String(op.type)]);
        }
        results.push({ opId: op.opId, ok: true });
      });
    } finally {
      // Tetap dicatat walau operasi berikutnya gagal, supaya yang sudah masuk tidak dobel.
      tambah_(shLog, logBaru);
    }
    var lebih = shLog.getLastRow() - 1 - MAKS_LOG;
    if (lebih > 500) shLog.deleteRows(2, lebih);
  }

  return {
    ok: true,
    versi: VERSI,
    serverTime: now,
    results: results,
    products: ctx.produk.rows.map(produkKeJson_),
    settings: bacaPengaturan_(),
    sales: bacaTransaksiBaru_(Number(body.since) || 0, now)
  };
}

function terapkan_(ctx, op) {
  var d = op.data || {};
  switch (op.type) {
    case 'sale': return simpanTransaksi_(ctx, d);
    case 'void': return batalkan_(ctx, d);
    case 'product': return simpanProduk_(ctx, d);
    case 'delete': return hapusProduk_(ctx, d);
    case 'photo': return simpanFoto_(ctx, d);
    case 'settings': return simpanPengaturan_(d);
    default: throw new Tolak_('Jenis operasi tidak dikenal: ' + op.type);
  }
}

function simpanTransaksi_(ctx, s) {
  if (!s.id || !Array.isArray(s.items) || !s.items.length || !isFinite(s.total)) {
    throw new Tolak_('Data transaksi tidak lengkap');
  }
  var baris = barisTransaksi_(ctx);
  if (baris[s.id]) return;

  var tgl = new Date(Number(s.time));
  var laba = -angka_(s.discount);
  var detail = s.items.map(function (i) {
    laba += (angka_(i.price) - angka_(i.cost)) * angka_(i.qty);
    return [teks_(s.id), tgl, teks_(i.productId), teks_(i.name), angka_(i.price), angka_(i.cost), angka_(i.qty),
      angka_(i.price) * angka_(i.qty), STATUS_LUNAS];
  });
  var data = JSON.stringify(s);
  if (data.length > 49000) throw new Tolak_('Item transaksi terlalu banyak');

  // Baris induk ditulis lebih dulu: bila terputus di tengah, omzet tidak akan tercatat dua kali.
  baris[s.id] = tambah_(sheet_(SHEET.TRANSAKSI), [[
    teks_(s.id), tgl, teks_(s.cashier), angka_(s.subtotal), angka_(s.discount), angka_(s.tax), angka_(s.total),
    teks_(s.method), angka_(s.paid), angka_(s.change), laba, teks_(s.note), STATUS_LUNAS, ctx.now, data
  ]]);
  tambah_(sheet_(SHEET.DETAIL), detail);
  s.items.forEach(function (i) { ubahStok_(ctx, i.productId, -angka_(i.qty)); });
}

function batalkan_(ctx, d) {
  var baris = barisTransaksi_(ctx)[d.id];
  if (!baris) throw new Tolak_('Transaksi ' + d.id + ' tidak ada di spreadsheet');
  var sh = sheet_(SHEET.TRANSAKSI);
  var row = sh.getRange(baris, 1, 1, HEADER[SHEET.TRANSAKSI].length).getValues()[0];
  if (row[T.STATUS] === STATUS_BATAL) return;

  sh.getRange(baris, T.STATUS + 1, 1, 2).setValues([[STATUS_BATAL, ctx.now]]);
  JSON.parse(row[T.DATA]).items.forEach(function (i) { ubahStok_(ctx, i.productId, angka_(i.qty)); });

  var shD = sheet_(SHEET.DETAIL);
  kolom_(shD, 1).forEach(function (id, i) {
    if (id === String(d.id)) shD.getRange(i + 2, 9).setValue(STATUS_BATAL);
  });
}

function simpanProduk_(ctx, d) {
  if (!d.id || !teks_(d.name)) throw new Tolak_('Nama produk kosong');
  var idx = ctx.produk.byId[d.id];
  var baru = idx === undefined;
  var lama = baru ? null : ctx.produk.rows[idx];
  var stokLama = baru || lama[P.STOK] === '' ? 0 : angka_(lama[P.STOK]);
  var row = [
    String(d.id), teks_(d.name), teks_(d.sku), teks_(d.category), angka_(d.price), angka_(d.cost),
    // HP mengirim selisih, bukan angka akhir, supaya penjualan dari HP lain tidak tertimpa.
    d.track ? stokLama + angka_(d.stockDelta) : '',
    d.active === false ? 'TIDAK' : 'YA', new Date(ctx.now)
  ]; // tanpa kolom Gambar: foto di sheet tidak boleh ikut tertulis ulang
  if (baru) {
    var no = tambah_(ctx.produk.sheet, [row]);
    ctx.produk.byId[d.id] = ctx.produk.rows.push(row) - 1;
    ctx.produk.baris.push(no);
  } else {
    ctx.produk.sheet.getRange(ctx.produk.baris[idx], 1, 1, row.length).setValues([row]);
    ctx.produk.rows[idx] = row.concat([lama[P.GAMBAR]]);
  }
}

/** Menghapus baris produk beserta fotonya. Riwayat transaksi menyimpan nama dan harganya sendiri. */
function hapusProduk_(ctx, d) {
  var p = ctx.produk;
  var idx = p.byId[d.id];
  if (idx === undefined) return; // sudah dihapus dari HP lain atau dari sheet
  var baris = p.baris[idx];
  p.sheet.deleteRow(baris);
  p.rows.splice(idx, 1);
  p.baris.splice(idx, 1);
  p.baris = p.baris.map(function (b) { return b > baris ? b - 1 : b; });
  p.byId = {};
  p.rows.forEach(function (row, i) { p.byId[row[P.ID]] = i; });
}

/** Memasang foto kiriman HP (JPEG base64, sudah diperkecil) ke dalam sel Gambar, atau mengosongkannya. */
function simpanFoto_(ctx, d) {
  if (d.id === ID_LOGO) { isiGambar_(selLogo_().clearFormat(), d); return; } // sel Nilai berformat teks
  var idx = ctx.produk.byId[d.id];
  if (idx === undefined) throw new Tolak_('Produk untuk foto ini tidak ada di spreadsheet');
  ctx.produk.rows[idx][P.GAMBAR] = isiGambar_(ctx.produk.sheet.getRange(ctx.produk.baris[idx], P.GAMBAR + 1), d);
}

/** Mengisi atau mengosongkan gambar di satu sel; mengembalikan nilai sel yang baru. */
function isiGambar_(sel, d) {
  if (d.remove) {
    sel.clearContent();
    return '';
  }
  if (!/^[A-Za-z0-9+\/=]+$/.test(d.data || '')) throw new Tolak_('Isi foto rusak');
  // Apps Script tidak bisa mengecilkan gambar; pengecilan dilakukan di HP dan di sini dipastikan.
  var ukuran = ukuranJpeg_(Utilities.base64Decode(d.data));
  if (!ukuran) throw new Tolak_('Isi foto rusak');
  if (Math.max(ukuran.lebar, ukuran.tinggi) > MAKS_SISI_FOTO) {
    throw new Tolak_('Foto ' + ukuran.lebar + 'x' + ukuran.tinggi + ' melebihi ' + MAKS_SISI_FOTO + 'x' + MAKS_SISI_FOTO +
      ' piksel. Perbarui aplikasi di HP ini.');
  }
  var nilai;
  try {
    sel.setValue(SpreadsheetApp.newCellImage().setSourceUrl('data:image/jpeg;base64,' + d.data).build());
    SpreadsheetApp.flush();
    nilai = sel.getValue();
  } catch (err) {
    throw new Tolak_('Google menolak foto: ' + ((err && err.message) || err));
  }
  if (!adaFoto_(nilai)) throw new Tolak_('Foto tidak berhasil masuk ke sel');
  var sh = sel.getSheet();
  if (sh.getRowHeight(sel.getRow()) < 80) sh.setRowHeight(sel.getRow(), 80);
  return nilai;
}

/** Membaca lebar dan tinggi dari kepala berkas JPEG; null bila bukan JPEG. */
function ukuranJpeg_(bytes) {
  function b(i) { return bytes[i] & 255; } // byte di Apps Script bertanda (-128..127)
  if (b(0) !== 0xFF || b(1) !== 0xD8) return null;
  for (var i = 2; i + 8 < bytes.length;) {
    if (b(i) !== 0xFF) return null;
    var tanda = b(i + 1);
    if (tanda === 0xFF) { i++; continue; }
    // SOF0..SOF15 memuat ukuran, kecuali C4 (tabel Huffman), C8, dan CC.
    if (tanda >= 0xC0 && tanda <= 0xCF && tanda !== 0xC4 && tanda !== 0xC8 && tanda !== 0xCC) {
      return { tinggi: b(i + 5) * 256 + b(i + 6), lebar: b(i + 7) * 256 + b(i + 8) };
    }
    i += 2 + b(i + 2) * 256 + b(i + 3);
  }
  return null;
}

/** Sel Nilai pada baris Logo di sheet Pengaturan; barisnya dibuat bila belum ada. */
function selLogo_() {
  var sh = sheet_(SHEET.PENGATURAN);
  var i = kolom_(sh, 1).map(function (k) { return k.trim(); }).indexOf(KUNCI_LOGO);
  var baris = i >= 0 ? i + 2 : tambah_(sh, [[KUNCI_LOGO, '']]);
  return sh.getRange(baris, 2);
}

/**
 * Menghapus transaksi (beserta detailnya) sebelum tanggal tertentu.
 * Tanpa body.before: hanya menghitung. Dengan body.before: menghapus persis yang tadi dihitung.
 */
function hapusLama_(body) {
  var batas;
  if (body.before) {
    batas = Number(body.before);
  } else {
    var tgl = new Date();
    tgl.setFullYear(tgl.getFullYear() - Math.floor(Number(body.years)));
    tgl.setHours(0, 0, 0, 0);
    batas = tgl.getTime();
  }
  // Pengaman: data yang belum setahun tidak pernah bisa dihapus lewat jalur ini.
  if (!(batas > 0) || batas > Date.now() - 364 * 86400000) throw new Error('Batas waktu penghapusan minimal 1 tahun.');
  var sh = sheet_(SHEET.TRANSAKSI);
  var baris = barisSebelum_(sh, batas);
  if (body.before) {
    var shD = sheet_(SHEET.DETAIL);
    hapusBaris_(shD, barisSebelum_(shD, batas));
    hapusBaris_(sh, baris);
  }
  return { ok: true, versi: VERSI, results: [], before: batas, count: baris.length };
}

/** Nomor baris yang Tanggal-nya (kolom 2) sebelum batas. Tanggal yang tidak terbaca dibiarkan. */
function barisSebelum_(sh, batas) {
  var n = sh.getLastRow() - 1;
  var out = [];
  if (n > 0) sh.getRange(2, 2, n, 1).getValues().forEach(function (r, i) {
    if (Object.prototype.toString.call(r[0]) === '[object Date]' && r[0].getTime() < batas) out.push(i + 2);
  });
  return out;
}

/** Menghapus dari bawah per kelompok berurutan, agar cepat dan nomor baris di atasnya tidak bergeser. */
function hapusBaris_(sh, baris) {
  // Google menolak bila semua baris di bawah judul terhapus.
  if (baris.length >= sh.getMaxRows() - 1) sh.insertRowsAfter(sh.getMaxRows(), 100);
  for (var akhir = baris.length - 1; akhir >= 0;) {
    var awal = akhir;
    while (awal > 0 && baris[awal - 1] === baris[awal] - 1) awal--;
    sh.deleteRows(baris[awal], akhir - awal + 1);
    akhir = awal - 1;
  }
}

function ubahStok_(ctx, id, selisih) {
  var idx = ctx.produk.byId[id];
  if (idx === undefined) return;
  var row = ctx.produk.rows[idx];
  if (row[P.STOK] === '') return; // stok kosong = tidak dilacak
  row[P.STOK] = angka_(row[P.STOK]) + selisih;
  ctx.produk.sheet.getRange(ctx.produk.baris[idx], P.STOK + 1).setValue(row[P.STOK]);
}

/** Isi kolom Kunci. Baris "PIN Kiosk" dari versi lama diganti namanya menjadi "PIN Admin"; nilainya tetap. */
function kunciPengaturan_(sh) {
  var kunci = kolom_(sh, 1).map(function (k) { return k.trim(); });
  var lama = kunci.indexOf('PIN Kiosk');
  if (lama >= 0 && kunci.indexOf('PIN Admin') < 0) {
    sh.getRange(lama + 2, 1).setValue('PIN Admin');
    kunci[lama] = 'PIN Admin';
  }
  return kunci;
}

function simpanPengaturan_(d) {
  var sh = sheet_(SHEET.PENGATURAN);
  var kunci = kunciPengaturan_(sh);
  PENGATURAN.forEach(function (p) {
    if (d[p[1]] === undefined) return;
    var i = kunci.indexOf(p[0]);
    var nilai = teks_(d[p[1]]);
    if (i >= 0) sh.getRange(i + 2, 2).setValue(nilai);
    else tambah_(sh, [[p[0], nilai]]);
  });
}

// ---------------------------------------------------------------- Membaca sheet

/** Produk yang diketik manual tanpa ID diberi ID otomatis di sini. */
function bacaProduk_() {
  var sh = sheet_(SHEET.PRODUK);
  var out = { sheet: sh, rows: [], baris: [], byId: {} };
  var n = sh.getLastRow() - 1;
  if (n < 1) return out;
  sh.getRange(2, 1, n, HEADER[SHEET.PRODUK].length).getValues().forEach(function (row, i) {
    if (String(row[P.NAMA]).trim() === '') return;
    row[P.ID] = String(row[P.ID]).trim();
    // ID kosong atau kembar (akibat salin-tempel baris) diganti baru.
    if (!row[P.ID] || out.byId[row[P.ID]] !== undefined) {
      row[P.ID] = Utilities.getUuid();
      sh.getRange(i + 2, 1).setValue(row[P.ID]);
    }
    out.byId[row[P.ID]] = out.rows.push(row) - 1;
    out.baris.push(i + 2);
  });
  return out;
}

function produkKeJson_(row) {
  return {
    id: row[P.ID],
    name: String(row[P.NAMA]).trim(),
    sku: String(row[P.SKU]).trim(),
    category: String(row[P.KATEGORI]).trim(),
    price: angka_(row[P.HARGA]),
    cost: angka_(row[P.MODAL]),
    stock: row[P.STOK] === '' ? null : angka_(row[P.STOK]),
    active: String(row[P.AKTIF]).trim().toUpperCase() !== 'TIDAK',
    image: adaFoto_(row[P.GAMBAR])
  };
}

function adaFoto_(v) {
  return !!v && v.valueType === SpreadsheetApp.ValueType.IMAGE;
}

/**
 * Mengirim isi foto (base64) untuk produk yang diminta. URL dari getContentUrl() cepat kedaluwarsa
 * dan membawa akses akun pemilik, jadi diunduh di sini dan tidak pernah dikirim ke HP.
 * Bila jawaban sudah besar, sisanya tidak disertakan dan diminta lagi oleh HP.
 */
function ambilFoto_(ids) {
  var sh = sheet_(SHEET.PRODUK);
  var n = sh.getLastRow() - 1;
  var diminta = {};
  ids.slice(0, 10).forEach(function (id) { diminta[id] = true; });
  var daftar = [];
  if (n > 0) {
    kolom_(sh, 1).forEach(function (id, i) {
      if (!diminta[id.trim()]) return;
      delete diminta[id.trim()];
      var v = sh.getRange(i + 2, P.GAMBAR + 1).getValue();
      if (adaFoto_(v)) daftar.push({ id: id.trim(), url: v.getContentUrl() });
    });
  }
  if (diminta[ID_LOGO]) {
    var logo = selLogo_().getValue();
    if (adaFoto_(logo)) daftar.push({ id: ID_LOGO, url: logo.getContentUrl() });
  }
  var images = [], total = 0;
  for (var i = 0; i < daftar.length; i++) {
    var res = UrlFetchApp.fetch(daftar[i].url, { muteHttpExceptions: true });
    if (res.getResponseCode() !== 200) {
      images.push({ id: daftar[i].id, error: 'Google menjawab kode ' + res.getResponseCode() });
      continue;
    }
    var bytes = res.getBlob().getBytes();
    if (bytes.length > MAKS_FOTO) {
      images.push({ id: daftar[i].id, error: 'Foto lebih dari 8 MB' });
      continue;
    }
    if (total && total + bytes.length > MAKS_FOTO) break;
    total += bytes.length;
    images.push({ id: daftar[i].id, data: Utilities.base64Encode(bytes) });
  }
  return { ok: true, results: [], images: images };
}

function bacaPengaturan_() {
  var sh = sheet_(SHEET.PENGATURAN);
  kunciPengaturan_(sh);
  var isi = {};
  var n = sh.getLastRow() - 1;
  if (n > 0) sh.getRange(2, 1, n, 2).getValues().forEach(function (r) { isi[String(r[0]).trim()] = r[1]; });
  var out = {};
  PENGATURAN.forEach(function (p) { out[p[1]] = isi[p[0]] === undefined ? p[2] : String(isi[p[0]]).trim(); });
  out.logo = adaFoto_(isi[KUNCI_LOGO]);
  out.taxPercent = Math.min(100, Math.max(0, parseFloat(out.taxPercent.replace(',', '.')) || 0));
  return out;
}

function bacaTransaksiBaru_(since, now) {
  var sh = sheet_(SHEET.TRANSAKSI);
  var batas = since || now - HARI_TARIK_AWAL * 86400000;
  var n = sh.getLastRow() - 1;
  if (n < 1) return [];
  // Baca satu kolom dulu agar tetap cepat ketika riwayat sudah puluhan ribu baris.
  var awal = -1, akhir = -1;
  sh.getRange(2, T.UPDATED + 1, n, 1).getValues().forEach(function (r, i) {
    if (Number(r[0]) >= batas) { if (awal < 0) awal = i; akhir = i; }
  });
  if (awal < 0) return [];
  var out = [];
  sh.getRange(awal + 2, 1, akhir - awal + 1, HEADER[SHEET.TRANSAKSI].length).getValues().forEach(function (row) {
    if (Number(row[T.UPDATED]) < batas || !row[T.DATA]) return;
    var s = JSON.parse(row[T.DATA]);
    s.void = String(row[T.STATUS]).trim().toUpperCase() === STATUS_BATAL;
    out.push(s);
  });
  return out;
}

function barisTransaksi_(ctx) {
  if (!ctx.trxBaris) {
    ctx.trxBaris = {};
    kolom_(sheet_(SHEET.TRANSAKSI), 1).forEach(function (id, i) { ctx.trxBaris[id] = i + 2; });
  }
  return ctx.trxBaris;
}

// ---------------------------------------------------------------- Pembantu

function sheet_(nama) {
  var sh = SpreadsheetApp.getActiveSpreadsheet().getSheetByName(nama);
  if (!sh) throw new Error('Sheet "' + nama + '" tidak ada. Jalankan menu POSHEET > Siapkan spreadsheet.');
  var h = HEADER[nama];
  var ada = sh.getRange(1, 1, 1, h.length).getValues()[0];
  // Sheet dari versi sebelum ada foto: tambahkan judul kolomnya.
  if (nama === SHEET.PRODUK && ada[P.GAMBAR] === '') {
    sh.getRange(1, P.GAMBAR + 1).setValue('Gambar').setFontWeight('bold');
    ada[P.GAMBAR] = 'Gambar';
  }
  for (var i = 0; i < h.length; i++) {
    if (String(ada[i]).trim() !== h[i]) {
      throw new Error('Judul kolom ' + (i + 1) + ' di sheet "' + nama + '" harus "' + h[i] + '".');
    }
  }
  return sh;
}

function kolom_(sh, k) {
  var n = sh.getLastRow() - 1;
  return n < 1 ? [] : sh.getRange(2, k, n, 1).getValues().map(function (r) { return String(r[0]); });
}

/** Menambah baris di akhir sheet; mengembalikan nomor baris pertama. */
function tambah_(sh, rows) {
  var mulai = sh.getLastRow() + 1;
  if (!rows.length) return mulai;
  var kurang = mulai + rows.length - 1 - sh.getMaxRows();
  if (kurang > 0) sh.insertRowsAfter(sh.getMaxRows(), kurang + 200);
  sh.getRange(mulai, 1, rows.length, rows[0].length).setValues(rows);
  return mulai;
}

/** Awalan "=" dan "+" dibuang agar teks dari HP tidak pernah menjadi rumus; nomor telepon +62 dibiarkan. */
function teks_(v) {
  var s = v === null || v === undefined ? '' : String(v).trim();
  return /^\+[\d\s-]+$/.test(s) ? s : s.replace(/^[\s=+]+/, '');
}

/** Rupiah/qty bulat. Teks seperti "Rp 15.000" juga diterima. */
function angka_(v) {
  if (typeof v === 'number') return isFinite(v) ? Math.round(v) : 0;
  return parseInt(String(v === null || v === undefined ? '' : v).replace(/[^0-9-]/g, ''), 10) || 0;
}
