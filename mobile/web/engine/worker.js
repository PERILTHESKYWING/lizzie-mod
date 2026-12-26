/**
 * Holds one network, on the processor or on the graphics chip, and looks at the positions of one
 * message at a time; nothing runs in between.
 */
import { CHECK, agrees } from './check.js';
import { Gpu } from './gpu.js';
import { ChipNet, Nets, relaxedSimd } from './net.js';
import { Position } from '../js/position.js';

/** Looks at positions: ([positions], [options]) => promise of their values. */
let look = null;

async function lznet() {
  const file = relaxedSimd() ? 'lznet-relaxed.wasm' : 'lznet.wasm';
  return Nets.create(await (await fetch(new URL(file, import.meta.url))).arrayBuffer());
}

/**
 * The network on the graphics chip, or an error. It must see in a position that is known what it
 * should: no phone is like another, and a wrong answer looks like any other. 16-bit numbers are
 * twice as fast; a chip that is not exact enough with them gets a second chance with 32 bits.
 */
async function onChip(bytes, { id, batch, slowest }) {
  if (!navigator.gpu) throw new Error('this browser keeps it from the engine');
  const nets = await lznet();
  const check = CHECK[id];
  const positions = Array(batch).fill(check.position());
  const options = Array(batch).fill({ profile: check.profile });
  for (let half = true; ; half = false) {
    const gpu = await Gpu.create(bytes, navigator.gpu, { batch, half });
    const net = new ChipNet(bytes, nets, gpu);
    const right = (seen) => seen.every((value) => agrees(value, check));
    /* the first time, the chip is still getting ready */
    if (right(await net.evaluate(positions, options))) {
      const from = performance.now();
      await net.evaluate(positions, options);
      const speed = (performance.now() - from) / batch;
      if (speed > slowest) throw new Error(`it takes ${Math.round(speed)} ms for a look`);
      look = (at, how) => net.evaluate(at, how);
      return { speed };
    }
    gpu.close();
    if (!gpu.f16) throw new Error('its answers are wrong');
  }
}

async function onProcessor(bytes) {
  const nets = await lznet();
  const handle = nets.load(bytes);
  look = async (positions, options) => positions.map((p, i) => nets.evaluate(handle, p, options[i]));
  return {};
}

onmessage = async ({ data }) => {
  if (data.net) {
    try {
      postMessage({ ready: await (data.chip ? onChip(data.net, data.chip) : onProcessor(data.net)) });
    } catch (error) {
      postMessage({ failed: String(error && error.message) });
    }
    return;
  }
  try {
    postMessage({ values: await look(data.jobs.map((j) => Position.unpack(j.position)), data.jobs.map((j) => j.options)) });
  } catch (error) {
    postMessage({ error: String(error && error.message) });
  }
};
