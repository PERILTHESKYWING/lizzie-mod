import { safeBottom, safeTop } from './ui.js';

/**
 * Where the camera goes to show part of the board from straight above, as large as fits between the
 * bar at the top and `below` points of words and buttons at the bottom.
 */
export function frame(box, below, size = 19) {
  const top = safeTop() + 56;
  const height = innerHeight - top - below - safeBottom();
  const pad = size < 13 ? 1.05 : 0.95;
  const x0 = Math.max(-pad, box.x0 - pad);
  const y0 = Math.max(-pad, box.y0 - pad);
  const x1 = Math.min(size - 1 + pad, box.x1 + pad);
  const y1 = Math.min(size - 1 + pad, box.y1 + pad);
  const w = x1 - x0;
  const h = y1 - y0;
  let span = Math.max(w, (h * innerWidth) / height, 9.5);
  let x = (x0 + x1) / 2;
  /* the picture ends halfway between two lines, so that no stone is cut in two */
  const left = x - span / 2 > -0.5;
  const right = x + span / 2 < size - 0.5;
  if (left && right) span = Math.ceil(span);
  if (left) x = Math.floor(x - span / 2) + 0.5 + span / 2;
  else if (right) x = Math.ceil(x + span / 2) - 0.5 - span / 2;
  /* when there is room to spare, the stones sit nearer the words and the thumb */
  const spare = height - (h * innerWidth) / span;
  const middle = top + height / 2 + spare * 0.24;
  let y = (y0 + y1) / 2;
  const under = y - ((middle - top) * span) / innerWidth;
  if (under > -0.5) y += Math.round(under - 0.5) + 0.5 - under;
  return { x, y, span, tilt: 0, turn: 0, lines: 1, cx: 0.5, cy: middle / innerHeight };
}

export const whole = (size) => ({ x0: 0, y0: 0, x1: size - 1, y1: size - 1 });

export function boxOf(points, size = 19) {
  const xs = points.map((p) => p % size);
  const ys = points.map((p) => Math.floor(p / size));
  return { x0: Math.min(...xs), y0: Math.min(...ys), x1: Math.max(...xs), y1: Math.max(...ys) };
}

/** Turns and mirrors a point: eight ways to see the same problem. */
export function turned(p, way, size = 19) {
  if (p < 0) return p;
  let x = p % size;
  let y = Math.floor(p / size);
  if (way & 1) x = size - 1 - x;
  if (way & 2) y = size - 1 - y;
  if (way & 4) [x, y] = [y, x];
  return y * size + x;
}
