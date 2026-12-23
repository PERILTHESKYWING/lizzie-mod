import { scene } from './stage.js';

/** Small helpers for the few words that sit over the board. */
const screen = () => document.getElementById('screen');

/** el('div.big', 'text') or el('button', {onclick}, child, child) */
export function el(tag, ...parts) {
  const [name, ...classes] = tag.split('.');
  const node = document.createElement(name || 'div');
  if (classes.length) node.className = classes.join(' ');
  for (const part of parts.flat()) {
    if (part === null || part === undefined || part === false) continue;
    if (part instanceof Node) node.append(part);
    else if (typeof part === 'object') Object.assign(node, part);
    else node.append(String(part));
  }
  return node;
}

export function svg(markup, className = '') {
  const holder = document.createElement('div');
  holder.innerHTML = markup;
  const node = holder.firstElementChild;
  if (className) node.setAttribute('class', className);
  return node;
}

/** Shows a piece of UI; it slides in. Returns it. */
export function show(node) {
  node.classList.add('in');
  screen().append(node);
  return node;
}

/** Takes a piece of UI away; it leaves by itself. */
export function hide(...nodes) {
  for (const node of nodes) {
    if (!node || !node.isConnected) continue;
    node.classList.remove('in');
    node.classList.add('out');
    setTimeout(() => node.remove(), 210);
  }
}

/** A new screen begins. */
export function clear() {
  scene.id++;
  hide(...screen().children);
}

export const backButton = (onclick) =>
  el('button.back', { onclick, ariaLabel: 'Back' },
    svg('<svg viewBox="0 0 24 24"><path d="M15 3 6 12l9 9"/></svg>'));

/** The black block at the bottom. rows: [label, side text, action] */
export function slab(rows, { pair = false } = {}) {
  const node = el(pair ? 'div.slab.pair' : 'div.slab');
  for (const [label, side, onclick] of rows) {
    node.append(el('button', { onclick }, el('span.big', label), side ? el('span.side', side) : null));
  }
  return node;
}

/** Height of the area the slab leaves free, for placing the board. */
export const slabHeight = (rows) => rows * 72 + safeBottom();
export function safeBottom() {
  return parseFloat(getComputedStyle(document.documentElement).getPropertyValue('--bottom-px')) || 16;
}
export function safeTop() {
  return parseFloat(getComputedStyle(document.documentElement).getPropertyValue('--top-px')) || 18;
}

/** Reads the notch and home-bar sizes once per layout change. */
export function measureSafeArea() {
  const probe = el('div');
  probe.style.cssText = 'position:fixed;visibility:hidden;padding-top:var(--top);padding-bottom:var(--bottom)';
  document.body.append(probe);
  const s = getComputedStyle(probe);
  document.documentElement.style.setProperty('--top-px', parseFloat(s.paddingTop));
  document.documentElement.style.setProperty('--bottom-px', parseFloat(s.paddingBottom));
  probe.remove();
}
