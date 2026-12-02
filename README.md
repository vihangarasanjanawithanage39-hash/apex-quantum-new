# APEX QUANTUM v9.6 — Direct GitHub Actions Android APK (No PWABuilder)

PWABuilder භාවිත නොකර, කෙළින්ම GitHub හරහා ස්වයංක්‍රීයව Android `.apk` එක Build වී, අනාගතයේ Update ගැසූ සැණින් Auto-Update වන සම්පූර්ණ ව්‍යාපෘතියයි.

## පියවර
1. GitHub හි නව **Public Repository** එකක් සාදන්න (උදා: `apex-quantum`).
2. මෙම ZIP ෆයිල් එක Unzip කර ඇතුළත ඇති සියලුම ෆයිල් හා ෆෝල්ඩර (`.github`, `android`, `index.html`, ආදිය) `main` branch එකට Push කරන්න.
3. GitHub Repository හි **Settings → Pages → Build and deployment → Source** යටතේ **GitHub Actions** තෝරන්න.
4. **Actions** ටැබ් එකට ගොස් Workflow එක අවසන් වූ පසු **Releases** (හෝ Workflow Artifact) වෙතින් `APEX-Quantum-v9-AutoUpdate.apk` බාගත කර ෆෝන් එකට Install කරගන්න.
5. අනාගතයේදී `index.html` සහ `version.json` වෙනස් කර GitHub වෙත Push කළ සැණින් ඔබේ ෆෝන් එකේ ඇති APK එක ස්වයංක්‍රීයවම අලුත් සංස්කරණයට යාවත්කාලීන වේ!

## v9.6.0 වෙනස්කම්
- Signals: වසා ගිය candle මත පමණක්, සම්බන්ධ factors සඳහා weight caps, backtest එකට fees, "Win Rate" වෙනුවට hit-rate + sample size.
- අනිවාර්ය Risk Disclosure gate, මකන්න බැරි disclaimer, leverage යෝජනාව උපරිම 5x.
- "Binance" නම ඉවත් කිරීම, WebView hardening, allowBackup=false, native notifications.
- Build: libraries (Tailwind/Lucide/Charts) build වෙලාවේ vendor/ වෙත බාගෙන offline-safe වේ.
- Release APK/AAB සඳහා GitHub Secrets: KEYSTORE_BASE64, KEYSTORE_PASSWORD, KEY_ALIAS, KEY_PASSWORD.
- වැදගත්: signal thresholds (78/72/61) නැවත calibrate කළ යුතුයි (weights වෙනස් වූ නිසා).

## පරීක්ෂා මෙවලම් (tools/)
- `node tools/verify-indicators.js` — EMA/RSI/ATR/Bollinger ගණිතය independent reference එකකට සසඳයි + engine smoke test (CI හි ස්වයංක්‍රීයව ධාවනය වේ).
- `node tools/backtest.js BTCUSDT,ETHUSDT 1h --bars=3000` — සැබෑ engine එකේ walk-forward backtest (fees+slippage සමඟ, in-sample / out-of-sample බෙදා). Binance ප්‍රවේශය ඇති පරිගණකයකින් ධාවනය කරන්න (Node 18+).
  CVD / OI / whale / order-book factors ඓතිහාසික දත්ත නැති නිසා මෙහි ඇතුළත් නොවේ.

## v9.6.0 — අමතර
- **Background price alerts**: `AlertService` (foreground service) ඇප් එක වසා ඇති විටත් විනාඩි 0.5කට වරක් මිල බලා native notification යවයි.
  Android 13+ හිදී notification permission ඉල්ලයි. (Trade TP/SL tracking තවම ඇප් එක විවෘතව තිබිය යුතුයි.)
- **Bybit fallback**: Binance අවහිර නම් chart/candle දත්ත Bybit වෙතින්. (Ticker/CVD/OI panels තවම Binance පමණයි.)
- **Play Store build**: Actions → Run workflow → `bundled` ✔ — ඇප් එක APK ඇතුළට bundle වේ (remote code / OTA නැත).
- Java කේතය මෙහි compile කර පරීක්ෂා කළ නොහැකි විය — GitHub Actions හි පළමු build එකේ error ආවොත් log එක එවන්න.
