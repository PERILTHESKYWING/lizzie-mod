import { icon } from './icons.js';
import { el } from './ui.js';

/**
 * The place of a training tool: a green strip above the board and a panel below it, instead of the
 * menus, the graph and the buttons. One tool at a time.
 *
 * A tool has: title; head() and body(), the nodes of the strip and of the panel; key(), which
 * changes when they do; and may have foot(), buttons that stay at the bottom, live(panel) for what
 * changes in place, paint(goban) for the board, tap(point), canAim(point), close() and `look`,
 * classes for the whole.
 */
const looks = (tool) => (tool.look ? tool.look.split(' ') : []);

export class ToolPlace {
  constructor({ head, panel, app }) {
    Object.assign(this, { head, panel, app });
    this.tool = null;
    this.key = null;
  }

  open(tool) {
    this.close();
    this.tool = tool;
    this.key = null;
    this.app.classList.add('tooling', ...looks(tool));
    this.head.hidden = this.panel.hidden = false;
  }

  close() {
    const { tool } = this;
    if (!tool) return;
    this.tool = null;
    this.app.classList.remove('tooling', ...looks(tool));
    this.head.hidden = this.panel.hidden = true;
    this.head.replaceChildren();
    this.panel.replaceChildren();
    if (tool.close) tool.close();
  }

  show() {
    const { tool } = this;
    if (!tool) return;
    const key = tool.key();
    /* a button that is pressed must stay the same button until the finger leaves it */
    if (key !== this.key) {
      this.key = key;
      this.head.replaceChildren(...tool.head());
      const foot = tool.foot ? tool.foot() : [];
      const body = el('div', { className: 'cards' }, tool.body());
      this.panel.replaceChildren(body, ...(foot.length ? [el('div', { className: 'actions' }, foot)] : []));
    }
    if (tool.live) tool.live(this.panel);
  }
}

export const round = (name, label, run) => el('button', { type: 'button', className: 'round', 'aria-label': label, onclick: run }, icon(name));

/** A button of a tool; `main` is the one to go on with. */
export const act = (label, run, { main = false, off = false } = {}) => el('button', {
  type: 'button', className: main ? 'act main' : 'act', disabled: off, onclick: run,
}, label);

export const stone = (black) => el('i', { className: black ? 'stone black' : 'stone white' });
