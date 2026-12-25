import { RANKS, rankOf } from './colours.js';

/** The graph is at least this many moves wide. */
export const SHORTEST = 30;

/** Lizzie's winrate graph: Black's winrate in blue, the score lead in magenta. Drag on it to go through the game. */
export class Graph {
  constructor(canvas, { onGo }) {
    this.canvas = canvas;
    this.ctx = canvas.getContext('2d');
    this.nodes = [];
    this.current = null;
    let last = -1;
    const go = (e) => {
      const box = canvas.getBoundingClientRect();
      const n = this.nodes.length;
      if (n < 2) return;
      const i = Math.round(((e.clientX - box.left - this.left) / this.wide) * this.span);
      const at = Math.max(0, Math.min(n - 1, i));
      if (at !== last) onGo(this.nodes[(last = at)]);
    };
    canvas.addEventListener('pointerdown', (e) => {
      canvas.setPointerCapture(e.pointerId);
      last = -1;
      go(e);
    });
    canvas.addEventListener('pointermove', (e) => {
      if (canvas.hasPointerCapture(e.pointerId)) go(e);
    });
  }

  show(nodes, current) {
    this.nodes = nodes;
    this.current = current;
    this.paint();
  }

  paint() {
    const { canvas, ctx, nodes } = this;
    const w = canvas.clientWidth;
    const h = canvas.clientHeight;
    if (!w || !h) return;
    const dpr = Math.min(window.devicePixelRatio || 1, 3);
    if (canvas.width !== Math.round(w * dpr) || canvas.height !== Math.round(h * dpr)) {
      canvas.width = Math.round(w * dpr);
      canvas.height = Math.round(h * dpr);
    }
    ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
    const back = ctx.createLinearGradient(0, 0, 0, h);
    back.addColorStop(0, '#303235');
    back.addColorStop(1, '#2a2c2f');
    ctx.fillStyle = back;
    ctx.fillRect(0, 0, w, h);
    const top = 8;
    const foot = h - 20;
    this.left = 34;
    this.wide = w - this.left - 12;
    this.span = Math.max(SHORTEST, nodes.length - 1);
    const x = (i) => this.left + (i / this.span) * this.wide;
    const y = (percent) => foot - (percent / 100) * (foot - top);
    ctx.font = '12px system-ui, sans-serif';
    ctx.textBaseline = 'middle';
    ctx.lineWidth = 1;
    for (const [v, colour, dash] of [[100, 'rgba(255,255,255,.18)', []], [75, 'rgba(255,255,255,.18)', [3, 4]],
      [50, 'rgba(255,255,255,.55)', []], [25, 'rgba(255,255,255,.18)', [3, 4]], [0, 'rgba(255,255,255,.18)', []]]) {
      ctx.strokeStyle = colour;
      ctx.setLineDash(dash);
      ctx.beginPath();
      ctx.moveTo(this.left, y(v));
      ctx.lineTo(w - 12, y(v));
      ctx.stroke();
    }
    ctx.setLineDash([]);
    ctx.fillStyle = '#a9adb3';
    ctx.textAlign = 'right';
    ctx.fillText('100', this.left - 5, y(100) + 2);
    ctx.fillText('50%', this.left - 5, y(50));
    ctx.fillText('0', this.left - 5, y(0) - 2);
    const first = nodes.length ? nodes[0].number : 0;
    const step = [10, 20, 50, 100].find((s) => (s / this.span) * this.wide >= 28) || 200;
    ctx.textAlign = 'center';
    for (let m = Math.ceil((first + 1) / step) * step; m - first <= this.span; m += step) {
      ctx.fillText(String(m), x(m - first), h - 9);
    }
    const known = nodes.map((n, i) => [i, n]).filter(([, n]) => n.analysis);
    if (!known.length) {
      this.head(x, top, foot);
      return;
    }
    let most = 15;
    for (const [, n] of known) if (n.analysis.score !== null) most = Math.max(most, Math.abs(n.analysis.score));
    const half = (foot - top) / 2;
    const scoreY = (s) => y(50) - (s / most) * half;
    this.curve(known.filter(([, n]) => n.analysis.score !== null), (i) => x(i), (n) => scoreY(n.analysis.score), 'rgb(255,0,255)', 1.2);
    this.curve(known, (i) => x(i), (n) => y(n.analysis.winrate), 'rgb(100,180,255)', 1.7);
    for (const [i, n] of known) {
      const rank = rankOf(n);
      if (rank < 3) continue;
      ctx.beginPath();
      ctx.arc(x(i), y(n.analysis.winrate), RANKS[rank].dot * 0.7, 0, 7);
      ctx.fillStyle = RANKS[rank].colour;
      ctx.fill();
    }
    this.head(x, top, foot);
    const at = nodes.indexOf(this.current);
    const a = this.current && this.current.analysis;
    if (at < 0 || !a) return;
    const wy = y(a.winrate);
    this.dot(x(at), wy, 'rgb(244,67,72)');
    const labels = [];
    if (a.score !== null) {
      const sy = scoreY(a.score);
      this.dot(x(at), sy, 'rgb(46,204,113)');
      labels.push({ y: sy, text: `${a.score >= 0 ? 'B' : 'W'}+${Math.abs(a.score).toFixed(1)}`, colour: '#ffff00' });
    }
    labels.unshift({ y: wy, text: a.winrate.toFixed(1), colour: '#fff' });
    this.labels(labels, x(at), w, top, foot);
  }

  curve(list, x, y, colour, width) {
    const { ctx } = this;
    ctx.beginPath();
    list.forEach(([i, n], k) => (k ? ctx.lineTo(x(i), y(n)) : ctx.moveTo(x(i), y(n))));
    ctx.strokeStyle = colour;
    ctx.lineWidth = width;
    ctx.lineJoin = 'round';
    ctx.stroke();
  }

  head(x, top, foot) {
    const at = this.nodes.indexOf(this.current);
    if (at < 0) return;
    const { ctx } = this;
    ctx.fillStyle = 'rgba(255,255,255,.35)';
    ctx.fillRect(x(at) - 0.5, top, 1, foot - top);
  }

  dot(x, y, colour) {
    const { ctx } = this;
    ctx.beginPath();
    ctx.arc(x, y, 4, 0, 7);
    ctx.fillStyle = colour;
    ctx.fill();
    ctx.lineWidth = 1;
    ctx.strokeStyle = '#fff';
    ctx.stroke();
  }

  /** The two values at their markers, written on the curve with a dark edge instead of a box over it. */
  labels(list, at, w, top, foot) {
    const { ctx } = this;
    const gap = 14;
    ctx.font = '700 14px system-ui, sans-serif';
    ctx.textBaseline = 'middle';
    ctx.lineJoin = 'round';
    ctx.lineWidth = 4;
    ctx.strokeStyle = 'rgba(32,34,37,.9)';
    const [upper, lower] = [...list].sort((a, b) => a.y - b.y);
    const beside = (l) => Math.max(top + 5, Math.min(foot - 5, l.y));
    const write = (l, y, free) => {
      const wide = ctx.measureText(l.text).width;
      let x = Math.max(4, Math.min(w - 4 - wide, at - wide / 2));
      /* no room above or below the marker: beside it */
      if (!free) x = at + 9 + wide < w - 4 ? at + 9 : at - 9 - wide;
      ctx.textAlign = 'left';
      ctx.strokeText(l.text, x, y);
      ctx.fillStyle = l.colour;
      ctx.fillText(l.text, x, y);
    };
    const above = upper.y - gap > top;
    let high = above ? upper.y - gap : beside(upper);
    if (lower) {
      const below = lower.y + gap < foot + 2;
      let low = below ? lower.y + gap : beside(lower);
      /* a line apart even where both markers are at the edge */
      if (!above) low = Math.max(low, high + 17);
      else if (!below) high = Math.min(high, low - 17);
      write(lower, low, below);
    }
    write(upper, high, above);
  }
}
