/**
 * The one board everything happens on.
 *
 * The app has a single scene: a flat board with real stones on it. Screens are camera positions over
 * that board, so moving between them is a camera move, not a page change. Nothing is drawn unless
 * something changed: when the last tween ends, the last frame stays and the GPU sleeps.
 */
const RADIUS = 0.478;
const HALF_HEIGHT = 0.205;
/** How far the board goes on past its outer lines, and how thick it is. */
const MARGIN = 0.74;
const THICK = 1.5;

export const ease = {
  linear: (t) => t,
  in: (t) => t * t,
  out: (t) => 1 - (1 - t) * (1 - t) * (1 - t),
  inOut: (t) => (t < 0.5 ? 4 * t * t * t : 1 - Math.pow(-2 * t + 2, 3) / 2),
  drop: (t) => t * t * t,
};

const PLANE_VS = `#version 300 es
uniform mat4 view;
uniform vec4 area;
out vec2 at;
void main() {
  vec2 c = vec2(gl_VertexID & 1, gl_VertexID >> 1);
  at = mix(area.xy, area.zw, c);
  gl_Position = view * vec4(at, 0.0, 1.0);
}`;

/* Lines are drawn from their distance, so they stay even at any angle and never shimmer. */
const PLANE_FS = `#version 300 es
precision highp float;
in vec2 at;
uniform vec3 room, wood, ink;
uniform float size, fade, grain;
uniform vec3 eye;
uniform vec2 reach;
out vec4 color;
float line(float d, float w, float px) {
  return clamp((w - d) / px + 0.5, 0.0, 1.0) * min(1.0, 2.0 * w / px + 0.15);
}
float hash(float n) { return fract(sin(n * 127.1) * 43758.5453); }
float noise(float x) {
  float i = floor(x), f = fract(x);
  return mix(hash(i), hash(i + 1.0), f * f * (3.0 - 2.0 * f));
}
void main() {
  vec2 px = fwidth(at);
  float n = size - 1.0;
  vec2 g = clamp(floor(at + 0.5), 0.0, n);
  vec2 d = abs(at - g);
  float over = 0.02;
  bool insideX = at.x > -over && at.x < n + over;
  bool insideY = at.y > -over && at.y < n + over;
  vec2 edge = vec2(g.x == 0.0 || g.x == n, g.y == 0.0 || g.y == n);
  float a = 0.0;
  if (insideY) a = max(a, line(d.x, mix(0.016, 0.03, edge.x), px.x));
  if (insideX) a = max(a, line(d.y, mix(0.016, 0.03, edge.y), px.y));
  float first = size > 11.0 ? 3.0 : 2.0;
  vec2 s = vec2(first, n - first);
  vec2 star = vec2(abs(at.x - n * 0.5) < 1.0 && size > 13.0 ? n * 0.5 : at.x < n * 0.5 ? s.x : s.y,
                   abs(at.y - n * 0.5) < 1.0 && size > 13.0 ? n * 0.5 : at.y < n * 0.5 ? s.x : s.y);
  if (abs(at.x - n * 0.5) < 1.0 && abs(at.y - n * 0.5) < 1.0) star = vec2(n * 0.5);
  float r = distance(at, star);
  a = max(a, clamp((0.095 - r) / max(px.x, px.y) + 0.5, 0.0, 1.0));
  float far = smoothstep(reach.x, reach.y, distance(at, eye.xy));
  a *= 1.0 - far;
  /* straight grain from top to bottom, wandering a little */
  float along = at.x + 0.3 * sin(at.y * 0.17 + 1.3) + 0.05 * sin(at.y * 0.8);
  float rough = noise(along * 1.9) * 0.5 + noise(along * 6.3) * 0.32 * clamp(1.7 - px.x * 12.0, 0.0, 1.0)
      + noise(along * 17.0) * 0.18 * clamp(1.6 - px.x * 26.0, 0.0, 1.0);
  vec3 board = wood * (1.0 + grain * (rough - 0.45));
  vec2 out2 = max(-${MARGIN.toFixed(2)} - at, at - n - ${MARGIN.toFixed(2)});
  float rim = max(out2.x, out2.y), rx = max(px.x, px.y);
  board *= 1.0 + grain * 1.6 * smoothstep(-0.09 - rx, -0.05, rim);
  vec3 lit = mix(mix(board, ink, a * fade), room, far * 0.86);
  color = vec4(mix(lit, room, clamp(rim / rx + 0.5, 0.0, 1.0)), 1.0);
}`;

/* The sides of the board, where the camera can see them. */
const SIDE_VS = `#version 300 es
uniform mat4 view;
uniform vec4 edge;
out vec2 at;
void main() {
  vec2 c = vec2(gl_VertexID & 1, gl_VertexID >> 1);
  at = vec2(c.x * distance(edge.xy, edge.zw), c.y);
  gl_Position = view * vec4(mix(edge.xy, edge.zw, c.x), -c.y * ${THICK.toFixed(2)}, 1.0);
}`;
const SIDE_FS = `#version 300 es
precision highp float;
in vec2 at;
uniform vec3 room, wood;
uniform float shade;
out vec4 color;
void main() {
  color = vec4(mix(wood * shade, room, at.y * 0.55), 1.0);
}`;

const SHADOW_VS = `#version 300 es
uniform mat4 view;
uniform vec3 light;
in vec4 stone;
in vec4 look;
out vec2 at;
flat out float blur;
flat out float dark;
void main() {
  vec2 c = vec2(gl_VertexID & 1, gl_VertexID >> 1) * 2.0 - 1.0;
  float lift = stone.z + ${HALF_HEIGHT.toFixed(3)} * 0.9;
  vec2 centre = stone.xy - light.xy / light.z * lift;
  blur = 0.16 + stone.z * 0.35;
  float r = ${RADIUS.toFixed(3)} * look.y;
  at = c * (r + blur) / r;
  dark = look.z / (1.0 + stone.z * 1.6);
  gl_Position = view * vec4(centre + c * (r + blur), 0.001, 1.0);
}`;
const SHADOW_FS = `#version 300 es
precision highp float;
in vec2 at;
flat in float blur;
flat in float dark;
uniform float strength;
out vec4 color;
void main() {
  float r = length(at);
  float s = blur / ${RADIUS.toFixed(3)};
  float a = 1.0 - smoothstep(1.0 - s * 0.8, 1.0 + s * 0.8, r);
  color = vec4(0.0, 0.0, 0.0, a * dark * strength);
}`;

const STONE_VS = `#version 300 es
uniform mat4 view;
uniform vec3 eye, right, up;
in vec4 stone;
in vec4 look;
in vec3 axis;
out vec3 at;
flat out vec3 centre;
flat out vec4 kind;
flat out vec3 pole;
void main() {
  vec2 c = vec2(gl_VertexID & 1, gl_VertexID >> 1) * 2.0 - 1.0;
  centre = vec3(stone.xy, stone.z + ${HALF_HEIGHT.toFixed(3)} * look.y);
  at = centre + (right * c.x + up * c.y) * ${RADIUS.toFixed(3)} * look.y * 1.12;
  kind = look;
  pole = axis;
  gl_Position = view * vec4(at, 1.0);
}`;
const STONE_FS = `#version 300 es
precision highp float;
in vec3 at;
flat in vec3 centre;
flat in vec4 kind;
flat in vec3 pole;
uniform vec3 eye, light;
uniform vec3 dark, pale, rim;
out vec4 color;
void main() {
  float a = ${RADIUS.toFixed(3)} * kind.y, c = ${HALF_HEIGHT.toFixed(3)} * kind.y;
  float k = 1.0 / (c * c) - 1.0 / (a * a), ia = 1.0 / (a * a);
  vec3 o = eye - centre, d = normalize(at - eye);
  float du = dot(d, pole), ou = dot(o, pole);
  float A = ia + k * du * du;
  float B = dot(o, d) * ia + k * ou * du;
  float C = dot(o, o) * ia + k * ou * ou - 1.0;
  float disc = (B * B - A * C) / A;
  float cover = clamp(disc / max(fwidth(disc), 1e-5) + 0.5, 0.0, 1.0);
  if (cover <= 0.0) discard;
  float t = (-B - sqrt(max(disc * A, 0.0))) / A;
  vec3 p = o + d * t;
  vec3 n = normalize(p * ia + pole * dot(p, pole) * k);
  float l = dot(n, light);
  vec3 h = normalize(light - d);
  float s = max(dot(n, h), 0.0);
  float edge = pow(1.0 - max(dot(n, -d), 0.0), 3.0);
  vec3 col;
  if (kind.x < 1.5) {
    col = dark * (0.7 + 0.5 * max(l, 0.0)) + vec3(0.17) * pow(s, 14.0) + vec3(0.10) * pow(s, 70.0)
        + rim * edge;
  } else {
    float turn = kind.w * 6.283;
    float grain = sin((p.x * cos(turn) + p.y * sin(turn)) / kind.y * 46.0 + p.x * 9.0);
    float fine = clamp(1.6 - fwidth(p.x) * 60.0, 0.0, 1.0);
    col = pale * (0.70 + 0.30 * smoothstep(-0.35, 0.95, l)) - grain * 0.011 * fine
        + vec3(0.10) * pow(s, 60.0) - vec3(0.10) * edge;
  }
  color = vec4(col, cover * kind.z);
}`;

const THEMES = {
  /* a board under a lamp in a dark room */
  evening: {
    room: [0.114, 0.082, 0.055], wood: [0.79, 0.6, 0.335], ink: [0.13, 0.085, 0.035], grain: 0.11, shadow: 0.5,
    dark: [0.062, 0.062, 0.066], pale: [0.955, 0.935, 0.885], rim: [0.05, 0.045, 0.04],
  },
  /* one flat colour, easy to read in the sun */
  day: {
    room: [0.89, 0.706, 0.361], wood: [0.89, 0.706, 0.361], ink: [0.12, 0.085, 0.03], grain: 0, shadow: 0.42,
    dark: [0.085, 0.088, 0.095], pale: [0.985, 0.97, 0.925], rim: [0.02, 0.02, 0.02],
  },
};

function program(gl, vs, fs) {
  const p = gl.createProgram();
  for (const [type, source] of [[gl.VERTEX_SHADER, vs], [gl.FRAGMENT_SHADER, fs]]) {
    const s = gl.createShader(type);
    gl.shaderSource(s, source);
    gl.compileShader(s);
    if (!gl.getShaderParameter(s, gl.COMPILE_STATUS)) throw new Error(gl.getShaderInfoLog(s));
    gl.attachShader(p, s);
  }
  gl.bindAttribLocation(p, 0, 'stone');
  gl.bindAttribLocation(p, 1, 'look');
  gl.bindAttribLocation(p, 2, 'axis');
  gl.linkProgram(p);
  const names = {};
  const count = gl.getProgramParameter(p, gl.ACTIVE_UNIFORMS);
  for (let i = 0; i < count; i++) {
    const { name } = gl.getActiveUniform(p, i);
    names[name] = gl.getUniformLocation(p, name);
  }
  return { p, u: names };
}

const sub = (a, b) => [a[0] - b[0], a[1] - b[1], a[2] - b[2]];
const cross = (a, b) => [
  a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0],
];
const dot = (a, b) => a[0] * b[0] + a[1] * b[1] + a[2] * b[2];
const unit = (a) => {
  const l = Math.hypot(a[0], a[1], a[2]);
  return [a[0] / l, a[1] / l, a[2] / l];
};

/**
 * The screen being shown. What a screen was still waiting for when it was left never comes, so its
 * unfinished business ends there instead of reaching into the next screen.
 */
export const scene = { id: 0 };
export const here = (resolve) => {
  const { id } = scene;
  return (value) => id === scene.id && resolve(value);
};

export class Stage {
  constructor(glCanvas, inkCanvas) {
    this.canvas = glCanvas;
    this.inkCanvas = inkCanvas;
    this.ink = inkCanvas.getContext('2d');
    this.size = 19;
    this.stones = [];
    this.at = new Map();
    this.marks = [];
    this.ghost = null;
    this.tweens = new Set();
    this.theme = THEMES.evening;
    /* Where the camera looks. span: board lines across the screen; tilt and turn in degrees;
       cx, cy: where on the screen (0..1) the looked-at point sits. */
    this.camera = { x: 9, y: 9, span: 20.4, tilt: 0, turn: 0, cx: 0.5, cy: 0.42, lines: 1 };
    this.frames = 0;
    this.pending = false;
    this.setup();
    glCanvas.addEventListener('webglcontextlost', (e) => e.preventDefault());
    glCanvas.addEventListener('webglcontextrestored', () => {
      this.setup();
      this.dirty();
    });
  }

  setup() {
    const gl = this.canvas.getContext('webgl2', {
      alpha: false, antialias: false, depth: false, stencil: false,
      powerPreference: 'low-power', preserveDrawingBuffer: false,
    });
    if (!gl) throw new Error('This phone has no WebGL 2.');
    this.gl = gl;
    this.plane = program(gl, PLANE_VS, PLANE_FS);
    this.side = program(gl, SIDE_VS, SIDE_FS);
    this.shadow = program(gl, SHADOW_VS, SHADOW_FS);
    this.stone = program(gl, STONE_VS, STONE_FS);
    this.empty = gl.createVertexArray();
    this.vao = gl.createVertexArray();
    this.buffer = gl.createBuffer();
    gl.bindVertexArray(this.vao);
    gl.bindBuffer(gl.ARRAY_BUFFER, this.buffer);
    [[0, 4, 0], [1, 4, 16], [2, 3, 32]].forEach(([i, n, offset]) => {
      gl.enableVertexAttribArray(i);
      gl.vertexAttribPointer(i, n, gl.FLOAT, false, 44, offset);
      gl.vertexAttribDivisor(i, 1);
    });
    gl.bindVertexArray(null);
    this.data = new Float32Array(0);
  }

  setTheme(name) {
    this.theme = THEMES[name];
    this.dirty();
  }

  resize(width, height, ratio) {
    this.width = width;
    this.height = height;
    this.ratio = ratio;
    for (const c of [this.canvas, this.inkCanvas]) {
      c.width = Math.round(width * ratio);
      c.height = Math.round(height * ratio);
    }
    this.dirty();
  }

  /* ---- time ---- */

  dirty() {
    if (this.pending) return;
    this.pending = true;
    requestAnimationFrame((now) => this.frame(now));
  }

  frame(now) {
    this.pending = false;
    for (const t of [...this.tweens]) {
      if (t.start === null) t.start = now;
      const k = Math.min(1, Math.max(0, (now - t.start - t.delay) / t.length));
      if (now - t.start >= t.delay) t.step(t.ease(k), k);
      if (k >= 1) {
        this.tweens.delete(t);
        t.done();
      }
    }
    this.draw();
    if (this.tweens.size) this.dirty();
  }

  /** Runs step(eased 0..1) over a time; resolves at the end. */
  tween(length, step, { curve = ease.out, delay = 0, camera = false } = {}) {
    if (camera) this.letGo();
    if (this.still) {
      step(1, 1);
      this.dirty();
      return Promise.resolve();
    }
    return new Promise((resolve) => {
      const done = here(resolve);
      const tween = { start: null, delay, length: Math.max(1, length), step, ease: curve, done };
      this.tweens.add(tween);
      if (camera) this.cameraMove = tween;
      this.dirty();
    });
  }

  /** The camera is free for the next move; whoever waited for the last one goes on. */
  letGo() {
    if (this.cameraMove && this.tweens.delete(this.cameraMove)) this.cameraMove.done();
    this.cameraMove = null;
  }

  wait(ms) {
    return this.still ? Promise.resolve() : new Promise((resolve) => setTimeout(here(resolve), ms));
  }

  /** Moves the camera. The straight distance is covered in one ease, all axes together. */
  look(to, length = 900, curve = ease.inOut) {
    const from = { ...this.camera };
    if (length === 0) {
      this.letGo();
      Object.assign(this.camera, to);
      this.dirty();
      return Promise.resolve();
    }
    const keys = Object.keys(to);
    return this.tween(length, (k) => {
      for (const key of keys) {
        this.camera[key] =
          key === 'span'
            ? from.span * Math.pow(to.span / from.span, k)
            : from[key] + (to[key] - from[key]) * k;
      }
    }, { curve, camera: true });
  }

  /* ---- camera ---- */

  matrices(camera = this.camera) {
    const { x, y, span, tilt, turn, cx, cy } = camera;
    const aspect = this.height / this.width;
    const tan = Math.tan((17 * Math.PI) / 180);
    const far = span / 2 / tan;
    const a = (tilt * Math.PI) / 180;
    const b = (turn * Math.PI) / 180;
    /* back: from the target towards the viewer, along the board */
    const back = [-Math.sin(b), Math.cos(b)];
    const eye = [
      x + back[0] * Math.sin(a) * far, y + back[1] * Math.sin(a) * far, Math.cos(a) * far,
    ];
    const forward = unit(sub([x, y, 0], eye));
    const right = [Math.cos(b), Math.sin(b), 0];
    const up = unit(cross(right, forward));
    if (dot(up, [-back[0], -back[1], 0.0001]) < 0) for (let i = 0; i < 3; i++) up[i] = -up[i];
    const shiftX = cx * 2 - 1;
    const shiftY = 1 - cy * 2;
    const near = 0.1;
    const zf = 400;
    const sx = 1 / tan;
    const sy = 1 / (tan * aspect);
    const z1 = -(zf + near) / (zf - near);
    const z2 = (-2 * zf * near) / (zf - near);
    const f = forward;
    /* clip.w is the depth along the view; the shift moves the target to (cx, cy) */
    const row = (v) => [v[0], v[1], v[2], -dot(v, eye)];
    const R = row(right);
    const U = row(up);
    const F = row(f);
    const m = new Float32Array(16);
    for (let i = 0; i < 4; i++) {
      m[i * 4] = R[i] * sx + F[i] * shiftX;
      m[i * 4 + 1] = U[i] * sy + F[i] * shiftY;
      m[i * 4 + 2] = -F[i] * z1 + (i === 3 ? z2 : 0);
      m[i * 4 + 3] = F[i];
    }
    return { m, eye, right, up, forward, sx, sy, shiftX, shiftY };
  }

  /** Board position (in lines, may be fractional) to screen pixels. */
  project(bx, by, bz = 0, view = this.view) {
    const { m } = view;
    const v = [0, 1, 3].map((r) => m[r] * bx + m[4 + r] * by + m[8 + r] * bz + m[12 + r]);
    return {
      x: ((v[0] / v[2]) * 0.5 + 0.5) * this.width,
      y: (0.5 - (v[1] / v[2]) * 0.5) * this.height,
      scale: ((view.sx / v[2]) * this.width) / 2,
    };
  }

  /** Screen pixels to a board position in lines. */
  unproject(px, py) {
    const { eye, right, up, forward, sx, sy, shiftX, shiftY } = this.view;
    const a = ((px / this.width) * 2 - 1 - shiftX) / sx;
    const b = (1 - (py / this.height) * 2 - shiftY) / sy;
    const d = [0, 1, 2].map((i) => forward[i] + right[i] * a + up[i] * b);
    const t = -eye[2] / d[2];
    return { x: eye[0] + d[0] * t, y: eye[1] + d[1] * t };
  }

  /* ---- drawing ---- */

  draw() {
    const gl = this.gl;
    if (!this.width || gl.isContextLost()) return;
    this.frames++;
    const view = (this.view = this.matrices());
    const { theme } = this;
    const light = unit([-0.42, -0.62, 1.0]);
    gl.viewport(0, 0, this.canvas.width, this.canvas.height);
    gl.clearColor(...theme.room, 1);
    gl.clear(gl.COLOR_BUFFER_BIT);
    gl.disable(gl.BLEND);

    gl.bindVertexArray(this.empty);
    if (theme.grain) this.sides(view, theme);
    const { p, u } = this.plane;
    gl.useProgram(p);
    gl.uniformMatrix4fv(u.view, false, view.m);
    gl.uniform4f(u.area, -1, -1, this.size, this.size);
    for (const name of ['room', 'wood']) gl.uniform3fv(u[name], theme[name]);
    gl.uniform1f(u.grain, theme.grain);
    gl.uniform3fv(u.ink, theme.ink);
    gl.uniform1f(u.size, this.size);
    gl.uniform1f(u.fade, this.camera.lines);
    gl.uniform3fv(u.eye, view.eye);
    const reach = Math.hypot(view.eye[0] - this.camera.x, view.eye[1] - this.camera.y);
    const tilted = this.camera.tilt > 20;
    gl.uniform2f(u.reach, tilted ? reach + 6 : 900, tilted ? reach + 17 : 1000);
    gl.drawArrays(gl.TRIANGLE_STRIP, 0, 4);

    const all = this.ghost ? [...this.stones, this.ghost] : this.stones.slice();
    if (all.length) {
      const f = view.forward;
      all.sort((s, t) =>
        (t.x - s.x) * f[0] + (t.y - s.y) * f[1] + (t.z - s.z) * f[2]);
      if (this.data.length < all.length * 11) this.data = new Float32Array(all.length * 11 + 220);
      all.forEach((s, i) => {
        this.data.set([s.x, s.y, s.z, 0, s.colour, s.scale, s.alpha, s.seed, ...s.axis], i * 11);
      });
      gl.bindVertexArray(this.vao);
      gl.bindBuffer(gl.ARRAY_BUFFER, this.buffer);
      gl.bufferData(gl.ARRAY_BUFFER, this.data, gl.DYNAMIC_DRAW);
      gl.enable(gl.BLEND);
      gl.blendFunc(gl.SRC_ALPHA, gl.ONE_MINUS_SRC_ALPHA);
      gl.useProgram(this.shadow.p);
      gl.uniformMatrix4fv(this.shadow.u.view, false, view.m);
      gl.uniform3fv(this.shadow.u.light, light);
      gl.uniform1f(this.shadow.u.strength, theme.shadow);
      gl.drawArraysInstanced(gl.TRIANGLE_STRIP, 0, 4, all.length);
      const s = this.stone;
      gl.useProgram(s.p);
      gl.uniformMatrix4fv(s.u.view, false, view.m);
      for (const name of ['eye', 'right', 'up']) gl.uniform3fv(s.u[name], view[name]);
      gl.uniform3fv(s.u.light, light);
      for (const name of ['dark', 'pale', 'rim']) gl.uniform3fv(s.u[name], theme[name]);
      gl.drawArraysInstanced(gl.TRIANGLE_STRIP, 0, 4, all.length);
    }
    gl.bindVertexArray(null);

    const ink = this.ink;
    ink.setTransform(this.ratio, 0, 0, this.ratio, 0, 0);
    if (this.inked) ink.clearRect(0, 0, this.width, this.height);
    this.inked = this.marks.length > 0;
    for (const mark of this.marks) mark(ink, this);
  }

  /** The two sides of the board that face the camera. */
  sides(view, theme) {
    const { gl } = this;
    const { p, u } = this.side;
    const lo = -MARGIN;
    const hi = this.size - 1 + MARGIN;
    const [x, y] = view.eye;
    gl.useProgram(p);
    gl.uniformMatrix4fv(u.view, false, view.m);
    for (const name of ['room', 'wood']) gl.uniform3fv(u[name], theme[name]);
    for (const [seen, edge, shade] of [
      [y > hi, [lo, hi, hi, hi], 0.62], [y < lo, [lo, lo, hi, lo], 0.62],
      [x > hi, [hi, lo, hi, hi], 0.46], [x < lo, [lo, lo, lo, hi], 0.46],
    ]) {
      if (!seen) continue;
      gl.uniform4f(u.edge, ...edge);
      gl.uniform1f(u.shade, shade);
      gl.drawArrays(gl.TRIANGLE_STRIP, 0, 4);
    }
  }

  /* ---- stones ---- */

  make(point, colour, more = {}) {
    return {
      point, x: point % this.size, y: Math.floor(point / this.size), z: 0, colour, scale: 1,
      alpha: 1, axis: [0, 0, 1], seed: ((point * 7919) % 97) / 97, ...more,
    };
  }

  /** Puts a stone on the board. It falls from a hand's height; `landed` runs as it touches down. */
  place(point, colour, { animate = true, landed = null, from = 1.7, length = 130 } = {}) {
    const stone = this.make(point, colour);
    this.at.set(point, stone);
    this.stones.push(stone);
    if (!animate) {
      this.dirty();
      if (landed) landed();
      return Promise.resolve(stone);
    }
    stone.z = from;
    stone.alpha = 0;
    return this.tween(length, (k, t) => {
      stone.z = from * (1 - k);
      stone.alpha = Math.min(1, t * 3);
    }, { curve: ease.in }).then(() => {
      if (landed) landed();
      return stone;
    });
  }

  drop(stone) {
    const i = this.stones.indexOf(stone);
    if (i >= 0) this.stones.splice(i, 1);
    if (this.at.get(stone.point) === stone) this.at.delete(stone.point);
  }

  /** Lifts captured stones off, nearest to the capturing stone first, towards `side` (-1 up). */
  capture(points, by, side = 1) {
    const bx = by % this.size;
    const byy = Math.floor(by / this.size);
    return Promise.all(points.map((p) => {
      const s = this.at.get(p);
      if (!s) return null;
      this.at.delete(p);
      const d = Math.hypot(s.x - bx, s.y - byy);
      const { x, y } = s;
      const away = (x - bx) * 0.25;
      return this.tween(420, (k, t) => {
        s.z = 3.2 * Math.sin(Math.min(1, t * 1.1) * Math.PI * 0.5);
        s.x = x + away * k;
        s.y = y + side * 7 * k * k;
        s.alpha = t < 0.55 ? 1 : 1 - (t - 0.55) / 0.45;
      }, { curve: ease.in, delay: 40 + d * 28 }).then(() => this.drop(s));
    }));
  }

  /** Makes the board show exactly these stones, without animation. */
  show(stones, size = this.size) {
    if (size !== this.size) {
      this.size = size;
      this.stones = [];
      this.at.clear();
    }
    for (const s of this.stones.slice()) {
      if (this.at.get(s.point) !== s || stones[s.point] !== s.colour) this.drop(s);
      else Object.assign(s, this.make(s.point, s.colour));
    }
    stones.forEach((c, p) => {
      if (c && !this.at.has(p)) this.place(p, c, { animate: false });
    });
    this.dirty();
  }

  /** Sweeps all stones off: they lift a little and slide out over the near edge. */
  sweep(length = 420) {
    const all = this.stones.slice();
    this.at.clear();
    const b = (this.camera.turn * Math.PI) / 180;
    const back = [-Math.sin(b), Math.cos(b)];
    return Promise.all(all.map((s) => {
      const { x, y } = s;
      const depth = (x - this.camera.x) * back[0] + (y - this.camera.y) * back[1];
      return this.tween(length, (k, t) => {
        s.z = 0.5 * Math.sin(Math.min(1, t * 2) * Math.PI * 0.5);
        s.x = x + back[0] * 9 * k;
        s.y = y + back[1] * 9 * k;
        s.alpha = t < 0.5 ? 1 : 2 - 2 * t;
      }, { curve: ease.in, delay: Math.max(0, 6 - depth) * 12 }).then(() => this.drop(s));
    }));
  }

  /** Lays stones out one after another in a quick, uneven rhythm, like a hand setting a problem. */
  async deal(stones, { total = 520, landed = null } = {}) {
    const points = [];
    stones.forEach((c, p) => c && points.push(p));
    if (!points.length) return;
    const cx = points.reduce((s, p) => s + (p % this.size), 0) / points.length;
    const cy = points.reduce((s, p) => s + Math.floor(p / this.size), 0) / points.length;
    points.sort((a, b) =>
      Math.hypot((a % this.size) - cx, Math.floor(a / this.size) - cy)
      - Math.hypot((b % this.size) - cx, Math.floor(b / this.size) - cy));
    const step = Math.min(34, total / points.length);
    const jobs = points.map((p, i) => {
      const stone = this.make(p, stones[p], { z: 1.3, alpha: 0 });
      this.at.set(p, stone);
      this.stones.push(stone);
      return this.tween(150, (k, t) => {
        stone.z = 1.3 * (1 - k);
        stone.alpha = Math.min(1, t * 3);
      }, { curve: ease.in, delay: i * step }).then(() => landed && landed(i, points.length));
    });
    await Promise.all(jobs);
  }
}
