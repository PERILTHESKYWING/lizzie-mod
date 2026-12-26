/**
 * Runs the networks of lznet.c on the graphics chip (WebGPU): the same file, the same layers, many
 * positions at a time. Only the trunk runs there, which is nearly all of the work; what the network
 * is told and the small heads at its end are lznet's.
 *
 * Rows are [position][channel], as in lznet.c. The 3x3 convolutions use the same Winograd
 * F(4x4, 3x3), whose kernels are transformed once, on the chip, when the network is loaded.
 */

/** The width of a tile of the Winograd domain, and its square. */
const REACH = 6;
const FREQUENCIES = REACH * REACH;
const LARGEST = 19;
const AREA = LARGEST * LARGEST;
const TILES = Math.ceil(LARGEST / 4) ** 2;
/** Layers that are handed over together: short enough for the screen to be drawn in between. */
const SLICE = 36;

const { STORAGE, UNIFORM, COPY_DST, COPY_SRC, MAP_READ } = { STORAGE: 128, UNIFORM: 64, COPY_DST: 8, COPY_SRC: 4, MAP_READ: 1 };
const READ = 1;

const up = (n, to) => Math.ceil(n / to) * to;

/** Reads the model file, see convert_net.py. */
class File {
  constructor(bytes) {
    this.bytes = bytes;
    this.view = new DataView(bytes);
    this.at = 0;
  }

  int() {
    const v = this.view.getInt32(this.at, true);
    this.at += 4;
    return v;
  }

  /** The place of a block of so many bytes. */
  block(size) {
    const from = up(this.at, 16);
    this.at = from + up(size, 4);
    return from;
  }

  floats(n) {
    return new Float32Array(this.bytes, this.block(4 * n), n);
  }

  norm() {
    const n = this.int();
    return { n, act: this.int(), scale: this.floats(n), bias: this.floats(n) };
  }

  conv() {
    const k = this.int();
    const ic = this.int();
    const oc = this.int();
    return { k, ic, oc, scale: this.block(4 * oc), weights: this.block(k * k * ic * oc) };
  }

  dense() {
    const ic = this.int();
    const oc = this.int();
    return { ic, oc, act: this.int(), weights: this.floats(ic * oc), bias: this.floats(oc) };
  }

  blocks(count) {
    return Array.from({ length: count }, () => {
      const kind = this.int();
      if (kind === 2) {
        const inner = this.int();
        const [norm, down] = [this.norm(), this.conv()];
        return { kind, norm, down, inner: this.blocks(inner), last: this.norm(), up: this.conv() };
      }
      if (kind === 1) {
        this.int();
        return { kind, norm: this.norm(), regular: this.conv(), pooled: this.conv(), pool: this.norm(), dense: this.dense(), last: this.norm(), conv: this.conv() };
      }
      return { kind, norm: this.norm(), first: this.conv(), last: this.norm(), conv: this.conv() };
    });
  }
}

/** What every shader begins with. T is the number the chip computes with. */
const head = (half) => `${half ? 'enable f16; alias T = f16;' : 'alias T = f32;'}
struct Board { size: u32, area: u32, tiles: u32, batch: u32 }
@group(0) @binding(0) var<uniform> board: Board;
`;

const ACT = ['return x;', 'return max(x, vec4<T>());', `let e = exp(min(x, vec4<T>(5)));
  let t = e * (e + 2);
  return x * (t / (t + 2));`];

/** The last step of a layer: what its rows `y` become at `out[at]`. */
const FINISH = {
  set: () => 'out[at] = y;',
  add: () => 'out[at] += y;',
  act: () => 'out[at] = activate(y * vec4<T>(norm[c]) + vec4<T>(norm[OC + c]));',
  wide: () => 'out[at] = vec4<f32>(y);',
};
const finish = (mode, act, binding) => `
@group(0) @binding(${binding}) var<storage, read_write> out: array<vec4<${mode === 'wide' ? 'f32' : 'T'}>>;
${mode === 'act' ? `@group(0) @binding(${binding + 1}) var<storage, read> norm: array<vec4<f32>>;
fn activate(x: vec4<T>) -> vec4<T> { ${ACT[act]} }` : ''}
fn finish(at: u32, c: u32, y: vec4<T>) { ${FINISH[mode]()} }
`;

const SHADERS = {
  /* act(rows * scale + bias), with a row for each position added first when `plus` */
  norm: ({ oc, act, plus }) => `
const OC = ${oc / 4}u;
@group(0) @binding(1) var<storage, read> rows: array<vec4<T>>;
${finish('act', act, 2)}
${plus ? '@group(0) @binding(4) var<storage, read> plus: array<vec4<T>>;' : ''}
@compute @workgroup_size(8, 8) fn main(@builtin(global_invocation_id) id: vec3<u32>) {
  if (id.x >= OC || id.y >= board.batch * board.area) { return; }
  let at = id.y * OC + id.x;
  finish(at, id.x, rows[at]${plus ? ' + plus[id.y / board.area * OC + id.x]' : ''});
}`,

  /* rows times weights, for one set of rows or for each frequency: four rows at once */
  multiply: ({ ic, oc, sets, stride, mode, act }) => `
const IC = ${ic / 4}u; const OC = ${oc / 4}u;
@group(0) @binding(1) var<storage, read> rows: array<vec4<T>>;
@group(0) @binding(2) var<storage, read> weights: array<mat4x4<T>>;
${finish(mode, act, 3)}
@compute @workgroup_size(8, 4) fn main(@builtin(global_invocation_id) id: vec3<u32>) {
  let row = id.y * 4;
  if (id.x >= OC || row >= board.batch * ${sets > 1 ? 'board.tiles * board.tiles' : 'board.area'}) { return; }
  let w = (id.z * OC + id.x) * IC;
  let a = (id.z * ${stride}u + row) * IC;
  let b = a + IC;
  let c = b + IC;
  let d = c + IC;
  var ya = vec4<T>(); var yb = vec4<T>(); var yc = vec4<T>(); var yd = vec4<T>();
  for (var k = 0u; k < IC; k++) {
    let m = weights[w + k];
    ya += m * rows[a + k];
    yb += m * rows[b + k];
    yc += m * rows[c + k];
    yd += m * rows[d + k];
  }
  let at = (id.z * ${stride}u + row) * OC + id.x;
  finish(at, id.x, ya);
  finish(at + OC, id.x, yb);
  finish(at + 2 * OC, id.x, yc);
  finish(at + 3 * OC, id.x, yd);
}`,

  toTiles: ({ ic, stride }) => `
const IC = ${ic / 4}u;
alias Line = array<vec4<T>, 6>;
@group(0) @binding(1) var<storage, read> rows: array<vec4<T>>;
@group(0) @binding(2) var<storage, read_write> out: array<vec4<T>>;
fn turn(a: Line) -> Line {
  let p = a[4] - 4 * a[2];
  let q = a[3] - 4 * a[1];
  let r = a[4] - a[2];
  let s = 2 * (a[3] - a[1]);
  return Line(4 * a[0] - 5 * a[2] + a[4], p + q, p - q, r + s, r - s, 4 * a[1] - 5 * a[3] + a[5]);
}
@compute @workgroup_size(8, 4) fn main(@builtin(global_invocation_id) id: vec3<u32>) {
  let n = board.tiles * board.tiles;
  if (id.x >= IC || id.y >= board.batch * n) { return; }
  let first = id.y / n * board.area;
  let tile = id.y % n;
  let top = i32(tile / board.tiles * 4) - 1;
  let left = i32(tile % board.tiles * 4) - 1;
  let size = i32(board.size);
  var h: array<Line, 6>;
  for (var y = 0; y < 6; y++) {
    /* said, not only declared: some compilers keep the row before */
    var line = Line();
    let v = top + y;
    if (v >= 0 && v < size) {
      for (var x = 0; x < 6; x++) {
        let u = left + x;
        if (u >= 0 && u < size) { line[x] = rows[(first + u32(v * size + u)) * IC + id.x]; }
      }
    }
    h[y] = turn(line);
  }
  for (var x = 0u; x < 6; x++) {
    let line = turn(Line(h[0][x], h[1][x], h[2][x], h[3][x], h[4][x], h[5][x]));
    for (var y = 0u; y < 6; y++) {
      out[((y * 6 + x) * ${stride}u + id.y) * IC + id.x] = line[y];
    }
  }
}`,

  fromTiles: ({ oc, stride, mode, act }) => `
const OC = ${oc / 4}u;
alias Line = array<vec4<T>, 6>;
alias Out = array<vec4<T>, 4>;
@group(0) @binding(1) var<storage, read> tiles: array<vec4<T>>;
${finish(mode, act, 2)}
fn turn(a: Line) -> Out {
  let p = a[1] + a[2];
  let q = a[1] - a[2];
  let r = a[3] + a[4];
  let s = a[3] - a[4];
  return Out(a[0] + p + r, q + 2 * s, p + 4 * r, q + 8 * s + a[5]);
}
@compute @workgroup_size(8, 4) fn main(@builtin(global_invocation_id) id: vec3<u32>) {
  let n = board.tiles * board.tiles;
  if (id.x >= OC || id.y >= board.batch * n) { return; }
  let first = id.y / n * board.area;
  let tile = id.y % n;
  var h: array<Out, 6>;
  for (var y = 0u; y < 6; y++) {
    var line: Line;
    for (var x = 0u; x < 6; x++) { line[x] = tiles[((y * 6 + x) * ${stride}u + id.y) * OC + id.x]; }
    h[y] = turn(line);
  }
  let top = tile / board.tiles * 4;
  let left = tile % board.tiles * 4;
  for (var x = 0u; x < 4 && left + x < board.size; x++) {
    let line = turn(Line(h[0][x], h[1][x], h[2][x], h[3][x], h[4][x], h[5][x]));
    for (var y = 0u; y < 4 && top + y < board.size; y++) {
      finish((first + (top + y) * board.size + left + x) * OC + id.x, id.x, line[y]);
    }
  }
}`,

  /* the mean, the mean scaled by the board's size, and the maximum of each channel */
  pool: ({ oc }) => `
const OC = ${oc / 4}u;
@group(0) @binding(1) var<storage, read> rows: array<vec4<T>>;
@group(0) @binding(2) var<storage, read_write> out: array<vec4<T>>;
@compute @workgroup_size(8, 4) fn main(@builtin(global_invocation_id) id: vec3<u32>) {
  if (id.x >= OC || id.y >= board.batch) { return; }
  var sum = vec4<f32>();
  var most = vec4<T>(-60000);
  for (var p = 0u; p < board.area; p++) {
    let v = rows[(id.y * board.area + p) * OC + id.x];
    sum += vec4<f32>(v);
    most = max(most, v);
  }
  let mean = sum / f32(board.area);
  let at = id.y * 3 * OC + id.x;
  out[at] = vec4<T>(mean);
  out[at + OC] = vec4<T>(mean * (f32(board.size) - 14) * 0.1);
  out[at + 2 * OC] = most;
}`,

  dense: ({ ic, oc }) => `
const IC = ${ic}u; const OC = ${oc / 4}u;
@group(0) @binding(1) var<storage, read> row: array<vec4<T>>;
@group(0) @binding(2) var<storage, read> weights: array<vec4<f32>>;
@group(0) @binding(3) var<storage, read_write> out: array<vec4<T>>;
@compute @workgroup_size(8, 4) fn main(@builtin(global_invocation_id) id: vec3<u32>) {
  if (id.x >= OC || id.y >= board.batch) { return; }
  var y = weights[IC * OC + id.x];
  for (var i = 0u; i < IC; i++) {
    y += f32(row[(id.y * IC + i) / 4][i % 4]) * weights[i * OC + id.x];
  }
  out[id.y * OC + id.x] = vec4<T>(y);
}`,

  /* the first convolution, and what the whole board adds */
  start: ({ k, ic, oc }) => `
const IC = ${ic}u; const OC = ${oc / 4}u; const K = ${k};
@group(0) @binding(1) var<storage, read> told: array<f32>;
@group(0) @binding(2) var<storage, read> weights: array<vec4<f32>>;
@group(0) @binding(3) var<storage, read> plus: array<vec4<f32>>;
@group(0) @binding(4) var<storage, read_write> out: array<vec4<T>>;
@compute @workgroup_size(8, 8) fn main(@builtin(global_invocation_id) id: vec3<u32>) {
  if (id.x >= OC || id.y >= board.batch * board.area) { return; }
  let b = id.y / board.area;
  let p = id.y % board.area;
  let size = i32(board.size);
  var y = plus[b * OC + id.x];
  for (var t = 0; t < K * K; t++) {
    let v = i32(p) / size + t / K - K / 2;
    let u = i32(p) % size + t % K - K / 2;
    if (v < 0 || u < 0 || v >= size || u >= size) { continue; }
    let there = (b * board.area + u32(v * size + u)) * IC;
    for (var i = 0u; i < IC; i++) {
      let x = told[there + i];
      if (x != 0) { y += x * weights[(u32(t) * IC + i) * OC + id.x]; }
    }
  }
  out[id.y * OC + id.x] = vec4<T>(y);
}`,

  /* int8 weights to what `multiply` reads; for 3x3 kernels in the Winograd domain */
  weights: ({ k }) => `
struct Place { ic: u32, oc: u32, weights: u32, scale: u32 }
alias Line = array<vec4<f32>, 6>;
@group(0) @binding(1) var<storage, read> file: array<u32>;
@group(0) @binding(2) var<storage, read_write> out: array<mat4x4<T>>;
@group(0) @binding(3) var<uniform> place: Place;
fn four(i: u32, c: u32, tap: u32) -> vec4<f32> {
  let word = file[place.weights + ((c / 4 * place.ic + i) * ${k * k} + tap) * 4 + c % 4];
  return vec4<f32>(vec4<i32>(vec4<u32>(word << 24, word << 16, word << 8, word)) >> vec4<u32>(24));
}
fn turn(a: vec4<f32>, b: vec4<f32>, c: vec4<f32>) -> Line {
  let s = (a + c) * (-1.0 / 6);
  let m = b * (-1.0 / 6);
  let u = a * (1.0 / 24) + c * (1.0 / 6);
  let v = b * (1.0 / 12);
  return Line(a * 0.25, s + m, s - m, u + v, u - v, c);
}
@compute @workgroup_size(8, 4) fn main(@builtin(global_invocation_id) id: vec3<u32>) {
  let IC = place.ic / 4;
  let OC = place.oc / 4;
  if (id.x >= IC || id.y >= OC) { return; }
  let s = place.scale + id.y * 4;
  let scale = vec4<f32>(bitcast<f32>(file[s]), bitcast<f32>(file[s + 1]), bitcast<f32>(file[s + 2]), bitcast<f32>(file[s + 3]));
  for (var j = 0u; j < 4; j++) {
    let i = id.x * 4 + j;
    ${k === 1 ? 'out[id.y * IC + id.x][j] = vec4<T>(four(i, id.y, 0) * scale);' : `
    var h: array<Line, 3>;
    for (var y = 0u; y < 3; y++) {
      h[y] = turn(four(i, id.y, y * 3) * scale, four(i, id.y, y * 3 + 1) * scale, four(i, id.y, y * 3 + 2) * scale);
    }
    for (var x = 0u; x < 6; x++) {
      let line = turn(h[0][x], h[1][x], h[2][x]);
      for (var y = 0u; y < 6; y++) {
        out[((y * 6 + x) * OC + id.y) * IC + id.x][j] = vec4<T>(line[y]);
      }
    }`}
  }
}`,
};

export class Gpu {
  /**
   * @param bytes the model file
   * @param gpu navigator.gpu
   * @param batch how many positions run together
   * @param half whether to compute with 16-bit numbers where the chip can
   */
  static async create(bytes, gpu, { batch = 8, half = true } = {}) {
    const adapter = await gpu.requestAdapter({ powerPreference: 'low-power' });
    if (!adapter) throw new Error('no graphics chip for this');
    const f16 = half && adapter.features.has('shader-f16');
    const { maxStorageBufferBindingSize, maxBufferSize } = adapter.limits;
    const device = await adapter.requestDevice({
      requiredFeatures: f16 ? ['shader-f16'] : [],
      requiredLimits: { maxStorageBufferBindingSize: Math.min(maxStorageBufferBindingSize, 1 << 28), maxBufferSize: Math.min(maxBufferSize, 1 << 28) },
    });
    const made = new Gpu(device, bytes, { batch, f16 });
    await made.ready;
    return made;
  }

  constructor(device, bytes, { batch, f16 }) {
    Object.assign(this, { device, batch, f16 });
    this.number = f16 ? 2 : 4;
    this.pipelines = new Map();
    this.steps = [];
    /** What there is to do once, when the network is loaded. */
    this.once = [];
    this.lost = null;
    device.lost.then((info) => {
      this.lost = info.message || 'The graphics chip went away.';
    });
    device.pushErrorScope('validation');
    device.pushErrorScope('out-of-memory');
    this.read(new File(bytes));
    this.ready = this.settle();
  }

  async settle() {
    this.submit(this.once.splice(0));
    this.source.destroy();
    this.used.splice(0).forEach((b) => b.destroy());
    const [memory, invalid] = [await this.device.popErrorScope(), await this.device.popErrorScope()];
    if (memory || invalid) throw new Error((memory || invalid).message || 'not enough memory on the graphics chip');
  }

  buffer(size, usage = STORAGE) {
    return this.device.createBuffer({ size: up(size, 16), usage });
  }

  filled(data, usage = STORAGE) {
    const buffer = this.buffer(data.byteLength, usage | COPY_DST);
    this.device.queue.writeBuffer(buffer, 0, data);
    return buffer;
  }

  pipeline(name, options) {
    const key = name + JSON.stringify(options);
    if (!this.pipelines.has(key)) {
      const module = this.device.createShaderModule({ code: head(this.f16) + SHADERS[name](options) });
      this.pipelines.set(key, this.device.createComputePipeline({ layout: 'auto', compute: { module, entryPoint: 'main' } }));
    }
    return this.pipelines.get(key);
  }

  bind(pipeline, buffers) {
    return this.device.createBindGroup({
      layout: pipeline.getBindGroupLayout(0),
      entries: [this.board, ...buffers].filter(Boolean).map((b, binding) => ({ binding, resource: b.buffer ? b : { buffer: b } })),
    });
  }

  /** @param groups ({batch, area, tiles}) => how many workgroups in each direction */
  step(name, options, buffers, groups) {
    const pipeline = this.pipeline(name, options);
    this.steps.push({ pipeline, group: this.bind(pipeline, buffers), groups });
  }

  /** Reads the file and writes down what there is to do, in the order of lznet.c. */
  read(file) {
    if (file.int() !== 0x314e5a4c) throw new Error('not a network file');
    const [, inputs, globals, metas, channels, blocks] = Array.from({ length: 7 }, () => file.int());
    Object.assign(this, { inputs, globals, metas, channels });
    const { batch, number } = this;
    const rows = up(batch * AREA, 4);
    this.stride = up(batch * TILES, 4);
    const trunk = () => this.buffer(rows * channels * number);
    const tiles = () => this.buffer(FREQUENCIES * this.stride * channels * number);
    this.board = this.buffer(16, UNIFORM | COPY_DST);
    this.told = this.buffer(rows * inputs * 4, STORAGE | COPY_DST);
    this.plus = this.buffer(batch * channels * 4, STORAGE | COPY_DST);
    this.x = trunk();
    this.inner = trunk();
    this.a = trunk();
    this.b = trunk();
    this.g = trunk();
    this.from = tiles();
    this.to = tiles();
    this.pooled = this.buffer(batch * 3 * channels * number);
    this.row = this.buffer(batch * channels * number);
    this.source = this.filled(new Uint8Array(file.bytes, 0, up(file.bytes.byteLength - 3, 4)));
    this.used = [];

    const k = file.int();
    const [ic, oc] = [file.int(), file.int()];
    this.step('start', { k, ic, oc }, [this.told, this.filled(file.floats(k * k * ic * oc)), this.plus, this.x], (n) => [oc / 32, (n.batch * n.area) / 8]);
    /** The part of the file that lz_start reads. */
    this.first = file.at;
    file.dense();
    if (metas) for (let i = 0; i < 3; i++) file.dense();
    this.middle = file.at;
    file.blocks(blocks).forEach((b) => this.block(b, this.x));
    this.norm(this.x, file.norm(), this.a);

    /** The part that lz_heads reads. */
    this.last = file.at;
    file.int();
    const heads = [file.conv(), file.conv()];
    [() => file.norm(), () => file.dense(), () => file.norm(), () => file.conv()].forEach((f) => f());
    const passes = file.int();
    for (let i = 0; i < passes; i++) file.dense();
    file.int();
    heads.push(file.conv());
    this.heads = heads.map((c) => c.oc);
    let size = 0;
    const places = heads.map((c) => {
      const at = size;
      size += up(rows * c.oc * 4, 256);
      return at;
    });
    this.places = places;
    this.answers = this.buffer(size, STORAGE | COPY_SRC);
    this.back = this.buffer(size, MAP_READ | COPY_DST);
    heads.forEach((c, i) => this.conv1(this.a, c, { buffer: this.answers, offset: places[i], size: rows * c.oc * 4 }, 'wide'));

    this.input = new Float32Array(rows * inputs);
    this.added = new Float32Array(batch * channels);
  }

  block(b, y) {
    const { a, inner } = this;
    if (b.kind === 2) {
      this.norm(y, b.norm, a);
      this.conv1(a, b.down, inner, 'set');
      b.inner.forEach((i) => this.block(i, inner));
      this.norm(inner, b.last, a);
      this.conv1(a, b.up, y, 'add');
      return;
    }
    this.norm(y, b.norm, a);
    this.toTiles(a, b.kind ? b.regular.ic : b.first.ic);
    if (b.kind === 1) {
      const { oc } = b.pooled;
      this.multiply(b.regular);
      this.fromTiles(this.b, b.regular, 'set');
      this.multiply(b.pooled);
      this.fromTiles(this.g, b.pooled, 'act', b.pool);
      this.step('pool', { oc }, [this.g, this.pooled], (n) => [oc / 32, n.batch / 4]);
      this.step('dense', { ic: b.dense.ic, oc: b.dense.oc }, [this.pooled, this.filled(join(b.dense.weights, b.dense.bias)), this.row], (n) => [b.dense.oc / 32, n.batch / 4]);
      this.norm(this.b, b.last, a, this.row);
      this.toTiles(a, b.conv.ic);
    } else {
      this.multiply(b.first);
      this.fromTiles(this.b, b.first, 'act', b.last);
      this.toTiles(this.b, b.conv.ic);
    }
    this.multiply(b.conv);
    this.fromTiles(y, b.conv, 'add');
  }

  norm(rows, { n: oc, act, scale, bias }, out, plus = null) {
    this.step('norm', { oc, act, plus: !!plus }, [rows, out, this.filled(join(scale, bias)), plus], (n) => [oc / 32, (n.batch * n.area) / 8]);
  }

  conv1(rows, conv, out, mode) {
    const { ic, oc } = conv;
    this.step('multiply', { ic, oc, sets: 1, stride: 0, mode, act: 0 }, [rows, this.weights(conv), out], (n) => [oc / 32, (n.batch * n.area) / 16]);
  }

  multiply(conv) {
    const { ic, oc } = conv;
    this.step('multiply', { ic, oc, sets: FREQUENCIES, stride: this.stride, mode: 'set', act: 0 }, [this.from, this.weights(conv), this.to],
      (n) => [oc / 32, (n.batch * n.tiles * n.tiles) / 16, FREQUENCIES]);
  }

  toTiles(rows, ic) {
    this.step('toTiles', { ic, stride: this.stride }, [rows, this.from], (n) => [ic / 32, (n.batch * n.tiles * n.tiles) / 4]);
  }

  fromTiles(out, { oc }, mode, norm = null) {
    this.step('fromTiles', { oc, stride: this.stride, mode, act: norm ? norm.act : 0 }, [this.to, out, norm && this.filled(join(norm.scale, norm.bias))],
      (n) => [oc / 32, (n.batch * n.tiles * n.tiles) / 4]);
  }

  /** The weights of a convolution as numbers the chip multiplies with. */
  weights({ k, ic, oc, scale, weights }) {
    const out = this.buffer((k === 3 ? FREQUENCIES : 1) * ic * oc * this.number);
    const place = this.filled(new Uint32Array([ic, oc, weights / 4, scale / 4]), UNIFORM);
    const pipeline = this.pipeline('weights', { k });
    /* this shader does not look at the board */
    const group = this.device.createBindGroup({
      layout: pipeline.getBindGroupLayout(0),
      entries: [this.source, out, place].map((buffer, i) => ({ binding: i + 1, resource: { buffer } })),
    });
    this.once.push({ pipeline, group, groups: () => [ic / 32, oc / 16] });
    this.used.push(place);
    return out;
  }

  /** Sends steps to the chip in one go; `after` may add to them. */
  submit(steps, n, after = null) {
    const encoder = this.device.createCommandEncoder();
    const pass = encoder.beginComputePass();
    for (const { pipeline, group, groups } of steps) {
      pass.setPipeline(pipeline);
      pass.setBindGroup(0, group);
      pass.dispatchWorkgroups(...groups(n).map(Math.ceil));
    }
    pass.end();
    if (after) after(encoder);
    this.device.queue.submit([encoder.finish()]);
  }

  /**
   * Runs the first `count` positions written to `input` ([position][point][feature], points of a
   * board of this size) and `added` ([position][channel]). Resolves with (i, take): take gets the
   * rows of each head for position i, in the order of the file.
   */
  async run(count, size) {
    if (this.lost) throw new Error(this.lost);
    const { device } = this;
    const { queue } = device;
    const area = size * size;
    const n = { batch: count, area, tiles: Math.ceil(size / 4) };
    queue.writeBuffer(this.board, 0, new Uint32Array([size, area, n.tiles, count]));
    queue.writeBuffer(this.told, 0, this.input, 0, count * area * this.inputs);
    queue.writeBuffer(this.plus, 0, this.added, 0, count * this.channels);
    let before = null;
    for (let i = 0; i < this.steps.length; i += SLICE) {
      const last = i + SLICE >= this.steps.length;
      this.submit(this.steps.slice(i, i + SLICE), n, last && ((encoder) => encoder.copyBufferToBuffer(this.answers, 0, this.back, 0, this.back.size)));
      const done = queue.onSubmittedWorkDone();
      /* one slice at work and one waiting: an iPhone that gets more at once can stop answering */
      await before;
      before = done;
    }
    await this.back.mapAsync(READ);
    const all = this.back.getMappedRange();
    const rows = this.heads.map((oc, h) => new Float32Array(all.slice(this.places[h], this.places[h] + 4 * count * area * oc)));
    this.back.unmap();
    return (i, take) => rows.forEach((r, h) => take(r.subarray(i * area * this.heads[h], (i + 1) * area * this.heads[h])));
  }

  close() {
    this.device.destroy();
  }
}

function join(a, b) {
  const both = new Float32Array(a.length + b.length);
  both.set(a);
  both.set(b, a.length);
  return both;
}
