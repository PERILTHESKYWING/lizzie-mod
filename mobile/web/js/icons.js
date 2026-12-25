/** The small drawings of the training tools, each in one flat colour. */

const NS = 'http://www.w3.org/2000/svg';

function svg(size, ...shapes) {
  const box = document.createElementNS(NS, 'svg');
  box.setAttribute('viewBox', `${-size} ${-size} ${2 * size} ${2 * size}`);
  box.setAttribute('aria-hidden', 'true');
  box.append(...shapes.map(([tag, props]) => {
    const shape = document.createElementNS(NS, tag);
    for (const [k, v] of Object.entries(props)) shape.setAttribute(k, v);
    return shape;
  }));
  return box;
}

const line = (d, width, colour = 'currentColor') => ['path', {
  d, fill: 'none', stroke: colour, 'stroke-width': width, 'stroke-linecap': 'round', 'stroke-linejoin': 'round',
}];
const fill = (d, colour = 'currentColor') => ['path', { d, fill: colour, 'fill-rule': 'evenodd' }];

function starShape(r, inner = 0.48, dy = 0) {
  return `M${Array.from({ length: 10 }, (_, i) => {
    const a = Math.PI / 2 + (i * Math.PI) / 5;
    const l = i % 2 ? r * inner : r;
    return `${(l * Math.cos(a)).toFixed(2)} ${(dy - l * Math.sin(a)).toFixed(2)}`;
  }).join('L')}Z`;
}

function gearShape() {
  const teeth = Array.from({ length: 8 }, (_, i) => {
    const at = (a, r) => `${(r * Math.cos((i * Math.PI) / 4 + a)).toFixed(2)} ${(r * Math.sin((i * Math.PI) / 4 + a)).toFixed(2)}`;
    return `${at(-0.27, 7.2)}L${at(-0.2, 10)}L${at(0.2, 10)}L${at(0.27, 7.2)}`;
  });
  return `M${teeth.join('L')}ZM3.2 0A3.2 3.2 0 1 0 -3.2 0A3.2 3.2 0 1 0 3.2 0Z`;
}

const PLAIN = {
  star: [fill(starShape(10.5))],
  flame: [fill('M0 -10C2.2 -4 8.9 -1 7.2 5C6 10 -6 10 -7.2 5C-8.6 -.4 -2.9 -2 -2.6 -6.4C-.3 -4 .3 -7 0 -10ZM0 .4C4 4.7 3.6 10 0 9.6C-3.6 10 -4 4.7 0 .4Z')],
  tick: [line('M-7.5 .5L-2 6L8 -5.5', 3.2)],
  cross: [line('M-6 -6L6 6M-6 6L6 -6', 3)],
  back: [line('M4 -8L-4 0L4 8', 3)],
  gear: [fill(gearShape())],
  ring: [['circle', { r: 7, fill: 'none', stroke: 'currentColor', 'stroke-width': 3.4 }]],
  dot: [['circle', { r: 8, fill: 'currentColor' }]],
};

export function icon(name) {
  const drawn = svg(11, ...PLAIN[name]);
  drawn.setAttribute('class', `icon ${name}`);
  return drawn;
}

/** The circle of one brush stroke round a perfect answer: full of ink at first, dry before it closes. */
function enso(r, colour) {
  const steps = 72;
  return Array.from({ length: steps }, (_, i) => {
    const u = i / steps;
    const width = r * (0.06 + 0.13 * Math.sin(Math.PI * Math.min(1, u * 1.15 + 0.2)));
    const from = ((118 + 334 * u) * Math.PI) / 180;
    const to = ((118 + (334 * (i + 1)) / steps) * Math.PI) / 180;
    const l = r + r * 0.035 * Math.sin(u * 5.2);
    return ['line', {
      x1: (l * Math.cos(from)).toFixed(2), y1: (l * Math.sin(from)).toFixed(2),
      x2: (l * Math.cos(to)).toFixed(2), y2: (l * Math.sin(to)).toFixed(2),
      stroke: colour, 'stroke-width': Math.max(0.8, width).toFixed(2), 'stroke-linecap': 'round',
      class: 'ink', style: `animation-delay:${120 + i * 7}ms`,
    }];
  });
}

const INK = '#18201b';
const BADGES = {
  perfect: (r) => [fill(starShape(r * 0.62, 0.45, r * 0.04), INK)],
  tick: (r) => [line(`M${-0.45 * r} ${0.02 * r}L${-0.12 * r} ${0.34 * r}L${0.48 * r} ${-0.32 * r}`, r / 4.5, INK)],
  tilde: (r) => [line(`M${-0.48 * r} ${0.08 * r}C${-0.22 * r} ${-0.36 * r} ${0.02 * r} ${0.32 * r} ${0.2 * r} ${-0.04 * r}C${0.32 * r} ${-0.24 * r} ${0.42 * r} ${-0.18 * r} ${0.5 * r} ${-0.08 * r}`, r / 4.5, INK)],
  cross: (r) => [line(`M${-0.36 * r} ${-0.36 * r}L${0.36 * r} ${0.36 * r}M${-0.36 * r} ${0.36 * r}L${0.36 * r} ${-0.36 * r}`, r / 4.5, INK)],
};

/** The badge of a verdict: `kind` perfect, tick, tilde, cross or ai, on a disc of its colour. */
export function badge(kind, colour) {
  const r = kind === 'perfect' ? 19 : 22;
  const parts = [['circle', { r, fill: colour }]];
  if (BADGES[kind]) parts.push(...BADGES[kind](r));
  if (kind === 'perfect') parts.push(...enso(26, colour));
  const drawn = svg(30, ...parts);
  if (kind === 'ai') {
    const text = document.createElementNS(NS, 'text');
    text.textContent = 'AI';
    for (const [k, v] of Object.entries({ y: 7.4, 'text-anchor': 'middle', 'font-size': 20, 'font-weight': 700, fill: INK })) text.setAttribute(k, v);
    drawn.append(text);
  }
  drawn.setAttribute('class', 'badge');
  return drawn;
}
