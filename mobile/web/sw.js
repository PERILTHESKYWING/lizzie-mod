/**
 * Keeps the app on the phone so it opens without a connection. The whole app is fetched as one set per
 * version; the big network files are kept by the engine and survive updates.
 */
const VERSION = 'dev';
const CACHE = `lizzie-app-${VERSION}`;
/** Letters for names in Chinese, large, never changing and wanted by few: kept from their first use on. */
const LETTERS = 'logic/MaShanZheng-Names.ttf';
const KEPT = 'lizzie-letters';
const FILES = [
  './', 'style.css', 'manifest.webmanifest',
  'js/analysis.js', 'js/app.js', 'js/ask.js', 'js/board.js', 'js/bot.js', 'js/coach.js', 'js/colours.js',
  'js/dialogs.js', 'js/engine.js', 'js/exchange.js', 'js/fox.js', 'js/goban.js', 'js/graph.js', 'js/grill.js', 'js/icons.js',
  'js/install.js', 'js/kifu.js', 'js/logic.js', 'js/match.js', 'js/mcts.js', 'js/outbox.js', 'js/pair.js',
  'js/panels.js', 'js/pc.js', 'js/position.js', 'js/practice.js', 'js/progress.js', 'js/settings.js', 'js/sgf.js', 'js/sound.js',
  'js/store.js', 'js/study.js', 'js/themes.js', 'js/tool.js', 'js/tree.js', 'js/tsumego.js',
  'js/tsumego-worker.js', 'js/ui.js', 'js/update.js', 'js/words.js',
  /* the training tools, made by logic/build.sh */
  'logic/logic.js', 'logic/tsumego.js', 'logic/words.js', 'logic/misty-pines.jpg', 'logic/practice/classics.txt',
  'logic/practice/puzzles.jsonl', 'logic/models/strength/xgboost20tun_booster.json',
  'logic/models/strength/xgboost20tun_residual_calibrator.json',
  'logic/AlegreyaSans-Bold.ttf', 'logic/AlegreyaSans-Medium.ttf', 'logic/BarlowSemiCondensed-Bold.ttf', 'logic/BarlowSemiCondensed-Medium.ttf',
  'logic/YujiSyuku-Plates.ttf',
  ...['autumn', 'cranes', 'hills', 'lake', 'path', 'pins', 'plaster', 'plates', 'spring', 'summer', 'valley', 'winter'].map((n) => `logic/progress/${n}.jpg`),
  'logic/progress/pins-mask.png',
  'lib/jsqr.js',
  'engine/worker.js', 'engine/net.js', 'engine/lznet.wasm', 'engine/lznet-relaxed.wasm',
  'fonts/OpenSans-Semibold.woff2', 'sound/stone.wav', 'sound/take.wav', 'icons/icon-180.png', 'icons/icon-192.png',
  ...['default', 'hon-kaya', 'shin-kaya', 'bamboo'].map((t) => `themes/${t}/board.jpg`),
  ...pictures('default', 1, 1), ...pictures('hon-kaya', 4, 8), ...pictures('shin-kaya', 1, 3), ...pictures('bamboo', 1, 3),
];

function pictures(theme, black, white) {
  return [...Array(black).keys()].map((i) => `themes/${theme}/black${i}.webp`)
    .concat([...Array(white).keys()].map((i) => `themes/${theme}/white${i}.webp`));
}

self.addEventListener('install', (e) => {
  e.waitUntil(caches.open(CACHE)
    .then((c) => c.addAll(FILES.map((f) => new Request(f, { cache: 'no-cache' }))))
    .then(() => self.skipWaiting()));
});
self.addEventListener('activate', (e) => {
  e.waitUntil(caches.keys()
    .then((keys) => Promise.all(keys
      .filter((k) => (k.startsWith('lizzie-app-') && k !== CACHE) || k.startsWith('zheng-'))
      .map((k) => caches.delete(k))))
    .then(() => self.clients.claim()));
});
self.addEventListener('fetch', (e) => {
  const url = new URL(e.request.url);
  if (e.request.method !== 'GET' || url.origin !== location.origin || url.pathname.endsWith('.lznet')) return;
  if (url.pathname.endsWith(LETTERS)) {
    e.respondWith(letters(e.request));
    return;
  }
  e.respondWith(caches.open(CACHE)
    .then((c) => c.match(e.request, { ignoreSearch: true }))
    .then((hit) => hit || fetch(e.request)));
});

async function letters(request) {
  const kept = await caches.open(KEPT);
  const hit = await kept.match(request);
  if (hit) return hit;
  const got = await fetch(request);
  if (got.ok) await kept.put(request, got.clone());
  return got;
}
