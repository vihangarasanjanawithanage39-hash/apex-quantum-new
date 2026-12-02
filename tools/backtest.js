// Walk-forward backtest of the REAL 26-factor engine (kline-based factors only).
// Usage: node tools/backtest.js BTCUSDT,ETHUSDT 1h [--bars=1500] [--synthetic]
// CVD / Open-Interest / whale / order-book factors need live data and are NOT tested here.
const E = require('./engine')();
const [,, symArg = 'BTCUSDT', tf = '1h'] = process.argv;
const BARS = +((process.argv.find(a => a.startsWith('--bars=')) || '--bars=1500').split('=')[1]);
const SYN = process.argv.includes('--synthetic');
const FEE = 0.001, SLIP = 0.0005;            // round-trip fee 0.1% + 0.05% slippage per side
const MAXHOLD = 48;
async function klines(sym, itv, n) {
  const out = []; let end = Date.now();
  while (out.length < n) {
    const r = await fetch(`https://api.binance.com/api/v3/klines?symbol=${sym}&interval=${itv}&limit=1000&endTime=${end}`);
    if (!r.ok) throw new Error('HTTP ' + r.status + ' (Binance may be geo-blocked; try data-api.binance.vision)');
    const k = await r.json(); if (!k.length) break;
    out.unshift(...k.map(x => ({ time: Math.floor(x[0] / 1000), open: +x[1], high: +x[2], low: +x[3], close: +x[4], volume: +x[5] })));
    end = k[0][0] - 1;
  }
  return out.slice(-n);
}
function synthetic(n, step) { let s = 11, p = 100; const r = () => (s = (s * 16807) % 2147483647) / 2147483647, o = [];
  for (let i = 0; i < n; i++) { const a = p, c = a * (1 + (r() - 0.5) * 0.02); o.push({ time: i * step, open: a, close: c, high: Math.max(a, c) * (1 + r() * 0.005), low: Math.min(a, c) * (1 - r() * 0.005), volume: 100 }); p = c; } return o; }
const STEP = E.TF_MINUTES[tf] * 60;
async function run(sym) {
  const htfT = E.HTF_MAP[tf], macT = E.MACRO_TF_MAP[tf];
  const base = SYN ? synthetic(BARS, STEP) : await klines(sym, tf, BARS);
  const htf = SYN ? synthetic(Math.ceil(BARS / 4) + 60, STEP * 4) : await klines(sym, htfT, Math.ceil(BARS * STEP / (E.TF_MINUTES[htfT] * 60)) + 250);
  const mac = SYN || macT === htfT ? htf : await klines(sym, macT, Math.ceil(BARS * STEP / (E.TF_MINUTES[macT] * 60)) + 250);
  const upTo = (arr, t) => { let k = arr.length; while (k && arr[k - 1].time > t) k--; return arr.slice(Math.max(0, k - 210), k); };
  const trades = []; let i = 250;
  while (i < base.length - MAXHOLD - 2) {
    const forming = { ...base[i] };                         // engine drops the last (forming) candle
    const s = E.runConfluenceEngine(base.slice(Math.max(0, i - 249), i + 1).concat([forming]), upTo(htf, base[i].time), { buyPct: 50, sellPct: 50 },
      { interval: tf, macroCandles: upTo(mac, base[i].time), skipBacktest: true, mode: 'FUTURES', leverage: 5 });
    if (s.side === 'NEUTRAL') { i++; continue; }
    const entry = base[i + 1].open, d = Math.abs(s.entry - s.sl), L = s.side === 'LONG';
    const sl = L ? entry - d : entry + d, tp1 = L ? entry + Math.abs(s.tp1 - s.entry) : entry - Math.abs(s.tp1 - s.entry);
    const costR = (entry * (FEE + 2 * SLIP)) / d; let R = null, j = i + 1;
    for (; j <= i + MAXHOLD; j++) { const b = base[j]; if (L ? b.low <= sl : b.high >= sl) { R = -1; break; } if (L ? b.high >= tp1 : b.low <= tp1) { R = Math.abs(tp1 - entry) / d; break; } }
    if (R === null) { const c = base[i + MAXHOLD].close; R = (L ? c - entry : entry - c) / d; }   // time exit at market
    trades.push({ grade: s.grade, R: R - costR, win: R > 0, t: base[i].time }); i = Math.max(j, i + 1);
  }
  return trades;
}
const stat = t => { const n = t.length; if (!n) return 'no trades'; const w = t.filter(x => x.win).length, e = t.reduce((a, x) => a + x.R, 0) / n;
  let eq = 0, pk = 0, dd = 0; t.forEach(x => { eq += x.R; pk = Math.max(pk, eq); dd = Math.max(dd, pk - eq); });
  return `n=${String(n).padEnd(4)} hit=${(100 * w / n).toFixed(0)}%  expectancy=${e >= 0 ? '+' : ''}${e.toFixed(2)}R  maxDD=${dd.toFixed(1)}R`; };
(async () => {
  let all = [];
  for (const sym of symArg.split(',')) { const t = await run(sym); all = all.concat(t); console.log(sym.padEnd(9), stat(t)); }
  all.sort((a, b) => a.t - b.t); const h = Math.floor(all.length / 2);
  console.log('\nALL          ', stat(all)); console.log('first half   ', stat(all.slice(0, h)), '(in-sample)'); console.log('second half  ', stat(all.slice(h)), '(out-of-sample)');
  ['S+', 'A+', 'A', 'B'].forEach(g => console.log('grade ' + g.padEnd(4), stat(all.filter(x => x.grade === g))));
  console.log(all.length < 100 ? '\n⚠ fewer than 100 trades — treat results as noise.' : '\nExpectancy is after fees+slippage. Positive out-of-sample expectancy is the only number that matters.');
})().catch(e => { console.error(e.message); process.exit(1); });
