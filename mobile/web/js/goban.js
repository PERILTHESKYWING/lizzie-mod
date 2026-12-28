import { BLACK, PASS, WHITE } from './board.js';
import { RANKS, hsb, rankOf, visitsText } from './colours.js';

/**
 * The board, drawn the way Lizzie's BoardRenderer draws it: the same wood and stones, the same
 * candidate discs. Two fingers zoom and move it; one finger aims, and the stone goes down where the
 * finger leaves the board.
 */

const STARS = {
  19: [3, 9, 15], 13: [3, 6, 9], 9: [2, 4, 6],
};
const LETTERS = 'ABCDEFGHJKLMNOPQRST';
const DISC = '600 10px "Open Sans", sans-serif';
const FONT = (px, weight = 400) => `${weight} ${px}px system-ui, sans-serif`;
/** Smallest square, in points of the screen, whose disc still holds this many rows of numbers. */
const ROWS = [[31, 3], [24, 2], [0, 1]];

export class Goban {
  /**
   * @param onTap (point, quick): a finger left the board there; quick when it came and went at once
   * @param canAim (point): whether a stone may go there now
   */
  constructor(canvas, { onTap, canAim }) {
    Object.assign(this, { canvas, onTap, canAim });
    this.ctx = canvas.getContext('2d');
    this.images = null;
    this.zoom = 1;
    this.panX = 0;
    this.panY = 0;
    this.aim = null;
    this.view = null;
    this.asked = false;
    this.wood = document.createElement('canvas');
    this.woodKey = '';
    this.pictures = new Map();
    this.touch();
  }

  /** Uses the pictures of one of Lizzie's themes. */
  dress(theme) {
    this.images = theme;
    this.woodKey = '';
    this.pictures.clear();
    this.draw();
  }

  /**
   * What to show: {node, size, coords, numbers, moves (candidates), label, next, line (a variation:
   * points), territory (who owns each point), ghost (a stone waiting for the second tap), over (draws a training
   * tool's marks)}.
   */
  show(view) {
    if (this.view && this.view.size !== view.size) this.unzoom();
    this.view = view;
    this.draw();
  }

  unzoom() {
    this.zoom = 1;
    this.panX = this.panY = 0;
  }

  /** Paints before the next frame, however often it is asked to. */
  draw() {
    if (this.asked) return;
    this.asked = true;
    requestAnimationFrame(() => {
      this.asked = false;
      this.paint();
    });
  }

  measure() {
    const { canvas, view } = this;
    const dpr = Math.min(window.devicePixelRatio || 1, 3);
    const side = Math.round(canvas.clientWidth * dpr);
    if (canvas.width !== side) canvas.width = canvas.height = side;
    const full = side * this.zoom;
    /* on a small board half a stone needs more: a stone on the first line stays off the edge and off the coordinates */
    const margin = Math.floor(full * (view.size < 13
      ? (0.5 + (view.coords ? 0.036 : 0.004) * (view.size - 1)) / view.size
      : ((view.coords ? 0.055 : 0.032) * 19) / view.size));
    const square = (full - 2 * margin) / (view.size - 1);
    this.dpr = dpr;
    this.side = side;
    this.full = full;
    this.square = square;
    this.margin = margin;
    this.radius = square / 2 - Math.max(0.5, square / 60);
    const most = full - side;
    this.panX = Math.max(0, Math.min(most, this.panX));
    this.panY = Math.max(0, Math.min(most, this.panY));
  }

  x(point) {
    return this.margin + (point % this.view.size) * this.square - this.panX;
  }

  y(point) {
    return this.margin + Math.floor(point / this.view.size) * this.square - this.panY;
  }

  paint() {
    const { ctx, view, images } = this;
    if (!view || !images || !this.canvas.clientWidth) return;
    this.measure();
    this.paintWood();
    ctx.drawImage(this.wood, 0, 0);
    const { node } = view;
    const line = view.line || [];
    let { stones } = node.board;
    const numbers = new Map();
    if (line.length) {
      const board = node.board.copy();
      let colour = node.toMove;
      line.forEach((p, i) => {
        if (p !== PASS && board.play(p, colour) !== null) numbers.set(p, i + 1);
        colour = 3 - colour;
      });
      stones = board.stones;
    }
    this.paintStones(stones);
    if (view.territory && !line.length) this.paintTerritory(view.territory, stones);
    if (line.length) {
      for (const [p, n] of numbers) {
        if (stones[p]) this.paintNumber(p, n, stones[p], n === line.length);
      }
      return this.paintAim();
    }
    if (view.numbers && !view.over) this.paintNumbers(stones);
    if (node.marks && !view.over) this.paintMarks(node.marks, stones);
    if (node.move && node.move.point !== PASS && (!view.numbers || view.over)) this.paintLast(node, !view.over);
    const shown = view.moves || [];
    if (shown.length) this.paintCandidates(shown, stones);
    if (view.next) this.paintNext(view.next, shown);
    /* last, so no ring or neighbour runs through a number */
    for (const [i, m] of shown.entries()) {
      if (this.weighty(m, i) && i < 9) this.order(i + 1, this.x(m.point) + this.square * 0.41, this.y(m.point) - this.square * 0.42);
    }
    if (view.over) view.over(this);
    return this.paintAim();
  }

  /* ---- the board itself ---- */

  paintWood() {
    const { side, full, square, margin, panX, panY, view, dpr } = this;
    const key = [side, full, view.size, view.coords, Math.round(panX), Math.round(panY)].join();
    if (key === this.woodKey) return;
    this.woodKey = key;
    const { wood } = this;
    if (wood.width !== side) wood.width = wood.height = side;
    const c = wood.getContext('2d');
    c.setTransform(1, 0, 0, 1, 0, 0);
    c.imageSmoothingQuality = 'high';
    c.drawImage(this.images.board, -panX, -panY, full, full);
    if (this.images.falloff) {
      const dim = c.createLinearGradient(-panX, -panY, full - panX, full - panY);
      dim.addColorStop(0, 'rgba(30,18,6,0)');
      dim.addColorStop(1, `rgba(30,18,6,${this.images.falloff})`);
      c.fillStyle = dim;
      c.fillRect(0, 0, side, side);
    }
    /* the bare wood lies under every disc, so no line shows through the numbers */
    this.bare ||= document.createElement('canvas');
    if (this.bare.width !== side) this.bare.width = this.bare.height = side;
    this.bare.getContext('2d').drawImage(wood, 0, 0);
    const span = full - 2 * margin;
    const thin = Math.max(1, Math.round(span / 750));
    const thick = Math.max(2, Math.round(span / 481));
    c.fillStyle = '#000';
    for (let i = 0; i < view.size; i++) {
      const w = i === 0 || i === view.size - 1 ? thick : thin;
      const at = Math.round(margin + i * square - w / 2);
      c.fillRect(Math.round(margin - thick / 2 - panX), at - Math.round(panY), Math.round(span + thick), w);
      c.fillRect(at - Math.round(panX), Math.round(margin - thick / 2 - panY), w, Math.round(span + thick));
    }
    const stars = STARS[view.size] || [];
    for (const sx of stars) {
      for (const sy of stars) {
        if (view.size !== 19 && (sx === stars[1]) !== (sy === stars[1])) continue;
        c.beginPath();
        c.arc(margin + sx * square - panX, margin + sy * square - panY, full * 0.0068, 0, 7);
        c.fill();
      }
    }
    if (!view.coords) return;
    const px = Math.min(square * 0.56, 15 * dpr);
    c.font = FONT(px, 500);
    c.textAlign = 'center';
    c.textBaseline = 'middle';
    const near = Math.min(margin * 0.31, (margin - square / 2) * 0.56);
    for (let i = 0; i < view.size; i++) {
      const x = margin + i * square - panX;
      const y = margin + i * square - panY;
      const number = String(view.size - i);
      c.fillText(LETTERS[i], x, near - panY);
      c.fillText(LETTERS[i], x, full - near - panY);
      c.fillText(number, near - panX, y);
      c.fillText(number, full - near - panX, y);
    }
  }

  /** A picture made once for this size of stone. */
  picture(key, size, make) {
    const name = `${key}/${size}`;
    let p = this.pictures.get(name);
    if (!p) {
      if (this.pictures.size > 120) this.pictures.clear();
      p = document.createElement('canvas');
      p.width = p.height = size;
      make(p.getContext('2d'), size);
      this.pictures.set(name, p);
    }
    return p;
  }

  paintStones(stones) {
    const { ctx, radius } = this;
    const size = Math.ceil(radius * 2) + 1;
    const shade = Math.ceil(radius * 3.2);
    const shadow = this.picture('shadow', shade, (c) => {
      /* Lizzie's three soft shadows, falling to the lower right */
      const m = shade / 2;
      const ring = (dx, r, stops) => {
        const g = c.createRadialGradient(m + dx, m + dx, 0, m + dx, m + dx, r);
        stops.forEach(([at, a]) => g.addColorStop(at, `rgba(0,0,0,${a})`));
        c.fillStyle = g;
        c.beginPath();
        c.arc(m + dx, m + dx, r, 0, 7);
        c.fill();
      };
      ring(radius * 0.1, radius * 1.4, [[0.5, 0], [0.8, 0.11], [1, 0]]);
      ring(0, radius * 1.17, [[0.3, 0.6], [1, 0]]);
      ring(radius * 0.17, radius * 1.14, [[0.5, 0.57], [1, 0]]);
    });
    const each = (draw) => stones.forEach((c, p) => {
      if (!c) return;
      const x = this.x(p);
      const y = this.y(p);
      if (x > -shade && y > -shade && x < this.side + shade && y < this.side + shade) draw(c, p, x, y);
    });
    each((c, p, x, y) => ctx.drawImage(shadow, x - shade / 2, y - shade / 2));
    each((c, p, x, y) => ctx.drawImage(this.stone(c, p, size), Math.round(x - size / 2), Math.round(y - size / 2)));
  }

  stone(colour, point, size) {
    const list = colour === BLACK ? this.images.black : this.images.white;
    const n = this.view.size;
    const v = (((point % n) * 7 + Math.floor(point / n) * 13) % list.length);
    return this.picture(`stone${colour}${v}`, size, (c) => {
      /* halving first keeps a big picture smooth in a small stone */
      let from = list[v];
      let w = from.width;
      while (w > size * 2) {
        const half = document.createElement('canvas');
        half.width = half.height = w >> 1;
        half.getContext('2d').drawImage(from, 0, 0, w >> 1, w >> 1);
        from = half;
        w >>= 1;
      }
      c.imageSmoothingQuality = 'high';
      c.drawImage(from, 0, 0, size, size);
    });
  }

  /* ---- marks on stones ---- */

  text(string, x, y, maxPx, maxWidth, colour, font = DISC) {
    const { ctx } = this;
    let px = maxPx;
    ctx.font = font.replace('10px', `${px}px`);
    const w = ctx.measureText(string).width;
    if (w > maxWidth) {
      px *= maxWidth / w;
      ctx.font = font.replace('10px', `${px}px`);
    }
    ctx.fillStyle = colour;
    ctx.textAlign = 'center';
    ctx.textBaseline = 'alphabetic';
    ctx.fillText(string, x, y + px * 0.36);
  }

  paintNumber(p, n, colour, last) {
    this.text(String(n), this.x(p), this.y(p), this.square * 0.62, this.square * 0.74,
      last ? (colour === BLACK ? '#ff4a4a' : '#cc0000') : colour === BLACK ? '#fff' : '#000', FONT(10, 500));
  }

  paintNumbers(stones) {
    const path = [];
    for (let n = this.view.node; n; n = n.parent) if (n.move && n.move.point !== PASS) path.push(n);
    const seen = new Set();
    path.forEach((n, i) => {
      const { point, colour } = n.move;
      if (seen.has(point) || stones[point] !== colour) return;
      seen.add(point);
      this.paintNumber(point, n.number, colour, i === 0);
    });
  }

  paintLast(node, graded) {
    const { ctx, square } = this;
    const { point, colour } = node.move;
    const rank = graded ? rankOf(node) : -1;
    const ink = colour === WHITE ? '#000' : '#fff';
    ctx.beginPath();
    ctx.arc(this.x(point), this.y(point), square * 0.22, 0, 7);
    if (rank >= 0) {
      ctx.fillStyle = RANKS[rank].colour;
      ctx.fill();
    }
    ctx.lineWidth = Math.max(1, square / (rank >= 0 ? 26 : 13));
    ctx.strokeStyle = ink;
    ctx.stroke();
  }

  paintMarks(marks, stones) {
    const { ctx, square } = this;
    for (const [key, m] of Object.entries(marks)) {
      const p = Number(key);
      const x = this.x(p);
      const y = this.y(p);
      const ink = stones[p] === BLACK ? '#fff' : '#000';
      if (m.label) {
        if (!stones[p]) this.patch(x, y, square * 0.42);
        this.text(m.label, x, y, square * 0.62, square * 0.8, ink, FONT(10, 600));
        continue;
      }
      const r = square * 0.27;
      ctx.beginPath();
      if (m.shape === 'CR') ctx.arc(x, y, r, 0, 7);
      else if (m.shape === 'SQ') ctx.rect(x - r * 0.9, y - r * 0.9, r * 1.8, r * 1.8);
      else if (m.shape === 'TR') {
        for (let i = 0; i < 3; i++) {
          const a = -Math.PI / 2 + (i * 2 * Math.PI) / 3;
          ctx.lineTo(x + Math.cos(a) * r * 1.15, y + Math.sin(a) * r * 1.15);
        }
        ctx.closePath();
      } else {
        ctx.moveTo(x - r * 0.8, y - r * 0.8);
        ctx.lineTo(x + r * 0.8, y + r * 0.8);
        ctx.moveTo(x + r * 0.8, y - r * 0.8);
        ctx.lineTo(x - r * 0.8, y + r * 0.8);
      }
      ctx.lineWidth = Math.max(1.5, square / 14);
      ctx.strokeStyle = ink;
      ctx.stroke();
    }
  }

  /** Bare wood in a circle, so the lines do not run through what is written there. */
  patch(x, y, r) {
    const { ctx } = this;
    ctx.save();
    ctx.beginPath();
    ctx.arc(x, y, r, 0, 7);
    ctx.clip();
    ctx.drawImage(this.bare, 0, 0);
    ctx.restore();
  }

  /** Lizzie's squares: the bigger, the surer the point; on dead stones too. */
  paintTerritory(ownership, stones) {
    const { ctx, square } = this;
    ownership.forEach((v, p) => {
      const sure = Math.abs(v);
      if (sure < 0.15 || (stones[p] && (stones[p] === BLACK) === (v > 0))) return;
      const w = square * (0.2 + 0.3 * sure);
      ctx.fillStyle = v > 0 ? `rgba(0,0,0,${0.45 + 0.5 * sure})` : `rgba(255,255,255,${0.5 + 0.5 * sure})`;
      ctx.fillRect(this.x(p) - w / 2, this.y(p) - w / 2, w, w);
    });
  }

  /* ---- candidates ---- */

  paintCandidates(moves, stones) {
    const { ctx, square, radius, dpr } = this;
    const rows = ROWS.find(([least]) => square / dpr >= least)[1];
    const most = Math.max(...moves.map((m) => m.visits));
    const next = this.view.next && this.view.next.move.point;
    for (let i = moves.length - 1; i >= 0; i--) {
      const m = moves[i];
      if (m.point === PASS || stones[m.point]) continue;
      const share = m.visits / most;
      const isNext = m.point === next;
      const plain = !this.weighty(m, i);
      const x = this.x(m.point);
      const y = this.y(m.point);
      const r = radius + square / 60;
      const hue = i === 0 ? 0.5 : (1 / 3) * share ** 0.6;
      const strength = Math.max(0, Math.log(share) / 5 + 1);
      const alpha = (32 + 208 * strength) / 255;
      if (!plain) this.patch(x, y, r);
      ctx.beginPath();
      ctx.arc(x, y, r, 0, 7);
      ctx.fillStyle = hsb(hue, 1, 0.85, alpha);
      ctx.fill();
      if (!isNext) {
        ctx.lineWidth = Math.max(1, square / (i === 0 ? 20 : 27));
        ctx.strokeStyle = i === 0 ? '#0000ff' : `rgba(0,0,0,${(48 + 48 * strength) / 255})`;
        ctx.stroke();
      }
      if (plain) continue;
      const win = m.winrate.toFixed(1);
      const score = Number.isFinite(m.score) ? (m.score >= 0 ? '' : '-') + Math.abs(m.score).toFixed(1) : '';
      if (rows === 3) {
        this.text(win, x, y - square * 0.24, square * 0.37, square * 0.7, '#000');
        this.text(visitsText(m.visits), x, y + square * 0.03, square * 0.34, square * 0.72, '#000', '400 10px "Open Sans", sans-serif');
        this.text(score, x, y + square * 0.29, square * 0.27, square * 0.6, '#000');
      } else if (rows === 2) {
        this.text(win, x, y - square * 0.16, square * 0.42, square * 0.8, '#000');
        this.text(score, x, y + square * 0.21, square * 0.36, square * 0.66, '#000');
      } else {
        const value = this.view.label === 'score' ? score : this.view.label === 'visits' ? visitsText(m.visits) : win;
        this.text(value, x, y, square * 0.52, square * 0.93, '#000');
      }
    }
  }

  /** Whether a candidate gets numbers; the ones hardly looked at are only a tint, as on the desktop. */
  weighty(m, i) {
    const { moves, next, node } = this.view;
    if (m.point === PASS || node.board.stones[m.point]) return false;
    if (i === 0 || (next && next.move.point === m.point)) return true;
    return i < 10 && m.visits / Math.max(...moves.map((o) => o.visits)) > 0.03;
  }

  order(n, x, y) {
    const { ctx, square } = this;
    const px = Math.max(square * 0.36, 8 * this.dpr);
    ctx.fillStyle = '#ffc800';
    ctx.fillRect(x - px * 0.32, y - px * 0.44, px * 0.64, px * 0.88);
    this.text(String(n), x, y, px, px, '#000');
  }

  /** A dashed ring where the game went on, and what that move was worth if it is no candidate. */
  paintNext(node, shown) {
    const { ctx, square, radius } = this;
    const { point, colour } = node.move;
    if (point === PASS) return;
    const x = this.x(point);
    const y = this.y(point);
    const here = this.view.node.analysis;
    if (here && node.analysis && !shown.some((m) => m.point === point) && shown.length) {
      const sign = colour === BLACK ? 1 : -1;
      const win = colour === BLACK ? node.analysis.winrate : 100 - node.analysis.winrate;
      const cost = sign * (here.winrate - node.analysis.winrate);
      this.patch(x, y, radius);
      ctx.beginPath();
      ctx.arc(x, y, radius, 0, 7);
      ctx.fillStyle = cost >= 10 ? 'rgba(220,80,30,.85)' : cost >= 1.5 ? 'rgb(220,150,30)' : 'rgb(0,220,0)';
      ctx.fill();
      this.text(win.toFixed(1), x, y, square * 0.52, square * 0.86, '#000');
    }
    ctx.beginPath();
    ctx.arc(x, y, radius + square / 60, 0, 7);
    ctx.lineWidth = Math.max(2, square / 13);
    ctx.strokeStyle = colour === BLACK ? '#000' : '#fff';
    const dash = ((radius + square / 60) * 2 * Math.PI) / 16;
    ctx.setLineDash([dash * 1.15, dash * 0.85]);
    if (colour === WHITE) {
      /* white dashes would sink into the wood */
      const { lineWidth, strokeStyle } = ctx;
      ctx.lineWidth = lineWidth + 1.4 * this.dpr;
      ctx.strokeStyle = 'rgba(0,0,0,.4)';
      ctx.stroke();
      Object.assign(ctx, { lineWidth, strokeStyle });
    }
    ctx.stroke();
    ctx.setLineDash([]);
  }

  /* ---- fingers ---- */

  paintAim() {
    const point = this.aim !== null ? this.aim : this.view.ghost ?? null;
    if (point === null) return;
    const { ctx, square, radius, side } = this;
    const x = this.x(point);
    const y = this.y(point);
    ctx.fillStyle = 'rgba(190,0,0,.7)';
    const w = Math.max(2, square / 14);
    ctx.fillRect(0, y - w / 2, side, w);
    ctx.fillRect(x - w / 2, 0, w, side);
    const size = Math.ceil(radius * 2) + 1;
    ctx.globalAlpha = 0.85;
    ctx.drawImage(this.stone(this.view.node.toMove, point, size), x - size / 2, y - size / 2);
    ctx.globalAlpha = 1;
  }

  at(e) {
    const box = this.canvas.getBoundingClientRect();
    const px = (e.clientX - box.left) * this.dpr;
    const py = (e.clientY - box.top) * this.dpr;
    const x = Math.round((px + this.panX - this.margin) / this.square);
    const y = Math.round((py + this.panY - this.margin) / this.square);
    const n = this.view.size;
    if (px < 0 || py < 0 || px > this.side || py > this.side || x < 0 || y < 0 || x >= n || y >= n) return null;
    return y * n + x;
  }

  /** The candidate a quick tap means: a disc is smaller than a fingertip, so a near miss counts. */
  meant(e, point) {
    const { moves = [], line } = this.view;
    if (line || !moves.length || moves.some((m) => m.point === point)) return point;
    const box = this.canvas.getBoundingClientRect();
    const px = (e.clientX - box.left) * this.dpr;
    const py = (e.clientY - box.top) * this.dpr;
    let best = point;
    let least = Math.min(this.square * 0.85, 16 * this.dpr);
    moves.forEach((m, i) => {
      const d = Math.hypot(this.x(m.point) - px, this.y(m.point) - py);
      if (d < least && this.weighty(m, i)) [best, least] = [m.point, d];
    });
    return best;
  }

  touch() {
    const { canvas } = this;
    const fingers = new Map();
    let pinch = null;
    let start = null;
    const spread = () => {
      const [a, b] = [...fingers.values()];
      return { d: Math.hypot(a.x - b.x, a.y - b.y), x: (a.x + b.x) / 2, y: (a.y + b.y) / 2 };
    };
    const aim = (point) => {
      const next = point !== null && this.canAim(point) ? point : null;
      if (this.aim === next) return;
      this.aim = next;
      this.draw();
    };
    canvas.addEventListener('pointerdown', (e) => {
      if (!this.view || (e.pointerType === 'mouse' && e.button)) return;
      try {
        canvas.setPointerCapture(e.pointerId);
      } catch {
        /* a pointer that has already gone */
      }
      const box = canvas.getBoundingClientRect();
      fingers.set(e.pointerId, { x: e.clientX - box.left, y: e.clientY - box.top });
      if (fingers.size === 2) {
        aim(null);
        start = null;
        pinch = { ...spread(), zoom: this.zoom, panX: this.panX, panY: this.panY };
      } else if (fingers.size === 1) {
        const point = this.at(e);
        start = { point, moved: false, x: e.clientX, y: e.clientY, time: e.timeStamp };
        aim(point);
      }
    });
    canvas.addEventListener('pointermove', (e) => {
      if (!fingers.has(e.pointerId)) return;
      const box = canvas.getBoundingClientRect();
      fingers.set(e.pointerId, { x: e.clientX - box.left, y: e.clientY - box.top });
      if (pinch && fingers.size >= 2) {
        const now = spread();
        const zoom = Math.max(1, Math.min(4, (pinch.zoom * now.d) / Math.max(20, pinch.d)));
        const k = zoom / pinch.zoom;
        this.zoom = zoom;
        this.panX = (pinch.panX + pinch.x * this.dpr) * k - now.x * this.dpr;
        this.panY = (pinch.panY + pinch.y * this.dpr) * k - now.y * this.dpr;
        this.draw();
      } else if (start) {
        if (Math.hypot(e.clientX - start.x, e.clientY - start.y) > 8) start.moved = true;
        if (start.moved) aim(this.at(e));
      }
    });
    const end = (e, lost) => {
      if (!fingers.delete(e.pointerId)) return;
      if (pinch) {
        if (fingers.size === 0) {
          pinch = null;
          if (this.zoom < 1.08) this.unzoom();
          this.draw();
        }
        return;
      }
      if (!start) return;
      const { moved, time } = start;
      const point = moved ? this.aim : start.point;
      start = null;
      aim(null);
      if (lost || point === null) return;
      const quick = !moved && e.timeStamp - time < 350;
      this.onTap(quick ? this.meant(e, point) : point, quick);
    };
    canvas.addEventListener('pointerup', (e) => end(e, false));
    canvas.addEventListener('pointercancel', (e) => end(e, true));
    canvas.addEventListener('wheel', (e) => {
      if (!e.ctrlKey) return;
      e.preventDefault();
      const box = canvas.getBoundingClientRect();
      const x = (e.clientX - box.left) * this.dpr;
      const y = (e.clientY - box.top) * this.dpr;
      const zoom = Math.max(1, Math.min(4, this.zoom * Math.exp(-e.deltaY / 200)));
      const k = zoom / this.zoom;
      this.panX = (this.panX + x) * k - x;
      this.panY = (this.panY + y) * k - y;
      this.zoom = zoom;
      this.draw();
    }, { passive: false });
  }
}
