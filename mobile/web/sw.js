/**
 * Keeps the app on the phone so it opens without a network. The whole app is fetched as one set per
 * version; the big network file is kept separately by the engine and survives updates.
 */
const VERSION = 'dev';
const CACHE = `zheng-${VERSION}`;
const FILES = [
  './', 'style.css', 'manifest.webmanifest',
  'js/aim.js', 'js/app.js', 'js/board.js', 'js/bot.js', 'js/eggs.js', 'js/engine.js', 'js/home.js',
  'js/input.js', 'js/ladder.js', 'js/lookback.js', 'js/marks.js', 'js/play.js', 'js/search.js', 'js/sgf.js',
  'js/slips.js', 'js/sound.js', 'js/stage.js', 'js/state.js', 'js/table.js', 'js/train.js', 'js/ui.js', 'js/view.js',
  'js/why.js', 'js/you.js',
  'engine/worker.js', 'engine/net.js', 'engine/lznet.wasm', 'engine/lznet-relaxed.wasm',
  'data/read.json', 'data/choose.json', 'data/count.json',
  'fonts/DelaGothicOne-Regular.woff2', 'fonts/ZenKakuGothicNew-Medium.woff2',
  'fonts/ZenKakuGothicNew-Black.woff2', 'sound/stone.wav', 'sound/take.wav',
  'icons/icon-180.png', 'icons/icon-192.png',
];

self.addEventListener('install', (e) => {
  e.waitUntil(caches.open(CACHE)
    .then((c) => c.addAll(FILES.map((f) => new Request(f, { cache: 'no-cache' }))))
    .then(() => self.skipWaiting()));
});
self.addEventListener('activate', (e) => {
  e.waitUntil(caches.keys()
    .then((keys) => Promise.all(keys
      .filter((k) => k.startsWith('zheng-') && !k.startsWith('zheng-nets') && k !== CACHE)
      .map((k) => caches.delete(k))))
    .then(() => self.clients.claim()));
});
self.addEventListener('fetch', (e) => {
  if (e.request.method !== 'GET' || e.request.url.endsWith('.lznet')) return;
  e.respondWith(caches.open(CACHE)
    .then((c) => c.match(e.request, { ignoreSearch: true }))
    .then((hit) => hit || fetch(e.request)));
});
