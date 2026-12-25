/** Putting Lizzie on the home screen, for a browser that has not done so yet. */
import { dialog, el } from './ui.js';

/** Chrome's own question on Android and on a computer, kept for when you ask for it. */
let offer = null;

if (typeof window !== 'undefined') {
  window.addEventListener('beforeinstallprompt', (e) => {
    e.preventDefault();
    offer = e;
  });
  window.addEventListener('appinstalled', () => {
    offer = null;
  });
}

/** Which steps a browser needs: 'safari', 'chrome' or 'other' on an iPhone or iPad, 'android' or 'computer'. */
export function kind({ userAgent, maxTouchPoints = 0 }) {
  /* an iPad says it is a Mac, but no Mac has a touch screen */
  if (/iPhone|iPad|iPod/.test(userAgent) || (/Macintosh/.test(userAgent) && maxTouchPoints > 1)) {
    if (/CriOS/.test(userAgent)) return 'chrome';
    return /Version\/.*Safari/.test(userAgent) ? 'safari' : 'other';
  }
  return /Android/.test(userAgent) ? 'android' : 'computer';
}

/** Whether this is already the app from the home screen. */
export const installed = () => navigator.standalone === true || matchMedia('(display-mode: standalone)').matches;

const SHARE = '<svg viewBox="0 0 24 24" width="20" height="20" fill="none" stroke="currentColor" stroke-width="1.8" '
  + 'stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M12 15V3M8 6.5 12 2.7l4 3.8M8 10H5.5v11h13V10H16"/></svg>';

function share(where) {
  const icon = el('span', { className: 'share' });
  icon.innerHTML = SHARE;
  return el('li', {}, 'Tap Share ', icon, ` ${where}`);
}

const LAST = 'Tap “Add to Home Screen”. It is further down the list. If you do not see it, tap “View More” or “Edit Actions” at the end.';

/** The steps as list items. */
function steps(where) {
  const li = (text) => el('li', {}, text);
  if (where === 'safari') return [share('at the edge of the screen. On newer iPhones it is behind the three dots.'), li(LAST)];
  if (where === 'chrome') return [share('at the end of the address bar.'), li(LAST)];
  if (where === 'other') return [li('Open this page in Safari or in Chrome.'), share('there.'), li(LAST)];
  if (where === 'android') return [li('Tap the three dots at the top right of Chrome.'), li('Tap “Add to Home screen” or “Install app”.')];
  return [li('Open this page on your phone.')];
}

export async function install() {
  if (offer) {
    const asking = offer;
    offer = null;
    await asking.prompt();
    return;
  }
  const where = kind(navigator);
  const link = location.href.split('#')[0];
  const copy = el('button', { type: 'button', className: 'pill', onclick: async () => {
    try {
      await navigator.clipboard.writeText(link);
      copy.textContent = 'Copied';
    } catch {
      copy.textContent = 'Hold the address to copy it';
    }
  } }, 'Copy link');
  await dialog('Add to home screen', () => [
    el('ol', {}, steps(where)),
    el('p', {}, `Not there? A page opened from inside another app cannot do it. Copy this address into ${where === 'android' ? 'Chrome' : 'Safari or Chrome'}:`),
    el('p', { className: 'link' }, link),
    copy,
  ]);
}
