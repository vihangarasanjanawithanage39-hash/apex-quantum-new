const CACHE_NAME = 'apex-quantum-v9-6-0';
const STATIC_ASSETS = ['./', './index.html', './manifest.json', './icon-192.png', './icon-512.png', './icon.svg'];

self.addEventListener('install', (e) => {
  e.waitUntil(
    caches.open(CACHE_NAME)
      .then((c) => c.addAll(STATIC_ASSETS))
      .then(() => self.skipWaiting())
  );
});

self.addEventListener('activate', (e) => {
  e.waitUntil(
    caches.keys()
      .then((keys) => Promise.all(keys.filter((k) => k !== CACHE_NAME).map((k) => caches.delete(k))))
      .then(() => self.clients.claim())
  );
});

self.addEventListener('fetch', (e) => {
  const url = e.request.url;
  if (
    url.includes('binance.com') ||
    url.includes('binance.vision') ||
    url.includes('bybit.com') ||
    url.includes('telegram.org') ||
    url.includes('version.json')
  ) {
    return;
  }
  if (e.request.method !== 'GET') return;

  const isHtmlNav =
    e.request.mode === 'navigate' ||
    url.includes('index.html') ||
    url.includes('_ota=');

  if (isHtmlNav) {
    e.respondWith(
      fetch(e.request, { cache: 'no-store' })
        .then((res) => {
          if (res && res.ok) {
            const c1 = res.clone();
            const c2 = res.clone();
            caches.open(CACHE_NAME).then((c) => {
              c.put('./index.html', c1).catch(() => {});
              c.put('./', c2).catch(() => {});
            }).catch(() => {});
          }
          return res;
        })
        .catch(() =>
          caches.match('./index.html')
            .then((r) => r || caches.match(e.request, { ignoreSearch: true }))
        )
    );
    return;
  }

  e.respondWith(
    fetch(e.request)
      .then((res) => {
        if (res && res.ok) {
          const clone = res.clone();
          caches.open(CACHE_NAME).then((c) => c.put(e.request, clone)).catch(() => {});
        }
        return res;
      })
      .catch(() => caches.match(e.request, { ignoreSearch: true }))
  );
});
