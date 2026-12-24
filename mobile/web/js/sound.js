import { settings } from './settings.js';

/** Lizzie's stone sounds. The audio device is awake only while something can sound. */
let context = null;
let sleeping = 0;
const buffers = {};

const buffer = (name) => (buffers[name] ||= fetch(`sound/${name}.wav`)
  .then((r) => r.arrayBuffer())
  .then((b) => context.decodeAudioData(b)));

/** Browsers only let sound start from a touch; call this in one. */
export function wake() {
  if (!settings.sound) return;
  if (!context) {
    const Audio = window.AudioContext || window.webkitAudioContext;
    if (!Audio) return;
    context = new Audio({ latencyHint: 'interactive' });
    buffer('stone').catch(() => {});
    buffer('take').catch(() => {});
  }
  if (context.state !== 'running') context.resume();
  clearTimeout(sleeping);
  sleeping = setTimeout(() => context.state === 'running' && context.suspend(), 20000);
}

export async function play(name) {
  if (!settings.sound || !context) return;
  wake();
  try {
    const source = context.createBufferSource();
    source.buffer = await buffer(name);
    source.connect(context.destination);
    source.start();
  } catch {
    delete buffers[name];
  }
}
