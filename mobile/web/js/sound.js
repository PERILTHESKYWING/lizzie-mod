import { settings } from './settings.js';

/** Lizzie's stone sounds. The audio device is awake only while something can sound. */
let context = null;
let sleeping = 0;
const buffers = {};

/** Samples a second of the sounds that the tools' code makes, see Phrases.RATE. */
const MADE = 22050;

const buffer = (name) => (buffers[name] ||= fetch(`sound/${name}.wav`)
  .then((r) => r.arrayBuffer())
  .then((b) => context.decodeAudioData(b)));

/** One channel of samples as a sound; null stays silent. */
function made(samples) {
  if (!samples) return null;
  const sound = context.createBuffer(1, samples.length, MADE);
  sound.copyToChannel(samples, 0);
  return sound;
}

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

/** @param make gives the samples of a sound that is no file, the first time it is played */
export async function play(name, make) {
  if (!settings.sound || !context) return;
  wake();
  try {
    if (make && !(name in buffers)) buffers[name] = made(make());
    if (buffers[name] === null) return;
    const source = context.createBufferSource();
    source.buffer = await buffer(name);
    source.connect(context.destination);
    source.start();
  } catch {
    delete buffers[name];
  }
}
