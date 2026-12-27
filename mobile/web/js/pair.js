/** The dialog about your computer: pairing by the code on its screen, and how it is doing. */
import { understand } from './pc.js';
import { dialog, el } from './ui.js';

const WHERE = 'On your PC, open Lizzie and choose Settings → Phone. It shows a code.';

/** The camera's picture, until `found` has taken a code. Returns what stops it. */
function scan(video, found, fail) {
  let stream = null;
  let over = false;
  const stop = () => {
    over = true;
    if (stream) stream.getTracks().forEach((t) => t.stop());
  };
  const start = async () => {
    if (!window.jsQR) await import('../lib/jsqr.js');
    const got = await navigator.mediaDevices.getUserMedia({ video: { facingMode: 'environment', width: { ideal: 1280 } } });
    stream = got;
    if (over) {
      stop();
      return;
    }
    video.srcObject = stream;
    await video.play();
    const canvas = document.createElement('canvas');
    const pen = canvas.getContext('2d', { willReadFrequently: true });
    while (!over) {
      const share = Math.min(1, 720 / Math.max(video.videoWidth, video.videoHeight, 1));
      canvas.width = Math.round(video.videoWidth * share);
      canvas.height = Math.round(video.videoHeight * share);
      if (canvas.width && canvas.height) {
        pen.drawImage(video, 0, 0, canvas.width, canvas.height);
        const { data, width, height } = pen.getImageData(0, 0, canvas.width, canvas.height);
        const code = window.jsQR(data, width, height, { inversionAttempts: 'dontInvert' });
        if (code && understand(code.data)) {
          stop();
          found(code.data);
          return;
        }
      }
      await new Promise((go) => setTimeout(go, 120));
    }
  };
  start().catch((error) => {
    stop();
    fail(error);
  });
  return stop;
}

/** Resolves with the code of a computer, or null. */
async function newCode() {
  let stop = () => {};
  const code = await dialog('Use my PC', (close) => {
    const video = el('video', { playsinline: true, muted: true, 'aria-label': 'Camera' });
    video.muted = true;
    const trouble = el('p', { className: 'bad', role: 'status' });
    const box = el('input', { type: 'text', className: 'paste', placeholder: 'Or paste the code here', autocomplete: 'off', spellcheck: false, 'aria-label': 'Code' });
    box.addEventListener('input', () => {
      if (understand(box.value)) close(box.value);
      else trouble.textContent = box.value.trim().length > 60 ? 'This is not the code of a PC.' : '';
    });
    if (navigator.mediaDevices) {
      stop = scan(video, close, (error) => {
        video.hidden = true;
        trouble.textContent = error.name === 'NotAllowedError'
          ? 'Lizzie may not use the camera. Allow it when asked, or in the settings of your phone.'
          : 'The camera could not be started.';
      });
    } else video.hidden = true;
    return [el('p', {}, WHERE), video, trouble, box];
  }, [['Cancel', null]]);
  stop();
  return code;
}

/** What is going on with the computer, in one line. */
export function standing(pc) {
  if (!pc.paired) return 'Off';
  if (pc.linked) return 'Connected';
  return pc.calling ? 'Looking…' : 'Not there';
}

/** Shows the computer, or pairs with one first. `outbox` holds the games on their way to it. */
export async function pairing(pc, outbox) {
  if (!pc.paired) {
    const code = await newCode();
    if (!code || !pc.pair(code)) return;
  }
  /* whoever looks wants to know now */
  pc.call();
  let beat = 0;
  const wish = await dialog('Use my PC', () => {
    const what = el('p', { className: 'state' });
    const more = el('p');
    const look = () => {
      if (pc.linked) {
        what.textContent = `Connected to ${pc.name}.`;
        more.textContent = pc.trouble ? `KataGo does not start there: ${pc.trouble}`
          : outbox.trouble ? `Your games are not saved there: ${outbox.trouble}`
          : `KataGo on your PC does the analysis and plays the games, and every game you save here is also saved there.${pc.relayed ? ' No direct way opened, so what they say goes through a relay that cannot read it.' : ''}`;
      } else if (pc.calling) {
        what.textContent = `Looking for ${pc.name}…`;
        more.textContent = '';
      } else {
        what.textContent = `${pc.name} is not there.`;
        more.textContent = `${pc.missing === 'alone' ? 'Is your phone online?' : 'Is it on, with Lizzie open? If it is, Lizzie there may be older than this app: press Help → Update mod.'} Until it is there, the phone thinks for itself and keeps your games for it.`;
      }
    };
    look();
    beat = setInterval(look, 300);
    return [what, more];
  }, [['Disconnect', 'forget'], ['New code', 'again'], ['Close', null, true]]);
  clearInterval(beat);
  if (wish === 'forget') pc.forget();
  else if (wish === 'again') {
    const code = await newCode();
    if (code && pc.pair(code)) pairing(pc, outbox);
  }
}
