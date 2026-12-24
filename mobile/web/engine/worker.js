/** Holds one network and looks at one position per message; nothing runs in between. */
import { Nets, relaxedSimd } from './net.js';
import { Position } from '../js/position.js';

let nets = null;
let handle = 0;

async function open(bytes) {
  const file = relaxedSimd() ? 'lznet-relaxed.wasm' : 'lznet.wasm';
  nets = await Nets.create(await (await fetch(new URL(file, import.meta.url))).arrayBuffer());
  handle = nets.load(bytes);
}

onmessage = async ({ data }) => {
  if (data.net) {
    try {
      await open(data.net);
      postMessage({ ready: true });
    } catch (error) {
      postMessage({ failed: String(error && error.message) });
    }
    return;
  }
  try {
    const position = Position.unpack(data.position);
    postMessage({ value: nets.evaluate(handle, position, { territory: position.territory, ...data.options }) });
  } catch (error) {
    postMessage({ error: String(error && error.message) });
  }
};
