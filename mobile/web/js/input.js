/** One listener for the board. A screen hands in { down, move, up } or null. */
let target = null;
let active = null;
const board = document.getElementById('board');
const at = (e) => ({ x: e.clientX, y: e.clientY, count: fingers.size, raw: e });
const fingers = new Set();

export function touch(handler) {
  target = handler;
  active = null;
}
board.addEventListener('pointerdown', (e) => {
  fingers.add(e.pointerId);
  if (!target) return;
  if (fingers.size === 2 && target.two) target.two(at(e));
  if (active !== null) return;
  active = e.pointerId;
  board.setPointerCapture(e.pointerId);
  if (target.down) target.down(at(e));
});
board.addEventListener('pointermove', (e) => {
  if (target && e.pointerId === active && target.move) target.move(at(e));
});
const end = (e) => {
  fingers.delete(e.pointerId);
  if (e.pointerId !== active) return;
  active = null;
  if (target && target.up) target.up(at(e), e.type === 'pointercancel');
};
board.addEventListener('pointerup', end);
board.addEventListener('pointercancel', end);
