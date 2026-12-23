/** Small things for people who know their Go history. None explains itself. */
const at = (x, y, n = 19) => y * n + x;

/** 1 October 1933: Go Seigen opens against the Honinbo on the 3-3 point, the star, and the centre. */
export function seigen(game, me) {
  if (game.size !== 19 || me !== 1 || game.moves.length !== 5) return false;
  const [a, , b, , c] = game.moves.map((m) => m.point);
  const corner = (p, d) => {
    const x = p % 19;
    const y = Math.floor(p / 19);
    return (x === d || x === 18 - d) && (y === d || y === 18 - d) ? [Math.sign(x - 9), Math.sign(y - 9)] : null;
  };
  const p = corner(a, 2);
  const q = corner(b, 3);
  return !!p && !!q && p[0] === -q[0] && p[1] === -q[1] && c === at(9, 9);
}

/** A board where each stone faces its opposite: half a turn, and only the colours have changed. */
export function mirrored(game) {
  const { stones } = game.board;
  if (game.moves.length < 12 || game.moves.length % 2) return false;
  const last = stones.length - 1;
  return stones.every((c, p) => p === last - p || c === (3 - stones[last - p]) % 3);
}

/** Move 78 against the machine of 2016, and it holds. */
export const divine = (g, n, lost) => g.opp >= 29 && n === 77 && lost !== null && lost < 0.5;
