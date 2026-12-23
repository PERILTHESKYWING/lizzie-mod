import { state } from './state.js';

/** Stone sounds. The audio device is only awake while something is sounding. */
let context = null;
let sleeping = 0;
const buffers = {};

async function buffer(name) {
  if (!buffers[name]) {
    buffers[name] = fetch(`sound/${name}.wav`)
      .then((r) => r.arrayBuffer())
      .then((b) => context.decodeAudioData(b));
  }
  return buffers[name];
}

/** Browsers only let sound start from a touch; call this in the first one. */
export function wake() {
  if (!state.set.sound) return;
  if (!context) {
    const Audio = window.AudioContext || window.webkitAudioContext;
    if (!Audio) return;
    context = new Audio({ latencyHint: 'interactive' });
    buffer('stone');
    buffer('take');
  }
  if (context.state !== 'running') context.resume();
  nap();
}

function nap() {
  clearTimeout(sleeping);
  sleeping = setTimeout(() => context && context.state === 'running' && context.suspend(), 20000);
}

export async function play(name, { volume = 1, pitch = 1 } = {}) {
  if (!state.set.sound || !context) return;
  if (context.state !== 'running') context.resume();
  nap();
  const source = context.createBufferSource();
  source.buffer = await buffer(name);
  source.playbackRate.value = pitch * (0.97 + Math.random() * 0.06);
  const gain = context.createGain();
  gain.gain.value = volume;
  source.connect(gain).connect(context.destination);
  source.start();
}

/** A short tap in the hand: vibration on Android, the switch control's tick on iPhone. */
let tick = null;
export function buzz(ms = 8) {
  if (!state.set.buzz) return;
  if (navigator.vibrate) {
    navigator.vibrate(ms);
    return;
  }
  if (!tick) {
    tick = document.createElement('label');
    tick.style.cssText = 'position:fixed;left:-99px;opacity:0';
    tick.innerHTML = '<input type="checkbox" switch>';
    document.body.append(tick);
  }
  tick.click();
}

export function stoneDown(volume = 0.9) {
  play('stone', { volume });
  buzz();
}
