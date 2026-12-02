// Loads the REAL engine functions straight out of ../index.html (no copy to drift out of sync).
const fs = require('fs'), path = require('path');
module.exports = function loadEngine() {
  const html = fs.readFileSync(path.join(__dirname, '..', 'index.html'), 'utf8');
  const cut = (a, b) => { const i = html.indexOf(a), j = html.indexOf(b, i); if (i < 0 || j < 0) throw new Error('marker missing: ' + a); return html.slice(i, j); };
  const maps = html.split('\n').filter(l => /^const (HTF_MAP|MACRO_TF_MAP|TF_MINUTES) =/.test(l)).join('\n');
  const code = maps + '\n' + cut('function formatPrice', 'function showToast') + '\n' +
    cut('function calcMarketRegime', '/* ---------------- EXACT TRADE AMOUNT') +
    '\nreturn { runConfluenceEngine, calcRSI, calcEMA, calcSMA, calcATR, calcBollinger, calcMACD, calcADX, HTF_MAP, MACRO_TF_MAP, TF_MINUTES };';
  const APP = { mode: 'SPOT', riskProfile: 'BALANCED', leverage: 1, marginType: 'ISOLATED', sniperMode: false, interval: '1h',
    fibLookback: 75, symbol: 'TEST', lang: 'EN', btcGuard: { trend: 0 }, tradeStake: 5, walletBalance: 500 };
  return new Function('APP', code)(APP);
};
