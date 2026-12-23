/** What gets drawn on top of the board: numbers, rings, squares. Each returns a drawing function. */
const css = (name) => getComputedStyle(document.documentElement).getPropertyValue(name).trim();
const spot = (stage, p) => stage.project(p % stage.size, Math.floor(p / stage.size), 0.2);
const onStone = (stage, p) => {
  const s = stage.at.get(p);
  return s ? s.colour : 0;
};

function word(ink, text, x, y, size, colour) {
  ink.font = /\d/.test(text) ? `900 ${size}px Zen, sans-serif` : `400 ${size}px Dela, sans-serif`;
  ink.textAlign = 'center';
  ink.textBaseline = 'alphabetic';
  const m = ink.measureText(text);
  ink.fillStyle = colour;
  ink.fillText(text, x, y + (m.actualBoundingBoxAscent - m.actualBoundingBoxDescent) / 2);
}

/**
 * A number or letter: on a stone in the opposite colour, on an empty point on a cleared patch.
 * live: only while its stone is on the board.
 */
export function label(point, text, { live = false } = {}) {
  return (ink, stage) => {
    const { x, y, scale } = spot(stage, point);
    const c = onStone(stage, point);
    if (!c && !live) {
      ink.fillStyle = css('--board');
      ink.beginPath();
      ink.arc(x, y, scale * 0.47, 0, 7);
      ink.fill();
    }
    if (!c && live) return;
    const size = scale * (text.length > 2 ? 0.44 : text.length > 1 ? 0.52 : /\d/.test(text) ? 0.62 : 0.86);
    word(ink, text, x, y, size, c === 1 ? '#f8f2e4' : c === 2 ? '#1b150b' : css('--line'));
  };
}

/** The last move: a small square of the other colour, lying on the stone however the board is seen. */
export function last(point) {
  return (ink, stage) => {
    const c = onStone(stage, point);
    if (!c) return;
    const x = point % stage.size;
    const y = Math.floor(point / stage.size);
    ink.fillStyle = c === 1 ? '#f8f2e4' : '#1b150b';
    ink.beginPath();
    for (const [i, [dx, dy]] of [[-1, -1], [1, -1], [1, 1], [-1, 1]].entries()) {
      const p = stage.project(x + dx * 0.13, y + dy * 0.13, 0.2);
      if (i) ink.lineTo(p.x, p.y);
      else ink.moveTo(p.x, p.y);
    }
    ink.fill();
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
 * Who owns what: a square of the owner's colour on every point that is clearly someone's, and on
 * dead stones. Living stones speak for themselves and open points stay open.
 * owner: -1..1 per point (black positive); t: 0..1 over the reveal.
 */
export function territory(owner, stones, t) {
  return (ink, stage) => {
    const n = stage.size;
    for (let p = 0; p < owner.length; p++) {
      const v = owner[p];
      const c = stones[p];
      if (Math.abs(v) < 0.5 || (c && (c === 1) === v > 0)) continue;
      const { x, y, scale } = spot(stage, p);
      const wave = Math.min(1, Math.max(0, t() * 2.2 - ((p % n) + Math.floor(p / n)) / (2 * n) * 1.2));
      const r = scale * (c ? 0.17 : 0.2) * wave;
      if (r < 0.4) continue;
      ink.fillStyle = v > 0 ? '#15120d' : '#f8f2e4';
      ink.fillRect(x - r, y - r, 2 * r, 2 * r);
    }
  };
}
