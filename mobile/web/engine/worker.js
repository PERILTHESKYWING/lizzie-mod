/**
 * The other player's head: a worker that holds one network and looks at one position per message.
 * It is started when a game needs it and ended when it has been idle, so nothing runs in between.
 */
import { Nets, relaxedSimd } from './net.js';
import { Game } from '../js/board.js';

const STORE = 'zheng-nets-1';
let nets = null;
const loaded = {};

async function engine() {
  if (nets) return nets;
  const file = relaxedSimd() ? 'lznet-relaxed.wasm' : 'lznet.wasm';
  nets = await Nets.create(await (await fetch(new URL(file, import.meta.url))).arrayBuffer());
  return nets;
}

/** The phone keeps the network after the first download. Some private windows have no store. */
async function store() {
  try {
    return await caches.open(STORE);
  } catch {
    return null;
  }
}

async function model(url, progress) {
  const kept = await store();
  const hit = kept && (await kept.match(url));
  if (hit) return hit.arrayBuffer();
  const answer = await fetch(url);
  if (!answer.ok) throw new Error(`network file: ${answer.status}`);
  const total = Number(answer.headers.get('content-length')) || 28_900_000;
  const parts = [];
  let got = 0;
  const reader = answer.body.getReader();
  for (;;) {
    const { done, value } = await reader.read();
    if (done) break;
    parts.push(value);
    got += value.length;
    progress(Math.min(1, got / total));
  }
  const blob = new Blob(parts);
  if (kept) await kept.put(url, new Response(blob)).catch(() => {});
  return blob.arrayBuffer();
}

const jobs = {
  async load({ url }) {
    if (loaded[url] !== undefined) return true;
    const [n, bytes] = await Promise.all([
      engine(), model(url, (share) => postMessage({ share })),
    ]);
    try {
      loaded[url] = n.load(bytes);
    } catch (error) {
      /* a login page of some wireless network, say: fetch it afresh next time */
      const kept = await store();
      if (kept) await kept.delete(url);
      throw error;
    }
    return true;
  },
  async has({ url }) {
    if (loaded[url] !== undefined) return true;
    const kept = await store();
    return !!(kept && (await kept.match(url)));
  },
  async look({ url, position, options }) {
    await jobs.load({ url });
    const game = new Game(position.size, position);
    for (const m of position.moves) game.play(m);
    return nets.evaluate(loaded[url], game, options);
  },
};

async function run(data) {
  const begin = performance.now();
  try {
    const value = await jobs[data.job](data);
    postMessage({ id: data.id, value, ms: performance.now() - begin });
  } catch (error) {
    postMessage({ id: data.id, error: String(error && error.message) });
  }
}

let last = Promise.resolve();
onmessage = ({ data }) => {
  /* whether the network is here can be said while it is still arriving */
  if (data.job === 'has') run(data);
  else last = last.then(() => run(data));
};
