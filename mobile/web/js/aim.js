import { stage } from './app.js';
import { touch } from './input.js';
import { cross } from './marks.js';
import { buzz } from './sound.js';

/**
 * Choosing a point with a finger.
 *
 * On a zoomed board one touch is enough: the stone hovers over the point under the finger, follows
 * it, and lands when the finger lifts. On a full 19x19 board the points are smaller than a finger,
 * so the stone keeps hovering after the finger lifts: tapping elsewhere moves it, dragging anywhere
 * nudges it at half speed, and tapping the stone (or the button) plays it.
 */
export function aim({ colour, allowed, chosen, confirm = false, hovering = null, two = null }) {
  let point = null;
  let grab = null;
  const put = (p) => {
    if (p === point) return;
    if (p !== null && !allowed(p)) return;
    point = p;
    if (p === null) {
      stage.ghost = null;
      stage.marks = stage.marks.filter((m) => !m.aim);
    } else {
      buzz(3);
      stage.ghost = stage.make(p, colour, { z: 0.55, alpha: 0.78 });
      const line = cross(p);
      line.aim = true;
      stage.marks = [line, ...stage.marks.filter((m) => !m.aim)];
    }
    stage.dirty();
    if (hovering) hovering(p);
  };
  const nearest = (x, y) => {
    const b = stage.unproject(x, y);
    const n = stage.size;
    const bx = Math.round(b.x);
    const by = Math.round(b.y);
    if (b.x < -0.9 || b.y < -0.9 || b.x > n - 0.1 || b.y > n - 0.1) return null;
    return Math.max(0, Math.min(n - 1, by)) * n + Math.max(0, Math.min(n - 1, bx));
  };
  const commit = () => {
    const p = point;
    if (p === null) return;
    stop();
    chosen(p);
  };
  const stop = () => {
    hovering = null;
    put(null);
    touch(null);
  };
  touch({
    two,
    down: (e) => {
      const p = nearest(e.x, e.y);
      grab = { x: e.x, y: e.y, from: point, moved: false, onGhost: p !== null && p === point };
      if (!confirm || point === null) put(p);
    },
    move: (e) => {
      if (!grab) return;
      const dx = e.x - grab.x;
      const dy = e.y - grab.y;
      if (Math.hypot(dx, dy) > 9) grab.moved = true;
      if (!grab.moved) return;
      if (confirm && grab.from !== null) {
        const scale = stage.project(0, 0).scale;
        const n = stage.size;
        const x = Math.round((grab.from % n) + (dx * 0.6) / scale);
        const y = Math.round(Math.floor(grab.from / n) + (dy * 0.6) / scale);
        put(Math.max(0, Math.min(n - 1, y)) * n + Math.max(0, Math.min(n - 1, x)));
      } else put(nearest(e.x, e.y));
    },
    up: (e, cancelled) => {
      const g = grab;
      grab = null;
      if (!g || cancelled) return;
      if (!confirm) commit();
      else if (!g.moved && g.onGhost) commit();
      else if (!g.moved && g.from !== null) put(nearest(e.x, e.y));
    },
  });
  return { stop, commit, get point() { return point; } };
}
