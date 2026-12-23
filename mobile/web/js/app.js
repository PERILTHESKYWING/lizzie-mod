import { Stage } from './stage.js';
import { state, saveNow } from './state.js';
import { wake } from './sound.js';
import { measureSafeArea } from './ui.js';
import { home, welcome } from './home.js';

export const stage = new Stage(document.getElementById('board'), document.getElementById('ink'));

const dark = matchMedia('(prefers-color-scheme: dark)');
export function applyTheme() {
  const want = state.set.theme;
  const name = want === 'auto' ? (dark.matches ? 'night' : 'day') : want;
  document.documentElement.dataset.theme = name;
  document.querySelector('meta[name=theme-color]').content = name === 'night' ? '#2f2417' : '#e3b45c';
  stage.setTheme(name);
}
dark.addEventListener('change', applyTheme);

/** Screens that care about the size of the phone listen here. */
export const layout = { onchange: null };
function resize() {
  measureSafeArea();
  /* Three pixels per point is as sharp as eyes can tell; more only costs power. */
  stage.resize(innerWidth, innerHeight, Math.min(devicePixelRatio, 3));
  if (layout.onchange) layout.onchange();
}
addEventListener('resize', resize);
for (const type of ['pointerdown', 'pointerup', 'click']) document.addEventListener(type, wake, { capture: true });
document.addEventListener('visibilitychange', () => document.hidden && saveNow());
document.addEventListener('contextmenu', (e) => e.preventDefault());

stage.still = matchMedia('(prefers-reduced-motion: reduce)').matches;
resize();
applyTheme();
document.fonts.load('40px Dela').then(() => (state.rung === null ? welcome() : home({ first: true })));

if ('serviceWorker' in navigator && (location.protocol === 'https:' || location.search === '?sw')) {
  navigator.serviceWorker.register('sw.js').catch(() => {});
}
if (navigator.storage && navigator.storage.persist) navigator.storage.persist();
