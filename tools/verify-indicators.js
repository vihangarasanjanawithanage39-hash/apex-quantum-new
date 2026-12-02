// Compares the app's indicators with independent reference implementations on synthetic data.
const E = require('./engine')();
let seed = 7; const rnd = () => (seed = (seed * 16807) % 2147483647) / 2147483647;
const candles = []; let p = 100;
for (let i = 0; i < 400; i++) { const o = p, c = o * (1 + (rnd() - 0.5) * 0.03); candles.push({ time: i * 3600, open: o, close: c, high: Math.max(o, c) * (1 + rnd() * 0.01), low: Math.min(o, c) * (1 - rnd() * 0.01), volume: 100 + rnd() * 50 }); p = c; }
const closes = candles.map(c => c.close);
const refEMA = (v, n) => { const k = 2 / (n + 1); let e = v.slice(0, n).reduce((a, b) => a + b) / n; const o = Array(n - 1).fill(null); o.push(e); for (let i = n; i < v.length; i++) { e = v[i] * k + e * (1 - k); o.push(e); } return o; };
const refRSI = (v, n) => { let g = 0, l = 0; for (let i = 1; i <= n; i++) { const d = v[i] - v[i - 1]; d > 0 ? g += d : l -= d; } g /= n; l /= n; const o = Array(n).fill(null); o.push(100 - 100 / (1 + g / (l || 1e-12)));
  for (let i = n + 1; i < v.length; i++) { const d = v[i] - v[i - 1]; g = (g * (n - 1) + Math.max(d, 0)) / n; l = (l * (n - 1) + Math.max(-d, 0)) / n; o.push(100 - 100 / (1 + g / (l || 1e-12))); } return o; };
const refATR = (c, n) => { const tr = c.map((x, i) => i ? Math.max(x.high - x.low, Math.abs(x.high - c[i - 1].close), Math.abs(x.low - c[i - 1].close)) : x.high - x.low); let a = tr.slice(1, n + 1).reduce((s, x) => s + x) / n; const o = Array(n).fill(null); o.push(a); for (let i = n + 1; i < c.length; i++) { a = (a * (n - 1) + tr[i]) / n; o.push(a); } return o; };
const cmp = (name, got, ref) => { let worst = 0, k = 0; for (let i = 300; i < ref.length; i++) { if (got[i] == null || ref[i] == null) continue; worst = Math.max(worst, Math.abs(got[i] - ref[i]) / Math.max(1e-9, Math.abs(ref[i]))); k++; }
  const ok = k > 50 && worst < 1e-3; console.log((ok ? 'PASS ' : 'FAIL ') + name.padEnd(8) + ' max rel diff ' + worst.toExponential(2) + ' (' + k + ' pts)'); return ok; };
const bb = E.calcBollinger(closes, 20, 2); const sma20 = refEMA(closes, 1); // placeholder to keep structure simple
const refMid = closes.map((_, i) => i < 19 ? null : closes.slice(i - 19, i + 1).reduce((a, b) => a + b) / 20);
const results = [cmp('EMA50', E.calcEMA(closes, 50), refEMA(closes, 50)), cmp('RSI14', E.calcRSI(closes, 14), refRSI(closes, 14)),
  cmp('ATR14', E.calcATR(candles, 14), refATR(candles, 14)), cmp('BB mid', bb.mid, refMid)];
// engine smoke test: must return finite levels, never throw
const htf = candles.filter((_, i) => i % 4 === 3).map(c => ({ ...c })); let bad = 0;
for (let i = 260; i < 400; i += 5) { const s = E.runConfluenceEngine(candles.slice(0, i), htf.slice(0, Math.floor(i / 4)), { buyPct: 50, sellPct: 50 }, { interval: '1h' });
  if (![s.entry, s.sl, s.tp1, s.tp2, s.tp3, s.confidence].every(Number.isFinite)) bad++; }
console.log((bad ? 'FAIL ' : 'PASS ') + 'engine smoke test (non-finite outputs: ' + bad + ')');
process.exit(results.every(Boolean) && !bad ? 0 : 1);
