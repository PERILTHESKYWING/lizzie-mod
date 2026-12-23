import { Stage } from './stage.js';
import { state, saveNow } from './state.js';
import { wake } from './sound.js';
import { measureSafeArea } from './ui.js';
import { home, welcome } from './home.js';

export const stage = new Stage(document.getElementById('board'), document.getElementById('ink'));

export function applyTheme() {
  const name = state.set.theme === 'day' ? 'day' : 'evening';
  document.documentElement.dataset.theme = name;
  document.querySelector('meta[name=theme-color]').content = name === 'day' ? '#e3b45c' : '#1d150e';
  stage.setTheme(name);
}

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

if (location.protocol === 'https:' || location.search === '?sw') {
  /* inside another page the browser may refuse all of this; the app runs all the same */
  try {
    navigator.serviceWorker.register('sw.js').catch(() => {});
    navigator.storage.persist().catch(() => {});
  } catch {
    /* no copy for later, then */
  }
}
