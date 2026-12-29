/** Small building blocks for menus and dialogs. */

export function el(tag, props = {}, ...children) {
  const node = document.createElement(tag);
  for (const [k, v] of Object.entries(props)) {
    if (v === undefined || v === null || v === false) continue;
    if (k.startsWith('on')) node.addEventListener(k.slice(2), v);
    else if (k in node && typeof v !== 'string') node[k] = v;
    else node.setAttribute(k === 'className' ? 'class' : k, v === true ? '' : v);
  }
  node.append(...children.flat().filter((c) => c !== null && c !== undefined && c !== false));
  return node;
}

/**
 * Fills a box with new nodes and keeps those that are there already, with what changed in them: on an iPhone a tap
 * is lost when the node below the finger is replaced before the finger leaves it. Listeners belong on the box.
 */
export function fill(box, ...next) {
  const old = [...box.childNodes];
  next.forEach((n, i) => {
    const o = old[i];
    if (!o) box.append(n);
    else if (o.nodeName !== n.nodeName) o.replaceWith(n);
    else if (o.nodeType === 3) {
      if (o.data !== n.data) o.data = n.data;
    } else {
      for (const { name } of [...o.attributes]) if (!n.hasAttribute(name)) o.removeAttribute(name);
      for (const { name, value } of n.attributes) if (o.getAttribute(name) !== value) o.setAttribute(name, value);
      fill(o, ...n.childNodes);
    }
  });
  old.slice(next.length).forEach((o) => o.remove());
}

/** Two taps closer than this are one that was given twice. */
const TWICE = 300;

/** The second of two quick taps on a button must not press, or play on, what its menu or dialog covered. */
function shield(top = '0') {
  const cover = el('div', { className: 'shield', style: `top:${top}` });
  document.body.append(cover);
  setTimeout(() => cover.remove(), TWICE);
}

let menu = null;

export function closeMenu() {
  if (!menu) return;
  shield(menu.sheet.style.top);
  menu.sheet.remove();
  menu.from.classList.remove('open');
  menu = null;
}

/**
 * Drops a menu under a button. Items: {label, run, checked, value, off}, null for a line, or an array of two that stand
 * side by side. `checked` true or false gives the item a tick box of its own.
 */
export function dropMenu(from, items) {
  const again = menu && menu.from === from;
  closeMenu();
  if (again) return;
  const row = (item) => el('button', {
    role: 'menuitem', disabled: !!item.off, onclick: () => {
      closeMenu();
      item.run();
    },
  }, el('i', {}, item.checked ? '✓' : ''), el('span', {}, item.label), item.value ? el('b', {}, item.value) : null);
  const list = el('div', { className: 'menu', role: 'menu' }, items.map((item) => {
    if (!item) return el('hr');
    return Array.isArray(item) ? el('div', { className: 'pair' }, item.map(row)) : row(item);
  }));
  /* covers everything but the menu bar, so the tap that closes a menu does nothing else */
  const sheet = el('div', { className: 'menu-back', onclick: (e) => e.target === sheet && closeMenu() }, list);
  document.body.append(sheet);
  const box = from.getBoundingClientRect();
  sheet.style.top = `${box.bottom}px`;
  list.style.left = `${Math.max(0, Math.min(box.left, innerWidth - list.offsetWidth))}px`;
  list.style.maxHeight = `calc(${innerHeight - box.bottom - 8}px - env(safe-area-inset-bottom, 0px))`;
  /* a long menu stands closer before it has to be moved */
  if (list.scrollHeight > list.clientHeight) list.classList.add('long');
  from.classList.add('open');
  menu = { sheet, from };
}

/**
 * Shows a dialog. `body` gets close(value) and returns nodes; buttons: [label, value or function,
 * main]. Resolves with the value it was closed with, or null.
 */
export function dialog(title, body, buttons = [['Close', null]]) {
  return new Promise((yes) => {
    const box = el('dialog', { className: 'dialog' });
    let value = null;
    const close = (v = null) => {
      value = v;
      box.close();
    };
    box.append(
      el('h2', {}, title),
      el('div', { className: 'body' }, body(close)),
      el('footer', {}, buttons.map(([label, what, main]) => el('button', {
        type: 'button', className: main ? 'main' : '',
        onclick: async () => close(typeof what === 'function' ? await what() : what),
      }, label))),
    );
    box.addEventListener('close', () => {
      shield();
      box.remove();
      yes(value);
    });
    /* a tap beside the dialog closes it */
    box.addEventListener('pointerdown', (e) => {
      if (e.target !== box) return;
      const r = box.getBoundingClientRect();
      if (e.clientX < r.left || e.clientX > r.right || e.clientY < r.top || e.clientY > r.bottom) close();
    });
    /* nor what the dialog has where the button was that opened it */
    box.style.pointerEvents = 'none';
    setTimeout(() => { box.style.pointerEvents = ''; }, TWICE);
    document.body.append(box);
    box.showModal();
    /* no keyboard until you touch a field */
    if (document.activeElement && box.contains(document.activeElement)) document.activeElement.blur();
  });
}

export const say = (title, text) => dialog(title, () => el('p', {}, text));

export const ask = (title, text, yes, no = 'Cancel') => dialog(title, () => el('p', {}, text), [[no, false], [yes, true, true]]);

/** One choice from a list; options: [value, label, note]. */
export function choose(title, options, now) {
  return dialog(title, (close) => el('div', { className: 'options' }, options.map(([v, label, note]) => el('button', {
    type: 'button', className: v === now ? 'on' : '', onclick: () => close({ value: v }),
  }, el('span', {}, label), note ? el('small', {}, note) : null))), [['Cancel', null]]).then((r) => (r ? r.value : null));
}

/**
 * The files picked on the phone, none when you think better of it. The control is part of the page meanwhile: Safari
 * may forget one that is not, and what was picked never arrives.
 */
export function pick(multiple = false) {
  return new Promise((yes) => {
    const input = el('input', { type: 'file', multiple, className: 'picker' });
    const end = () => {
      input.remove();
      yes([...input.files]);
    };
    input.addEventListener('change', end);
    input.addEventListener('cancel', end);
    document.querySelectorAll('.picker').forEach((old) => old.remove());
    document.body.append(input);
    input.click();
  });
}

/** A row of buttons of which one is down. */
export function segments(options, now, onPick) {
  const box = el('div', { className: 'segments' });
  const paint = (value) => box.replaceChildren(...options.map(([v, label]) => el('button', {
    type: 'button', className: v === value ? 'on' : '', 'aria-pressed': String(v === value),
    onclick: () => {
      paint(v);
      onPick(v);
    },
  }, label)));
  paint(now);
  return box;
}

export const field = (label, control) => el('label', { className: 'field' }, el('span', {}, label), control);

/** The same, for controls that are several buttons: a label would press the first of them. */
export const row = (label, control) => el('div', { className: 'field' }, el('span', {}, label), control);

export function select(options, now, onPick) {
  return el('select', { onchange: (e) => onPick(e.target.value) },
    options.map(([v, label]) => el('option', { value: v, selected: v === now }, label)));
}

let toast = 0;
/** One line at the foot of the board for two seconds. */
export function note(text) {
  let box = document.getElementById('note');
  if (!box) document.body.append(box = el('div', { id: 'note', role: 'status' }));
  box.textContent = text;
  box.hidden = false;
  clearTimeout(toast);
  toast = setTimeout(() => {
    box.hidden = true;
  }, Math.max(2200, 55 * text.length));
}
