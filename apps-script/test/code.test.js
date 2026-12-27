// Jalankan: node --test apps-script/test/code.test.js
const test = require('node:test'), assert = require('node:assert/strict');
const { load } = require('./fake-google');

const produk = (id, extra = {}) => ({ id, name: 'Kopi', sku: '0899', category: 'Minuman', price: 10000, cost: 6000,
  track: true, stockDelta: 10, active: true, ...extra });
const jual = (id, qty = 2) => ({ id, time: Date.now(), cashier: 'Ani', subtotal: 10000 * qty, discount: 1000, tax: 0,
  total: 10000 * qty - 1000, method: 'Tunai', paid: 50000, change: 31000, note: '',
  items: [{ productId: 'p1', name: 'Kopi', price: 10000, cost: 6000, qty }] });
const op = (opId, type, data) => ({ opId, type, data });
// Kepala JPEG minimal: SOI, APP0, lalu SOF0 berisi tinggi dan lebar.
const jpeg = (w, h) => Buffer.from([0xFF, 0xD8, 0xFF, 0xE0, 0, 4, 1, 1, 0xFF, 0xC0, 0, 17, 8, h >> 8, h & 255, w >> 8, w & 255, 3, 0, 0]).toString('base64');
const siap = () => {
  const s = load();
  s.sync = (ops = [], since = 0) => s.post({ token: s.token, since, ops });
  s.sync([op('a', 'product', produk('p1'))]);
  return s;
};

test('token salah ditolak dan tidak menulis apa pun', () => {
  const s = load();
  const r = s.post({ token: 'x', ops: [op('a', 'product', produk('p1'))] });
  assert.equal(r.ok, false);
  assert.equal(s.rows('Produk').length, 0);
});

test('penjualan mencatat transaksi, detail, laba, dan mengurangi stok', () => {
  const s = siap();
  const r = s.sync([op('b', 'sale', jual('t1'))]);
  assert.deepEqual(r.results, [{ opId: 'b', ok: true }]);
  assert.equal(r.products[0].stock, 8);
  assert.equal(r.products[0].sku, '0899');
  assert.equal(r.sales[0].id, 't1');
  assert.equal(r.sales[0].void, false);
  assert.equal(s.rows('Transaksi')[0][10], 7000);
  assert.equal(s.rows('DetailTransaksi').length, 1);
});

test('kiriman ulang tidak menggandakan transaksi maupun stok', () => {
  const s = siap();
  s.sync([op('b', 'sale', jual('t1'))]);
  s.sync([op('b', 'sale', jual('t1'))]);
  s.sync([op('lain', 'sale', jual('t1'))]); // ID transaksi sama walau catatan log hilang
  const r = s.sync([op('a', 'product', produk('p1'))]);
  assert.equal(r.products[0].stock, 8);
  assert.equal(s.rows('Transaksi').length, 1);
});

test('pembatalan mengembalikan stok sekali saja dan menandai detail', () => {
  const s = siap();
  s.sync([op('b', 'sale', jual('t1'))]);
  s.sync([op('c', 'void', { id: 't1' })]);
  const r = s.sync([op('d', 'void', { id: 't1' })]);
  assert.equal(r.products[0].stock, 10);
  assert.equal(r.sales[0].void, true);
  assert.equal(s.rows('DetailTransaksi')[0][8], 'BATAL');
});

test('operasi yang ditolak tidak menghalangi operasi berikutnya', () => {
  const r = siap().sync([op('x', 'void', { id: 'tidak-ada' }), op('y', 'sale', jual('t1'))]);
  assert.deepEqual(r.results.map(x => x.ok), [false, true]);
});

test('ubah stok memakai selisih; stok nonaktif dikosongkan', () => {
  const s = siap();
  s.sync([op('b', 'sale', jual('t1'))]);
  assert.equal(s.sync([op('c', 'product', produk('p1', { stockDelta: 5 }))]).products[0].stock, 13);
  assert.equal(s.sync([op('d', 'product', produk('p1', { track: false }))]).products[0].stock, null);
  assert.equal(s.sync([op('e', 'sale', jual('t2'))]).products[0].stock, null);
});

test('baris manual tanpa ID, ID kembar, dan harga teks', () => {
  const s = siap();
  s.sheets.Produk.cells[3] = ['', 'Teh', '', '', 'Rp 5.000', '', '', '', '']; // baris 3 sengaja kosong
  s.sheets.Produk.cells[4] = ['p1', 'Susu', '', '', 7000, '', 3, 'TIDAK', ''];
  const p = s.sync().products;
  assert.equal(p.length, 3);
  assert.equal(p[1].price, 5000);
  assert.equal(p[1].stock, null);
  assert.equal(p[2].active, false);
  assert.equal(new Set(p.map(x => x.id)).size, 3);
  assert.equal(s.sync().products[1].id, p[1].id);
  const r = s.sync([op('z', 'product', produk(p[2].id, { name: 'Susu Sapi', stockDelta: 1 }))]);
  assert.equal(s.sheets.Produk.cells[4][1], 'Susu Sapi');
  assert.equal(r.products[2].stock, 4);
});

test('teks tidak pernah menjadi rumus', () => {
  const s = siap();
  s.sync([op('b', 'product', produk('p2', { name: '=IMPORTXML("http://x")' }))]);
  assert.equal(s.rows('Produk')[1][1][0], 'I');
});

test('tarik bertahap hanya mengirim transaksi yang berubah', async () => {
  const s = siap();
  s.sync([op('b', 'sale', jual('t1'))]);
  await new Promise(r => setTimeout(r, 5));
  const t = Date.now();
  assert.deepEqual(s.sync([op('c', 'sale', jual('t2'))], t).sales.map(x => x.id), ['t2']);
});

test('pengaturan toko tersimpan dan pajak dibaca sebagai angka', () => {
  const s = siap();
  const r = s.sync([op('b', 'settings', { name: 'Warung Bu Tini', phone: '+62 812-3456', taxPercent: '11%' })]);
  assert.equal(r.settings.name, 'Warung Bu Tini');
  assert.equal(r.settings.taxPercent, 11);
  assert.equal(r.settings.phone, '+62 812-3456');
  assert.match(r.settings.footer, /Terima kasih/);
});

test('sheet meluas sendiri melewati 1000 baris', () => {
  const s = siap();
  s.sync(Array.from({ length: 1100 }, (_, i) => op('s' + i, 'sale', jual('t' + i, 1))));
  assert.equal(s.rows('Transaksi').length, 1100);
});

test('judul kolom yang diubah menghasilkan pesan jelas', () => {
  const s = siap();
  s.sheets.Produk.cells[0][1] = 'Barang';
  assert.match(s.sync().error, /harus "Nama"/);
});

test('foto dalam sel dikirim sebagai isi, tanpa membocorkan URL', () => {
  const s = siap();
  s.web['https://rahasia/1'] = Buffer.from('fotokopi');
  s.sheets.Produk.cells[1][9] = new s.CellImage('https://rahasia/1');
  const r = s.sync();
  assert.equal(r.products[0].image, true);
  const f = s.post({ token: s.token, action: 'images', ids: ['p1', 'tidak-ada'] });
  assert.deepEqual(f.images, [{ id: 'p1', data: Buffer.from('fotokopi').toString('base64') }]);
  assert.doesNotMatch(JSON.stringify([r, f]), /rahasia/);
  assert.equal(s.post({ token: 'x', action: 'images', ids: ['p1'] }).ok, false);
});

test('mengubah produk dan stok tidak menghapus fotonya', () => {
  const s = siap();
  const foto = s.sheets.Produk.cells[1][9] = new s.CellImage('u');
  const r = s.sync([op('b', 'product', produk('p1', { name: 'Kopi Baru' })), op('c', 'sale', jual('t1'))]);
  assert.equal(r.products[0].image, true);
  assert.equal(s.sheets.Produk.cells[1][9], foto);
});

test('foto gagal diunduh dilaporkan per produk; jawaban besar dipecah', () => {
  const s = siap();
  s.sync([op('b', 'product', produk('p2')), op('c', 'product', produk('p3'))]);
  s.web.besar = Buffer.alloc(5 * 1024 * 1024);
  [['p1', 'hilang'], ['p2', 'besar'], ['p3', 'besar']].forEach(([, u], i) => { s.sheets.Produk.cells[i + 1][9] = new s.CellImage(u); });
  const f = s.post({ token: s.token, action: 'images', ids: ['p1', 'p2', 'p3'] }).images;
  assert.deepEqual(f.map(x => x.id), ['p1', 'p2']);
  assert.match(f[0].error, /403/);
});

test('sheet lama tanpa kolom Gambar ditambahi otomatis', () => {
  const s = siap();
  s.sheets.Produk.cells.forEach(r => { r.length = 9; });
  assert.equal(s.sync().products[0].image, false);
  assert.equal(s.sheets.Produk.cells[0][9], 'Gambar');
});

test('foto dari HP masuk ke sel, bisa diganti dan dihapus', () => {
  const s = siap();
  const data = jpeg(300, 200);
  const ambil = () => s.post({ token: s.token, action: 'images', ids: ['p9'] }).images;
  const r = s.sync([op('b', 'product', produk('p9')), op('c', 'photo', { id: 'p9', data })]);
  assert.deepEqual(r.results.map(x => x.ok), [true, true]);
  assert.equal(r.products[1].image, true);
  assert.equal(ambil()[0].data, data);
  assert.equal(s.sync([op('d', 'photo', { id: 'p9', remove: true })]).products[1].image, false);
  assert.deepEqual(ambil(), []);
});

test('foto rusak atau tanpa produk ditolak tanpa mengganggu yang lain', () => {
  const r = siap().sync([op('b', 'photo', { id: 'x', data: jpeg(9, 9) }), op('c', 'photo', { id: 'p1', data: '",evil' }),
    op('d', 'photo', { id: 'p1' }), op('e', 'sale', jual('t1'))]);
  assert.deepEqual(r.results.map(x => x.ok), [false, false, false, true]);
});

test('hapus produk: baris lain tetap tepat, riwayat dan pembatalan tetap jalan', () => {
  const s = siap();
  s.sync([op('b', 'product', produk('p2', { name: 'Teh' })), op('c', 'product', produk('p3', { name: 'Susu' })), op('d', 'sale', jual('t1'))]);
  const r = s.sync([op('e', 'delete', { id: 'p1' }), op('f', 'product', produk('p3', { name: 'Susu', stockDelta: 5 })),
    op('g', 'void', { id: 't1' }), op('h', 'delete', { id: 'p1' }), op('i', 'product', produk('p4', { name: 'Roti' }))]);
  assert.ok(r.results.every(x => x.ok));
  assert.deepEqual(r.products.map(x => [x.name, x.stock]), [['Teh', 10], ['Susu', 15], ['Roti', 10]]);
  assert.deepEqual(s.sync().products, r.products); // isi sheet sama dengan yang dilaporkan
  assert.equal(s.rows('Transaksi').length, 1);
});

test('logo toko tersimpan di sheet Pengaturan dan bisa diambil lagi', () => {
  const s = siap();
  const data = jpeg(200, 300);
  assert.equal(s.sync().settings.logo, false);
  const r = s.sync([op('b', 'photo', { id: '@logo', data }), op('c', 'settings', { name: 'Warung', address: 'Jl. Mawar 1' })]);
  assert.ok(r.results.every(x => x.ok));
  assert.deepEqual([r.settings.logo, r.settings.name, r.settings.address], [true, 'Warung', 'Jl. Mawar 1']);
  assert.equal(s.rows('Pengaturan').filter(x => x[0] === 'Logo').length, 1);
  assert.equal(s.post({ token: s.token, action: 'images', ids: ['@logo'] }).images[0].data, data);
  assert.equal(s.sync([op('d', 'photo', { id: '@logo', remove: true })]).settings.logo, false);
});

test('baris Logo dibuat di sheet Pengaturan lama', () => {
  const s = siap();
  s.sheets.Pengaturan.cells = s.sheets.Pengaturan.cells.filter(r => r[0] !== 'Logo');
  assert.equal(s.sync().settings.logo, false);
  assert.equal(s.sync([op('b', 'photo', { id: '@logo', data: jpeg(9, 9) })]).settings.logo, true);
});

test('hapus transaksi lama: hitung dulu, lalu hapus tepat yang lewat batas', () => {
  const s = siap();
  const th = 365.25 * 86400000, saat = (id, umur) => ({ ...jual(id), time: Date.now() - umur * th });
  s.sync([['a1', 3], ['a2', 2.5], ['baru1', .5], ['a3', 2.1], ['baru2', 1.9]].map(([id, u]) => op('o' + id, 'sale', saat(id, u))));
  const hapus = b => s.post({ token: s.token, action: 'purge', ...b });
  const cek = hapus({ years: 2 });
  assert.equal(cek.count, 3);
  assert.equal(s.rows('Transaksi').length, 5); // baru menghitung
  assert.equal(hapus({ before: cek.before }).count, 3);
  assert.deepEqual(s.rows('Transaksi').map(r => r[0]), ['baru1', 'baru2']);
  assert.deepEqual(s.rows('DetailTransaksi').map(r => r[0]), ['baru1', 'baru2']);
  assert.equal(hapus({ years: 2 }).count, 0);
});

test('hapus transaksi lama menolak batas di bawah setahun dan token salah', () => {
  const s = siap();
  s.sync([op('b', 'sale', jual('t1'))]);
  for (const b of [{ before: Date.now() }, { years: 0 }, { years: -1 }, { years: 'x' }, {}])
    assert.equal(s.post({ token: s.token, action: 'purge', ...b }).ok, false);
  assert.equal(s.post({ token: 'x', action: 'purge', years: 1 }).ok, false);
  assert.equal(s.rows('Transaksi').length, 1);
});

test('hapus transaksi lama saat semua baris sheet terpakai', () => {
  const s = siap();
  s.sync(Array.from({ length: 3 }, (_, i) => op('s' + i, 'sale', { ...jual('t' + i), time: 1e12 })));
  s.sheets.Transaksi.max = 4; s.sheets.DetailTransaksi.max = 4;
  const { before } = s.post({ token: s.token, action: 'purge', years: 1 });
  assert.equal(s.post({ token: s.token, action: 'purge', before }).ok, true);
  assert.equal(s.rows('Transaksi').length, 0);
});

test('foto dan logo di atas 300x300 atau bukan JPEG ditolak', () => {
  const s = siap();
  const r = s.sync([op('a1', 'photo', { id: 'p1', data: jpeg(301, 100) }), op('a2', 'photo', { id: 'p1', data: jpeg(100, 800) }),
    op('a3', 'photo', { id: '@logo', data: jpeg(800, 800) }), op('a4', 'photo', { id: 'p1', data: 'AAAA' }),
    op('a5', 'photo', { id: 'p1', data: jpeg(300, 300) })]);
  assert.deepEqual(r.results.map(x => x.ok), [false, false, false, false, true]);
  assert.match(r.results[0].error, /301x100 melebihi 300x300/);
  assert.equal(r.settings.logo, false);
});

test('PIN kiosk tersimpan sebagai teks di sheet Pengaturan tanpa mengubah pengaturan lain', () => {
  const s = siap();
  s.sync([op('x', 'settings', { name: 'Warung' })]);
  const r = s.sync([op('b', 'settings', { kioskPin: '0123' })]);
  assert.deepEqual([r.settings.kioskPin, r.settings.name], ['0123', 'Warung']);
  assert.deepEqual(s.rows('Pengaturan').filter(x => x[0] === 'PIN Admin').map(x => x[1]), ['0123']);
  // Aplikasi versi lama tidak mengirim PIN, jadi tidak boleh menghapusnya.
  assert.equal(s.sync([op('c', 'settings', { name: 'Toko' })]).settings.kioskPin, '0123');
});

test('Siapkan menambah baris PIN Admin ke sheet lama', () => {
  const s = siap();
  s.sync([op('x', 'settings', { name: 'Warung' })]);
  s.sheets.Pengaturan.cells = s.sheets.Pengaturan.cells.filter(r => r[0] !== 'PIN Admin');
  assert.equal(s.sync().settings.kioskPin, '');
  s.g.siapkanSheet_(); s.g.siapkanSheet_();
  assert.equal(s.rows('Pengaturan').filter(x => x[0] === 'PIN Admin').length, 1);
  assert.equal(s.sync().settings.name, 'Warung');
});

test('PIN Kasir dibaca dari sheet dan barisnya ditambahkan ke sheet lama', () => {
  const s = siap();
  s.sync([op('x', 'settings', { name: 'Warung' })]);
  s.sheets.Pengaturan.cells = s.sheets.Pengaturan.cells.filter(r => r[0] !== 'PIN Kasir');
  assert.equal(s.sync().settings.cashierPin, '');
  s.g.siapkanSheet_();
  s.sheets.Pengaturan.cells.find(r => r[0] === 'PIN Kasir')[1] = '0077';
  assert.equal(s.sync([op('y', 'settings', { name: 'Toko' })]).settings.cashierPin, '0077');
});

test('baris PIN Kiosk lama menjadi PIN Admin tanpa kehilangan nilainya', () => {
  const s = siap();
  s.sync([op('x', 'settings', { kioskPin: '0123' })]);
  s.sheets.Pengaturan.cells.find(r => r[0] === 'PIN Admin')[0] = 'PIN Kiosk';
  assert.equal(s.sync().settings.kioskPin, '0123');
  s.g.siapkanSheet_();
  assert.deepEqual(s.rows('Pengaturan').filter(x => /^PIN (Admin|Kiosk)$/.test(x[0])).map(x => [x[0], x[1]]), [['PIN Admin', '0123']]);
});
