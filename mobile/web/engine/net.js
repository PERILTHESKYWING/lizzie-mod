/**
 * Runs KataGo nets through lznet.wasm. No threads, no GPU: one call, one position, then silence.
 */
const RANKS = ['9d', '8d', '7d', '6d', '5d', '4d', '3d', '2d', '1d'];
for (let k = 1; k <= 20; k++) RANKS.push(k + 'k');

const DAY = 86400000;
const daysSince1970 = (y, m, d) => Math.round(Date.UTC(y, m - 1, d) / DAY);

/**
 * The HumanSL net's description of who is playing: "rank_5k", "preaz_3d" or "proyear_1985".
 * Follows KataGo's cpp/neuralnet/sgfmetadata.cpp.
 */
export function profileRow(profile, area) {
  const row = new Float32Array(192);
  const cut = profile.indexOf('_');
  const kind = profile.slice(0, cut);
  const value = profile.slice(cut + 1);
  let rank = 1;
  let days;
  let source;
  row[0] = row[1] = 1;
  if (kind === 'proyear') {
    const year = Number(value);
    days = daysSince1970(year, 6, 1);
    source = year <= 2020 ? 5 : 6;
    row[74] = 0;
    row[75] = 1;
  } else {
    rank = RANKS.indexOf(value) + 1;
    if (rank < 1) throw new Error('unknown profile ' + profile);
    days = kind === 'preaz' ? daysSince1970(2016, 9, 1) : daysSince1970(2020, 3, 1);
    source = SOURCE_KGS;
    row[74] = 0.5;
    row[79] = 1;
  }
  for (let i = 0; i < rank; i++) row[6 + i] = row[40 + i] = 1;
  const main = kind === 'proyear' ? 0 : 1200;
  const period = kind === 'proyear' ? 0 : 30;
  const periods = kind === 'proyear' ? 0 : 5;
  row[82] = 0.4 * (Math.log(main + 60) - 6.5);
  row[83] = 0.3 * (Math.log(period + 1) - 3);
  row[84] = 0.5 * (Math.log(periods + 2) - 1.5);
  row[85] = 0.25 * (Math.log(2) - 1.5);
  row[86] = 0.5 * Math.log(area / 361);
  const factor = Math.pow(80000, 1 / 31);
  let length = 7;
  for (let i = 0; i < 32; i++) {
    const turn = (days / length) * 2 * Math.PI;
    row[87 + 2 * i] = Math.cos(turn);
    row[88 + 2 * i] = Math.sin(turn);
    length *= factor;
  }
  row[151 + source] = 1;
  return row;
}
const SOURCE_KGS = 2;

const softplus = (x) => (x > 30 ? x : Math.log(1 + Math.exp(x)));

/** A tiny module that only validates where the relaxed multiply-add instruction exists. */
const RELAXED_PROBE = new Uint8Array([
  0, 97, 115, 109, 1, 0, 0, 0, 1, 5, 1, 96, 0, 1, 123, 3, 2, 1, 0, 10, 15, 1, 13, 0, 65, 1, 253, 15,
  65, 2, 253, 15, 253, 128, 2, 11,
]);
export const relaxedSimd = () => WebAssembly.validate(RELAXED_PROBE);

export class Nets {
  /** @param wasm the bytes of lznet.wasm */
  static async create(wasm) {
    const { instance } = await WebAssembly.instantiate(wasm, {});
    return new Nets(instance.exports);
  }

  constructor(api) {
    this.api = api;
    this.stones = api.lz_alloc(3 * 361);
    this.moves = api.lz_alloc(5 * 4);
    this.meta = api.lz_alloc(192 * 4);
    this.out = api.lz_alloc((2 * 361 + 10) * 4);
    this.owner = api.lz_alloc(361);
  }

  /** Copies a model file into the engine and returns its handle. */
  load(bytes) {
    const at = this.api.lz_alloc(bytes.byteLength);
    if (!at) throw new Error('not enough memory for the network');
    new Uint8Array(this.api.memory.buffer, at, bytes.byteLength).set(new Uint8Array(bytes));
    const handle = this.api.lz_load(at);
    if (handle < 0) throw new Error('not a network file');
    return handle;
  }

  /**
   * One look at a position.
   * @param game a Game from board.js
   * @returns policy (probabilities, last entry = pass, illegal points 0), and black's win chance,
   *     lead and ownership (+1 black, -1 white)
   */
  evaluate(handle, game, { profile = null, territory = false, symmetry = 0 } = {}) {
    const { size, boards, moves } = game;
    const area = size * size;
    const api = this.api;
    const last = boards.length - 1;
    const memory = new Uint8Array(api.memory.buffer);
    for (let i = 0; i < 3; i++) {
      memory.set(boards[Math.max(0, last - i)].stones, this.stones + i * area);
    }
    const recent = new Int32Array(api.memory.buffer, this.moves, 5);
    for (let i = 0; i < 5; i++) {
      const m = moves[moves.length - 1 - i];
      recent[i] = m ? m.point : -2;
    }
    if (profile) {
      new Float32Array(api.memory.buffer, this.meta, 192).set(profileRow(profile, area));
    }
    const toMove = game.toMove;
    api.lz_eval(
      handle, size, this.stones, this.moves, boards[last].ko, toMove, game.komi,
      territory ? 1 : 0, this.meta, symmetry, this.out,
    );
    const raw = new Float32Array(api.memory.buffer, this.out, 2 * area + 10);
    const board = boards[last];
    const policy = new Float32Array(area + 1);
    let max = -Infinity;
    for (let p = 0; p <= area; p++) {
      const ok = p === area || board.legal(p, toMove);
      policy[p] = ok ? raw[p] : -Infinity;
      if (policy[p] > max) max = policy[p];
    }
    let sum = 0;
    for (let p = 0; p <= area; p++) sum += policy[p] = Math.exp(policy[p] - max);
    for (let p = 0; p <= area; p++) policy[p] /= sum;
    const sign = toMove === 1 ? 1 : -1;
    const w = raw.subarray(area + 1, area + 4);
    const top = Math.max(w[0], w[1], w[2]);
    const e = [0, 1, 2].map((i) => Math.exp(w[i] - top));
    const win = (e[0] + e[2] / 2) / (e[0] + e[1] + e[2]);
    const ownership = new Float32Array(area);
    for (let p = 0; p < area; p++) ownership[p] = sign * Math.tanh(raw[area + 10 + p]);
    return {
      policy,
      blackWin: sign === 1 ? win : 1 - win,
      blackLead: sign * 20 * raw[area + 6],
      scoreDeviation: 20 * softplus(raw[area + 5]),
      ownership,
    };
  }

  /** Who owns each point if play stopped now, dead stones not removed. */
  area(board) {
    const n = board.size * board.size;
    new Uint8Array(this.api.memory.buffer).set(board.stones, this.stones);
    this.api.lz_area(this.stones, board.size, this.owner);
    return new Uint8Array(this.api.memory.buffer, this.owner, n).slice();
  }
}
