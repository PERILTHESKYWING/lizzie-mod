/** Finished games of a Fox account, from the public pages Fox shows in a browser. */
const BASE = 'https://h5.foxwq.com/yehuDiamond/chessbook_local';

async function ask(path) {
  let answer;
  try {
    answer = await fetch(`${BASE}/${path}`, { referrerPolicy: 'no-referrer', credentials: 'omit' });
  } catch {
    throw new Error('Fox could not be reached. Check the connection and try again.');
  }
  if (!answer.ok) throw new Error(`Fox answered with an error (${answer.status}).`);
  return answer.json();
}

const first = (o, ...keys) => {
  for (const k of keys) if (o[k] && String(o[k]).trim()) return String(o[k]).trim();
  return '';
};

/** Fox counts 18 as 1 dan, and 100 as a professional's 1 dan. */
export function rankOf(raw) {
  const n = Number(raw);
  if (!Number.isFinite(n)) return '';
  if (n >= 100) return `P${n - 99}d`;
  return n > 17 ? `${n - 17}d` : `${18 - n}k`;
}

/** point: -1 resigned, -2 on time, more: the margin in hundredths of a point or stone. */
export function resultOf(game) {
  const winner = Number(game.winner);
  const point = Number(game.point ?? -3);
  if (winner !== 1 && winner !== 2) return '';
  const w = winner === 1 ? 'B' : 'W';
  if (point === -1) return `${w}+R`;
  if (point === -2) return `${w}+T`;
  if (point <= 0) return `${w}+`;
  const margin = (Number(game.rule) === 1 ? point * 2 : point) / 100;
  return `${w}+${Number(margin.toFixed(2))}`;
}

export function read(game) {
  return {
    id: String(game.chessid),
    date: first(game, 'starttime').slice(0, 16),
    black: first(game, 'blacknick', 'blackname', 'blackenname') || '?',
    white: first(game, 'whitenick', 'whitename', 'whiteenname') || '?',
    blackRank: rankOf(game.blackdan),
    whiteRank: rankOf(game.whitedan),
    moves: Number(game.movenum) || 0,
    result: resultOf(game),
  };
}

/** One page of an account's games; pass the last game's id for the next page. */
export async function games(uid, after = '0') {
  const id = encodeURIComponent(uid);
  const json = await ask(`YHWQFetchChessList?srcuid=0&dstuid=${id}&type=1&lastcode=${encodeURIComponent(after)}&searchkey=&uin=${id}`);
  return (json.chesslist || []).filter((g) => g && g.chessid).map(read);
}

export async function sgf(id) {
  const json = await ask(`YHWQFetchChess?chessid=${encodeURIComponent(id)}`);
  if (!json.chess) throw new Error('Fox sent no moves for this game.');
  return json.chess;
}

/** The numeric ID in what was typed, or the game in a share link: {uid} or {game}. */
export function understand(text) {
  const t = text.trim();
  const game = /chessid=(\d+)/i.exec(t);
  if (game) return { game: game[1] };
  const uid = /(?:uid|uin)=(\d+)/i.exec(t) || /^(\d{3,})$/.exec(t) || /\((\d{3,})\)\s*$/.exec(t);
  return uid ? { uid: uid[1] } : null;
}

/** What an account is called in its own games: the name that is in all of them. */
async function nickOf(uid) {
  const page = await games(uid);
  if (!page.length) return uid;
  const [first] = page;
  return [first.black, first.white].find((name) => page.every((g) => g.black === name || g.white === name)) || uid;
}

/** The number of an account; Fox tells a name's only to the computer. "" when nobody has the name. */
export async function uidOf(name, pc) {
  const known = understand(name);
  if (known && known.uid) return known.uid;
  const ready = pc.linked || (await pc.wake());
  if (!ready) throw new Error('A name needs your PC. Without it, write the number of the account.');
  return (await pc.ask({ do: 'player', name })).uid;
}

/** The questions of My Fox games, see PhoneFox in mobile/logic. */
export async function forTools(what, of, after, pc) {
  switch (what) {
    case 'uid': return uidOf(of, pc);
    case 'nick': return nickOf(of);
    case 'games': return JSON.stringify((await games(of, after)).map(({ id, date }) => ({ id, date })));
    default: return sgf(of);
  }
}
