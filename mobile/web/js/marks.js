/** What gets drawn on top of the board: numbers, rings, squares. Each returns a drawing function. */
const css = (name) => getComputedStyle(document.documentElement).getPropertyValue(name).trim();
const spot = (stage, p) => stage.project(p % stage.size, Math.floor(p / stage.size), 0.2);
const onStone = (stage, p) => {
  const s = stage.at.get(p);
  return s ? s.colour : 0;
};

function word(ink, text, x, y, size, colour) {
  ink.font = `900 ${size}px Zen, sans-serif`;
  ink.textAlign = 'center';
  ink.textBaseline = 'alphabetic';
  const m = ink.measureText(text);
  ink.fillStyle = colour;
  ink.fillText(text, x, y + (m.actualBoundingBoxAscent - m.actualBoundingBoxDescent) / 2);
}

/** A number or letter: on a stone in the opposite colour, on an empty point on a cleared patch. */
export function label(point, text, { alpha = () => 1 } = {}) {
  return (ink, stage) => {
    const { x, y, scale } = spot(stage, point);
    const c = onStone(stage, point);
    ink.globalAlpha = alpha();
    if (!c) {
      ink.fillStyle = css('--wood');
      ink.beginPath();
      ink.arc(x, y, scale * 0.42, 0, 7);
      ink.fill();
    }
    const size = scale * (text.length > 2 ? 0.44 : text.length > 1 ? 0.52 : 0.62);
    word(ink, text, x, y, size, c === 1 ? '#f8f2e4' : c === 2 ? '#1b150b' : css('--ink'));
    ink.globalAlpha = 1;
  };
}

/** The last move: a small square of the other colour. */
export function last(point) {
  return (ink, stage) => {
    const { x, y, scale } = spot(stage, point);
    const c = onStone(stage, point);
    if (!c) return;
    const r = scale * 0.13;
    ink.fillStyle = c === 1 ? '#f8f2e4' : '#1b150b';
    ink.fillRect(x - r, y - r, 2 * r, 2 * r);
  };
}

export function ring(point, { colour = '--red', width = 0.09, radius = 0.4, grow = () => 1 } = {}) {
  return (ink, stage) => {
    const { x, y, scale } = spot(stage, point);
    ink.strokeStyle = colour.startsWith('--') ? css(colour) : colour;
    ink.lineWidth = Math.max(2, scale * width);
    ink.beginPath();
    ink.arc(x, y, scale * radius * grow(), -Math.PI / 2, Math.PI * 1.5);
    ink.stroke();
  };
}

/**
 * A candidate after the answer: a solid disc where the move keeps everything, otherwise what it
 * costs. Your own choice has the red ring.
 */
export function cost(point, text, { best = false, mine = false, grow = () => 1 } = {}) {
  return (ink, stage) => {
    const { x, y, scale } = spot(stage, point);
    const full = Math.min(scale * 0.64, Math.max(scale * 0.46, 13.5));
    const r = full * grow();
    if (r < 1) return;
    const red = css('--red');
    ink.fillStyle = best ? css('--ink') : css('--wood');
    ink.beginPath();
    ink.arc(x, y, r, 0, 7);
    ink.fill();
    ink.lineWidth = mine ? 4 : 2.5;
    ink.strokeStyle = mine ? red : css('--ink');
    ink.stroke();
    if (!best) {
      word(ink, text, x, y, full * (text.length > 3 ? 0.8 : text.length > 2 ? 0.95 : 1.15) * grow(), mine ? red : css('--ink'));
    }
  };
}

/** Lines through a point across the whole board, so a finger never hides where a stone goes. */
export function cross(point) {
  return (ink, stage) => {
    const n = stage.size - 1;
    const x = point % stage.size;
    const y = Math.floor(point / stage.size);
    ink.strokeStyle = css('--red');
    ink.lineWidth = 2;
    ink.beginPath();
    for (const [a, b, c, d] of [[x, 0, x, n], [0, y, n, y]]) {
      const p = stage.project(a, b);
      const q = stage.project(c, d);
      ink.moveTo(p.x, p.y);
      ink.lineTo(q.x, q.y);
    }
    ink.stroke();
  };
}

/**
 * Who owns what, as small squares that grow out from each side's stones.
 * owner: -1..1 per point (black positive); t: 0..1 over the reveal.
 */
export function territory(owner, stones, t) {
  return (ink, stage) => {
    const n = stage.size;
    for (let p = 0; p < owner.length; p++) {
      const v = owner[p];
      if (Math.abs(v) < 0.25) continue;
      const c = stones[p];
      if (c && (c === 1) === v > 0) continue;
      const { x, y, scale } = spot(stage, p);
      const wave = Math.min(1, Math.max(0, t() * 2.2 - ((p % n) + Math.floor(p / n)) / (2 * n) * 1.2));
      const r = scale * 0.23 * Math.sqrt(Math.abs(v)) * wave;
      if (r < 0.4) continue;
      ink.fillStyle = v > 0 ? '#15120d' : '#f8f2e4';
      ink.fillRect(x - r, y - r, 2 * r, 2 * r);
    }
  };
}
