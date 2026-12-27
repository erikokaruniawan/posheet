// Server uji lokal untuk emulator: node server.js  ->  http://10.0.2.2:8787/exec
// Meniru Google: POST dijawab 302, isi jawaban diambil lewat GET.
const http = require('http'), { load } = require('./fake-google');
const s = load();
s.g.PropertiesService.getScriptProperties().setProperty('TOKEN', 'UJI123');
s.token = 'UJI123';
const p = (name, category, price, cost, stock) => ({ opId: name, type: 'product',
  data: { id: name, name, sku: '', category, price, cost, track: stock != null, stockDelta: stock || 0, active: true } });
s.post({ token: s.token, ops: [p('Es Teh Manis', 'Minuman', 5000, 2000), p('Kopi Susu', 'Minuman', 12000, 6000, 20),
  p('Nasi Goreng Spesial', 'Makanan', 18000, 10000), p('Mie Ayam', 'Makanan', 15000, 8000, 3),
  p('Keripik Singkong', 'Camilan', 8000, 5000, 0)] });
[['LAMA-1', 3], ['LAMA-2', 2.5], ['LAMA-3', 1.2]].forEach(([id, th]) => s.post({ token: s.token, ops: [{ opId: id, type: 'sale', data: {
  id, time: Date.now() - th * 365.25 * 86400000, cashier: 'Ani', subtotal: 5000, discount: 0, tax: 0, total: 5000, method: 'Tunai', paid: 5000,
  change: 0, note: '', items: [{ productId: 'Es Teh Manis', name: 'Es Teh Manis', price: 5000, cost: 2000, qty: 1 }] } }] }));
// Foto contoh: PNG gradasi dibuat langsung, dipasang di sel dua produk.
const zlib = require('zlib');
function png(w, h, f) {
  const raw = Buffer.concat(Array.from({ length: h }, (_, y) => Buffer.from([0, ...Array.from({ length: w }, (_, x) => f(x / w, y / h)).flat()])));
  const chunk = (t, d) => { const b = Buffer.concat([Buffer.from(t), d]), n = Buffer.alloc(4), c = Buffer.alloc(4);
    n.writeUInt32BE(d.length); c.writeUInt32BE(zlib.crc32(b)); return Buffer.concat([n, b, c]); };
  const ihdr = Buffer.alloc(13); ihdr.writeUInt32BE(w, 0); ihdr.writeUInt32BE(h, 4); ihdr[8] = 8; ihdr[9] = 2;
  return Buffer.concat([Buffer.from([137, 80, 78, 71, 13, 10, 26, 10]), chunk('IHDR', ihdr), chunk('IDAT', zlib.deflateSync(raw)), chunk('IEND', Buffer.alloc(0))]);
}
const lingkaran = (a, b) => (x, y) => (Math.hypot(x - .5, y - .5) < .35 ? a : b);
[[1, 'teh', lingkaran([200, 110, 30], [250, 225, 180])], [2, 'kopi', lingkaran([95, 55, 30], [225, 205, 185])]].forEach(([i, u, f]) => {
  s.web[u] = png(1600, 1200, f); s.sheets.Produk.cells[i][9] = new s.CellImage(u); });
const jawaban = new Map(); let n = 0;
http.createServer((req, res) => {
  if (req.url === '/dump') { res.setHeader('content-type', 'application/json');
    return res.end(JSON.stringify(Object.fromEntries(Object.keys(s.sheets).map(k => [k, s.rows(k)])), null, 1)); }
  if (req.url.startsWith('/echo/')) return res.end(jawaban.get(req.url) || (res.statusCode = 404, ''));
  let b = ''; req.on('data', d => b += d).on('end', () => {
    const u = '/echo/' + (++n); jawaban.set(u, s.g.doPost({ postData: { contents: b } }).text);
    res.writeHead(302, { location: `http://${req.headers.host}${u}` }); res.end();
  });
}).listen(8787, '127.0.0.1', () => console.log('siap'));
