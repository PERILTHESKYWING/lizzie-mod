import { levelOf, report } from './coach.js';
import * as fox from './fox.js';
import { inWords } from './match.js';
import { set, settings } from './settings.js';
import * as store from './store.js';
import { ask, dialog, el, field, row, segments, select } from './ui.js';

const RULES = [['Chinese', 'Chinese'], ['Japanese', 'Japanese']];

/** About how long something takes: "20 s", "4 min". */
export function howLong(ms) {
  if (!ms) return '';
  const s = ms / 1000;
  return s < 90 ? `about ${Math.max(5, Math.round(s / 5) * 5)}\u00a0s` : `about ${Math.round(s / 60)}\u00a0min`;
}

/**
 * Opponent, colour, board, handicap, komi and rules.
 * @param coach what the AI Coach offers: {levels, styles, modes, usual, ghostPlays: how strong the ghost is, in words}
 * @param going leaves out what a running game has
 * @param wish what is chosen at first instead of the last game's
 */
export function newGame(coach, { going = false, wish = {} } = {}) {
  const o = { ...settings.opponent, ...wish };
  o.level = levelOf(o, coach);
  /* a ghost is there only after it was made */
  if (!coach.styles.some((s) => s.id === o.style)) o.style = coach.styles[0].id;
  const komi = el('input', { type: 'number', step: '0.5', min: '-100', max: '100', value: String(o.komi), inputmode: 'decimal' });
  const usual = () => (o.handicap ? 0.5 : o.rules === 'Japanese' ? 6.5 : 7.5);
  const level = field('Level', select(coach.levels.map((l) => [l.id, `${l.name} · ${l.detail}`]), o.level, (v) => {
    o.level = v;
  }));
  const style = field('Style', select(coach.styles.map((s) => [s.id, s.name]), o.style, (v) => {
    o.style = v;
    fit();
  }));
  /* a ghost is as strong as its player, not as a level */
  const strength = row('Level', el('b', {}, coach.ghostPlays || ''));
  const mode = field('Mode', select(coach.modes.map((m) => [m.id, m.name]), o.mode, (v) => {
    o.mode = v;
  }));
  const visits = row('Visits', segments([[1, '1'], [10, '10'], [50, '50'], [200, '200']], o.visits, (v) => {
    o.visits = v;
  }));
  const colour = row('You play', segments([['black', 'Black'], ['white', 'White'], ['random', 'Random']], o.colour, (v) => {
    o.colour = v;
  }));
  const fit = () => {
    const ghost = o.style === 'ghost' && !!coach.ghostPlays;
    style.hidden = mode.hidden = o.kind !== 'human';
    level.hidden = style.hidden || ghost;
    strength.hidden = style.hidden || !ghost;
    visits.hidden = o.kind !== 'katago';
    colour.hidden = o.kind === 'none';
  };
  const kinds = [['human', 'HumanSL'], ['katago', 'KataGo']];
  if (!going) kinds.push(['none', 'None']);
  else if (o.kind === 'none') o.kind = 'human';
  const body = [
    row('Opponent', segments(kinds, o.kind, (v) => {
      o.kind = v;
      fit();
    })), level, strength, style, mode, visits, colour,
  ];
  if (!going) {
    body.push(
      row('Board', segments([[19, '19'], [13, '13'], [9, '9']], o.size, (v) => {
        o.size = v;
      })),
      field('Handicap', select([[0, 'None'], ...[2, 3, 4, 5, 6, 7, 8, 9].map((n) => [n, `${n} stones`])], o.handicap, (v) => {
        o.handicap = Number(v);
        komi.value = usual();
      })),
      field('Komi', komi),
      row('Rules', segments(RULES, o.rules, (v) => {
        o.rules = v;
        komi.value = usual();
      })),
    );
  }
  fit();
  return dialog(going ? 'Continue against AI' : 'New game', () => body, [['Cancel', null], ['Start', () => {
    /* also empty when the phone does not take what was typed for a number, "6.5" where people write 6,5 */
    const k = komi.value === '' ? NaN : Number(komi.value);
    o.komi = Number.isFinite(k) && Math.abs(k) <= 100 ? Math.round(k * 2) / 2 : usual();
    set({ opponent: o });
    return o;
  }, true]]);
}

export function gameInfo(kifu) {
  const { info } = kifu;
  const box = (v, more = {}) => el('input', { type: 'text', value: v || '', autocomplete: 'off', ...more });
  const f = {
    black: box(info.black), blackRank: box(info.blackRank), white: box(info.white), whiteRank: box(info.whiteRank),
    event: box(info.event), date: box(info.date), result: box(info.result),
    komi: el('input', { type: 'number', step: '0.5', value: String(kifu.komi), inputmode: 'decimal' }),
  };
  let { rules } = kifu;
  return dialog('Game info', () => [
    el('div', { className: 'field two' }, el('span', {}, 'Black'), f.black, f.blackRank),
    el('div', { className: 'field two' }, el('span', {}, 'White'), f.white, f.whiteRank),
    field('Komi', f.komi),
    row('Rules', segments(RULES, kifu.territory ? 'Japanese' : 'Chinese', (v) => {
      rules = v;
    })),
    field('Result', f.result), field('Event', f.event), field('Date', f.date),
  ], [['Cancel', null], ['Save', () => {
    const v = Object.fromEntries(Object.entries(f).map(([k, i]) => [k, i.value.trim()]));
    const komi = Number(v.komi);
    return { info: v, rules, komi: v.komi !== '' && Number.isFinite(komi) && Math.abs(komi) <= 100 ? Math.round(komi * 2) / 2 : kifu.komi };
  }, true]]);
}

/** One line to write, or a day to pick. Resolves with it, or null. */
export function write(title, about, now, day) {
  const box = el('input', { className: 'line', type: day ? 'date' : 'text', value: now, spellcheck: false, autocomplete: 'off' });
  return dialog(title, () => [el('p', {}, about), box], [['Cancel', null], [day ? 'Save' : 'Add', () => box.value.trim() || null, true]]);
}

/** Resolves with the text of a record, or null. */
export function paste(does = 'Open') {
  const box = el('textarea', { rows: 6, placeholder: 'SGF text or a Fox share link', spellcheck: false });
  if (navigator.clipboard && navigator.clipboard.readText) {
    navigator.clipboard.readText().then((t) => {
      if (/\(\s*;|chessid=/.test(t) && !box.value) box.value = t;
    }, () => {});
  }
  return dialog('Paste SGF', () => box, [['Cancel', null], [does, () => box.value, true]]);
}

export function copyBy(text) {
  const box = el('textarea', { rows: 8, readonly: true });
  box.value = text;
  box.addEventListener('focus', () => box.select());
  return dialog('SGF', () => [el('p', {}, 'Select the text and copy it.'), box]);
}

const when = (time) => new Date(time).toLocaleDateString(undefined, { day: 'numeric', month: 'short', year: 'numeric' });

/** The games on this phone. Resolves with {id} to open. */
export async function savedGames(now) {
  const list = await store.games();
  return dialog('Saved games', (close) => {
    const box = el('div', { className: 'list' });
    const fill = () => box.replaceChildren(...(list.length ? list.map((g) => el('div', { className: g.id === now ? 'on' : '' },
      el('button', { type: 'button', onclick: () => close({ id: g.id }) },
        el('b', {}, g.title), el('span', {}, [`${g.moves} moves`, g.result, when(g.changed)].filter(Boolean).join(', '))),
      el('button', {
        type: 'button', className: 'delete', 'aria-label': `Delete ${g.title}`, onclick: async () => {
          if (!(await ask('Delete game', `Delete “${g.title}” from this phone?`, 'Delete'))) return;
          await store.remove(g.id);
          list.splice(list.indexOf(g), 1);
          fill();
        },
      }, 'Delete')))
      : [el('p', {}, 'Every game you play or open is kept here.')]));
    fill();
    return box;
  });
}

/** Finished games of a Fox account. Resolves with {sgf} or null. */
/** @param pc Lizzie on the computer, which finds an account by its name */
export function foxGames(pc) {
  const input = el('input', { type: 'text', inputmode: 'text', value: settings.fox, placeholder: 'Fox name, ID or share link', autocomplete: 'off', spellcheck: false });
  const list = el('div', { className: 'list' });
  const say = (text) => list.replaceChildren(el('p', {}, text));
  /* a name may take long to be looked up; what was asked for meanwhile stays */
  let turn = 0;
  return dialog('Fox Kifu', (close) => {
    const open = async (id) => {
      const mine = ++turn;
      say('Loading the game…');
      try {
        const sgf = await fox.sgf(id);
        if (mine === turn) close({ sgf });
      } catch (error) {
        if (mine === turn) say(error.message);
      }
    };
    const more = async (uid, after) => {
      const mine = turn;
      const games = await fox.games(uid, after);
      if (mine !== turn) return -1;
      if (after === '0') list.replaceChildren();
      for (const g of games) {
        list.append(el('div', {}, el('button', { type: 'button', onclick: () => open(g.id) },
          el('b', {}, `${g.black} ${g.blackRank} – ${g.white} ${g.whiteRank}`),
          el('span', {}, [g.date, `${g.moves} moves`, g.result].filter(Boolean).join(', ')))));
      }
      if (games.length >= 20) {
        const next = el('button', { type: 'button', className: 'pill', onclick: async () => {
          next.remove();
          await more(uid, games[games.length - 1].id).then((n) => n || list.append(el('p', {}, 'These are all of them.')),
            (error) => list.append(el('p', {}, error.message)));
        } }, 'More games');
        list.append(next);
      }
      return games.length;
    };
    const search = async (e) => {
      if (e) e.preventDefault();
      const name = input.value.trim();
      if (!name) return;
      const { game } = fox.understand(name) || {};
      if (game) {
        open(game);
        return;
      }
      input.blur();
      const mine = ++turn;
      say('Loading…');
      try {
        const uid = await fox.uidOf(name, pc);
        if (mine !== turn) return;
        if (!uid) {
          say(`Fox has no player called ${name}.`);
          return;
        }
        set({ fox: name });
        if (!(await more(uid, '0'))) say('Fox shows no games for this account.');
      } catch (error) {
        if (mine === turn) say(error.message);
      }
    };
    if (settings.fox) search();
    else say('Type a Fox name, which your PC looks up, or the number of an account. The share link of a game works too.');
    return [el('form', { className: 'search', onsubmit: search }, input, el('button', { className: 'main' }, 'Search')), list];
  });
}

/**
 * How deep to analyse the whole game: {near, far} visits a move on the phone and on the computer.
 * pc: {name, speed in visits a second}, or null; phone: {speed: thousandths of a second for a look, 0 when
 * unknown; quick: whether it has time for more}.
 */
export function autoAnalysis(moves, pc, phone) {
  const rate = (o) => (pc ? howLong(pc.speed && (1000 * moves * o.far) / pc.speed) : howLong(moves * o.near * phone.speed));
  return dialog('Auto analysis', (close) => [
    pc ? el('p', {}, `KataGo on ${pc.name}.`) : null,
    el('div', { className: 'options' }, [
      [{ near: 1, far: 50 }, 'Quick', 'The winrate graph.'],
      [{ near: phone.quick ? 30 : 8, far: 300 }, 'Normal', 'The graph and the best moves.'],
      [{ near: phone.quick ? 100 : 30, far: 2000 }, 'Deep', 'Surer about hard moves.'],
    ].map(([o, label, what]) => el('button', { type: 'button', onclick: () => close(o) },
      el('span', {}, label), el('small', {}, [what, rate(o).replace('about', 'About')].filter(Boolean).join(' ')))))].filter(Boolean), [['Cancel', null]]);
}

/** @param state what the coach says of the game, or null; resolves with "analyse", "again" or {go: number} */
export function matchOver(result, state = null) {
  return dialog('Game over', (close) => (state && state.summary
    ? report(state, inWords(result), (go) => close({ go })) : el('p', {}, inWords(result))),
  [['Close', null], ['Play again', 'again'], ['Auto analysis', 'analyse', true]]);
}

/** @param chip how the phone's graphics chip is used, in a sentence */
export function about(version, chip) {
  return dialog('About', () => [
    el('p', {}, `Lizzie on your phone, version ${version}. Your games stay on this phone.`),
    el('p', {}, 'Networks: KataGo b18c384nbt s9996604416 for analysis, KataGo HumanSL b18c384nbt for the human-like opponent. Both run on the phone and need no connection once loaded.'),
    el('p', {}, chip),
    el('p', {}, 'Built from LizzieYzy Next (GPL-3.0). Codes are read with jsQR (Apache-2.0).'),
  ]);
}
