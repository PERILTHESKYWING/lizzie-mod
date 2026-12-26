/**
 * Runs KataGo nets through lznet.wasm: no threads, one call, one position, then silence. With a
 * graphics chip the bulk of the work goes there (gpu.js), and lznet does what comes before and after.
 */
const RANKS = ['9d', '8d', '7d', '6d', '5d', '4d', '3d', '2d', '1d'];
for (let k = 1; k <= 20; k++) RANKS.push(k + 'k');

const DAY = 86400000;
const daysSince1970 = (y, m, d) => Math.round(Date.UTC(y, m - 1, d) / DAY);

/**
 * The HumanSL net's description of who is playing: "rank_5k", "preaz_3d" or "proyear_1985", or with
 * Black's rank and White's, "rank_1k_3d". Follows KataGo's cpp/neuralnet/sgfmetadata.cpp.
 */
export function profileRow(profile, area, toMove = 1) {
  const row = new Float32Array(192);
  const cut = profile.indexOf('_');
  const kind = profile.slice(0, cut);
  const value = profile.slice(cut + 1);
  /* of the player to move and of the other one */
  let ranks = [1, 1];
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
    const [black, white = black] = value.split('_').map((r) => RANKS.indexOf(r) + 1);
    ranks = toMove === 1 ? [black, white] : [white, black];
    if (Math.min(...ranks) < 1) throw new Error('unknown profile ' + profile);
    days = kind === 'preaz' ? daysSince1970(2016, 9, 1) : daysSince1970(2020, 3, 1);
    source = SOURCE_KGS;
    row[74] = 0.5;
    row[79] = 1;
  }
  for (let i = 0; i < ranks[0]; i++) row[6 + i] = 1;
  for (let i = 0; i < ranks[1]; i++) row[40 + i] = 1;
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

  /** Tells lznet of a position; what its functions get, from the size of the board to the rules. */
  tell(position, profile) {
    const { size, boards, moves, toMove, territory } = position;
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
      new Float32Array(api.memory.buffer, this.meta, 192).set(profileRow(profile, area, position.toMove));
    }
    return [size, this.stones, this.moves, boards[last].ko, toMove, position.fullKomi, territory ? 1 : 0];
  }

  /**
   * One look at a position.
   * @param position a Position from position.js
   * @returns policy (probabilities, last entry = pass, illegal points 0), and black's win chance,
   *     lead and ownership (+1 black, -1 white)
   */
  evaluate(handle, position, { profile = null, symmetry = 0 } = {}) {
    this.api.lz_eval(handle, ...this.tell(position, profile), this.meta, symmetry, this.out);
    return this.answer(position);
  }

  /** What the numbers at `out` say of a position. */
  answer({ size, boards, toMove }) {
    const area = size * size;
    const raw = new Float32Array(this.api.memory.buffer, this.out, 2 * area + 10);
    const board = boards[boards.length - 1];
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
}

/** A network whose bulk runs on the graphics chip, up to `batch` positions at a time. */
export class ChipNet {
  /**
   * @param bytes the model file
   * @param nets lznet, without a model of its own
   * @param gpu see Gpu
   */
  constructor(bytes, nets, gpu) {
    Object.assign(this, { nets, gpu });
    const { api } = nets;
    this.batch = gpu.batch;
    /* a part of the file, as far from a multiple of 16 as there */
    const part = (from, to) => {
      const at = api.lz_alloc(to - from + 16) + (from % 16);
      new Uint8Array(api.memory.buffer, at, to - from).set(new Uint8Array(bytes, from, to - from));
      return at;
    };
    this.first = part(gpu.first, gpu.middle);
    this.last = part(gpu.last, bytes.byteLength);
    const floats = (n) => api.lz_alloc(4 * n);
    this.told = floats(361 * gpu.inputs);
    this.board = floats(gpu.globals);
    this.row = floats(gpu.channels);
    this.rows = floats(361 * gpu.heads.reduce((a, b) => a + b));
    this.raw = floats(2 * 361 + 10);
  }

  /** One look at each of these positions, all on boards of the same size; options as for evaluate. */
  async evaluate(positions, options = []) {
    const { nets, gpu } = this;
    const { api } = nets;
    const { size } = positions[0];
    const area = size * size;
    const numbers = (at, n) => new Float32Array(api.memory.buffer, at, n);
    positions.forEach((position, i) => {
      const { profile = null, symmetry = 0 } = options[i] || {};
      api.lz_features(...nets.tell(position, profile), symmetry, this.told, this.board);
      api.lz_start(this.first, this.board, gpu.metas ? nets.meta : 0, this.row);
      gpu.input.set(numbers(this.told, area * gpu.inputs), i * area * gpu.inputs);
      gpu.added.set(numbers(this.row, gpu.channels), i * gpu.channels);
    });
    const take = await gpu.run(positions.length, size);
    return positions.map((position, i) => {
      let at = this.rows;
      take(i, (rows) => {
        numbers(at, rows.length).set(rows);
        at += 4 * rows.length;
      });
      api.lz_heads(this.last, size, this.rows, this.raw);
      api.lz_turn_back(size, (options[i] || {}).symmetry || 0, this.raw, nets.out);
      return nets.answer(position);
    });
  }
}
