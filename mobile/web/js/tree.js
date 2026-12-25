import { RANKS, rankOf } from './colours.js';

const STEP = 26;
const ROW = 26;
const HEAD = 22;

/** Lizzie's variation tree, lying on its side so that it fits under the board. */
export class Tree {
  constructor(box, { onGo }) {
    this.box = box;
    this.canvas = document.createElement('canvas');
    this.room = document.createElement('div');
    box.append(this.room);
    this.room.append(this.canvas);
    this.ctx = this.canvas.getContext('2d');
    this.places = new Map();
    this.cells = new Map();
    this.kifu = null;
    this.version = -1;
    box.addEventListener('scroll', () => this.paint(), { passive: true });
    this.canvas.addEventListener('click', (e) => {
      const r = this.canvas.getBoundingClientRect();
      const col = Math.round((e.clientX - r.left + box.scrollLeft - STEP * 0.7) / STEP);
      const row = Math.round((e.clientY - r.top + box.scrollTop - HEAD - ROW / 2) / ROW);
      const node = this.cells.get(`${col},${row}`);
      if (node) onGo(node);
    });
  }

  /** Gives every node a column (its depth) and a row (0 for the main line). */
  layout(kifu) {
    this.places.clear();
    this.cells.clear();
    /** For each row, the first column taken by a line to the right. */
    const taken = [];
    let cols = 0;
    const jobs = [[kifu.root, 0, 0]];
    /* the latest branch is placed first, so earlier lines stay above it */
    while (jobs.length) {
      const [start, col, least] = jobs.pop();
      const line = [];
      for (let n = start; n; n = n.main) line.push(n);
      let row = least;
      while (taken[row] !== undefined && taken[row] <= col + line.length) row++;
      taken[row] = Math.max(0, col - 1);
      line.forEach((n, i) => {
        this.places.set(n, [col + i, row]);
        this.cells.set(`${col + i},${row}`, n);
        for (let k = n.next.length - 1; k > 0; k--) jobs.push([n.next[k], col + i + 1, row + 1]);
      });
      cols = Math.max(cols, col + line.length);
    }
    this.cols = cols;
    this.rows = taken.length;
  }

  show(kifu, version) {
    if (kifu !== this.kifu || version !== this.version) {
      this.layout(kifu);
      this.version = version;
    }
    const moved = kifu !== this.kifu || kifu.current !== this.current;
    this.kifu = kifu;
    this.current = kifu.current;
    if (!this.box.clientWidth) return;
    this.room.style.width = `${Math.max(this.box.clientWidth, this.cols * STEP + STEP)}px`;
    this.room.style.height = `${Math.max(this.box.clientHeight, HEAD + this.rows * ROW + 6)}px`;
    if (moved) this.reveal();
    this.paint();
  }

  reveal() {
    const [col, row] = this.places.get(this.current) || [0, 0];
    const { box } = this;
    const x = STEP * (col + 0.7);
    const y = HEAD + ROW * (row + 0.5);
    if (x < box.scrollLeft + 40 || x > box.scrollLeft + box.clientWidth - 60) {
      box.scrollLeft = x - box.clientWidth / 2;
    }
    if (y < box.scrollTop + HEAD || y > box.scrollTop + box.clientHeight - ROW / 2) {
      box.scrollTop = y - box.clientHeight / 2;
    }
  }

  paint() {
    const { box, canvas, ctx } = this;
    const w = box.clientWidth;
    const h = box.clientHeight;
    if (!w || !h || !this.kifu) return;
    const dpr = Math.min(window.devicePixelRatio || 1, 3);
    if (canvas.width !== Math.round(w * dpr) || canvas.height !== Math.round(h * dpr)) {
      canvas.width = Math.round(w * dpr);
      canvas.height = Math.round(h * dpr);
      canvas.style.width = `${w}px`;
      canvas.style.height = `${h}px`;
    }
    ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
    ctx.fillStyle = '#303030';
    ctx.fillRect(0, 0, w, h);
    const x = (col) => STEP * (col + 0.7) - box.scrollLeft;
    const y = (row) => HEAD + ROW * (row + 0.5) - box.scrollTop;
    const seen = (col) => x(col) > -STEP * 2 && x(col) < w + STEP * 2;
    ctx.strokeStyle = '#d0d4da';
    ctx.lineWidth = 1;
    ctx.beginPath();
    for (const [node, [col, row]] of this.places) {
      if (!node.parent) continue;
      const [pc, pr] = this.places.get(node.parent);
      if (!seen(col) && !(pr !== row && seen(pc))) continue;
      ctx.moveTo(x(pc), y(pr));
      if (pr !== row) ctx.lineTo(x(pc) + STEP * 0.5, y(row) - ROW * 0.35);
      ctx.lineTo(pr === row ? x(col) : x(col) - STEP * 0.15, y(row));
      ctx.lineTo(x(col), y(row));
    }
    ctx.stroke();
    for (const [node, [col, row]] of this.places) {
      if (!seen(col)) continue;
      const rank = rankOf(node);
      ctx.fillStyle = !node.move || rank < 0 ? '#c8ccd2' : RANKS[rank].node;
      ctx.beginPath();
      if (!node.parent) ctx.rect(x(col) - 6, y(row) - 6, 12, 12);
      else ctx.arc(x(col), y(row), 6.5, 0, 7);
      ctx.fill();
      if (node.comment) {
        ctx.beginPath();
        ctx.arc(x(col), y(row), 9, 0, 7);
        ctx.strokeStyle = '#5591da';
        ctx.lineWidth = 2;
        ctx.stroke();
      }
      if (node === this.current) {
        ctx.fillStyle = '#000';
        ctx.beginPath();
        ctx.arc(x(col), y(row), 3.5, 0, 7);
        ctx.fill();
      }
    }
    ctx.fillStyle = '#303030';
    ctx.fillRect(0, 0, w, HEAD);
    ctx.fillStyle = '#d0d4da';
    ctx.font = '13px system-ui, sans-serif';
    ctx.textAlign = 'center';
    ctx.textBaseline = 'middle';
    for (let n = this.kifu.root; n; n = n.main) {
      const [col] = this.places.get(n);
      if (n.move && n.number % 5 === 0 && seen(col)) ctx.fillText(String(n.number), x(col), HEAD / 2 + 1);
    }
  }
}
