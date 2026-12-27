// Tiruan layanan Google secukupnya untuk menjalankan Code.gs yang asli di Node.
const fs = require('fs'), path = require('path'), vm = require('vm'), crypto = require('crypto');

class Range {
  constructor(sh, r, c, nr = 1, nc = 1) {
    if (r < 1 || c < 1 || nr < 1 || nc < 1 || r + nr - 1 > sh.max) throw new Error('Range di luar batas sheet');
    Object.assign(this, { sh, r, c, nr, nc });
  }
  getValues() {
    return Array.from({ length: this.nr }, (_, i) => Array.from({ length: this.nc }, (_, j) =>
      this.sh.cells[this.r + i - 1]?.[this.c + j - 1] ?? ''));
  }
  setValues(v) {
    if (v.length !== this.nr || v.some(x => x.length !== this.nc)) throw new Error('Ukuran data tidak cocok');
    v.forEach((row, i) => row.forEach((x, j) => { (this.sh.cells[this.r + i - 1] ??= [])[this.c + j - 1] = x; }));
    return this;
  }
  getSheet() { return this.sh; } getRow() { return this.r; }
  getValue() { return this.getValues()[0][0]; }
  setValue(v) { return this.setValues([[v]]); }
  clearFormat() { return this; }
  clearContent() { return this.setValue(''); }
  setNumberFormat() { return this; }
  setFontWeight() { return this; }
  setDataValidation() { return this; }
}
class Sheet {
  constructor() { this.cells = []; this.max = 1000; }
  getRange(...a) { return new Range(this, ...a); }
  getLastRow() {
    for (let i = this.cells.length; i > 0; i--) if (this.cells[i - 1]?.some(x => x !== '' && x != null)) return i;
    return 0;
  }
  getMaxRows() { return this.max; }
  insertRowsAfter(_, n) { this.max += n; }
  deleteRow(r) { this.deleteRows(r, 1); }
  deleteRows(r, n) { if (n >= this.max - 1) throw new Error('tidak bisa menghapus semua baris'); this.cells.splice(r - 1, n); this.max -= n; }
  getRowHeight() { return 21; } setRowHeight() {}
  setFrozenRows() {} hideColumns() {} hideSheet() {}
}

class CellImage { // foto di dalam sel; url dilayani lewat peta `web`
  constructor(url) { this.valueType = 'IMAGE'; this.url = url; }
  getContentUrl() { return this.url; }
}

function load() {
  const web = {};
  const isi = u => u.startsWith('data:') ? Buffer.from(u.split(',')[1], 'base64') : web[u];
  const pembuat = () => { let u; const b = { setSourceUrl: x => { u = x; return b; }, build: () => new CellImage(u) }; return b; };
  const sheets = {}, props = {};
  const ss = { getSheetByName: n => sheets[n] || null, insertSheet: n => (sheets[n] = new Sheet()), setSpreadsheetLocale() {} };
  const dv = { requireValueInList: () => dv, build: () => dv };
  const blob = b => ({ getBytes: () => [...b] });
  const g = vm.createContext({
    console,
    SpreadsheetApp: { getActiveSpreadsheet: () => ss, flush() {}, newDataValidation: () => dv, ValueType: { IMAGE: 'IMAGE' }, newCellImage: pembuat },
    UrlFetchApp: { fetch: u => ({ getResponseCode: () => isi(u) ? 200 : 403, getBlob: () => blob(isi(u)) }) },
    PropertiesService: { getScriptProperties: () => ({
      getProperty: k => props[k] ?? null, setProperty: (k, v) => { props[k] = v; }, deleteProperty: k => { delete props[k]; } }) },
    LockService: { getScriptLock: () => ({ tryLock: () => true, releaseLock() {} }) },
    Utilities: { getUuid: () => crypto.randomUUID(), base64Decode: t => [...new Int8Array(Buffer.from(t, 'base64'))], base64Encode: b => Buffer.from(b).toString('base64') },
    ContentService: { MimeType: { JSON: 'json' }, createTextOutput: t => ({ text: t, setMimeType() { return this; } }) },
  });
  vm.runInContext(fs.readFileSync(path.join(__dirname, '..', 'Code.gs'), 'utf8'), g);
  g.siapkanSheet_();
  const token = g.token_();
  const post = body => JSON.parse(g.doPost({ postData: { contents: JSON.stringify(body) } }).text);
  return { g, web, CellImage, sheets, token, post, rows: n => sheets[n].cells.slice(1).filter(Boolean) };
}
module.exports = { load };
