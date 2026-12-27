import './stubs.mjs';
import assert from 'node:assert/strict';
import { test } from 'node:test';
import { Analysis } from '../web/js/analysis.js';
import { BLACK, WHITE } from '../web/js/board.js';
import { Kifu } from '../web/js/kifu.js';
import { Match } from '../web/js/match.js';
import { begun, Outbox } from '../web/js/outbox.js';
import { answer, asAnalysis, Lost, Pc, pieces, understand } from '../web/js/pc.js';
import { parse } from '../web/js/sgf.js';

/* made by PhoneIdentity on the computer: port 41717, two addresses, the name in Chinese */
const bytes = [1, 0xa2, 0xf5, ...Array(32).fill(0xab), ...Array(16).fill(7), 2, 192, 168, 1, 20, 81, 2, 69, 7, ...new TextEncoder().encode('书房')];
const CODE = Buffer.from(bytes).toString('base64url');
const wait = (ms) => new Promise((yes) => setTimeout(yes, ms));
const until = async (f) => {
  for (let i = 0; i < 2000 && !f(); i++) await wait(1);
  assert.ok(f());
};
const storage = (kept = {}) => ({ kept, getItem: (k) => kept[k] ?? null, setItem: (k, v) => { kept[k] = v; }, removeItem: (k) => { delete kept[k]; } });

/** A computer at the other end of the line. `says` answers a question, or returns null for silence. */
function computer(says) {
  const home = { there: true, asked: [], lines: [], says };
  home.Connection = class {
    constructor() {
      home.lines.push(this);
    }

    createDataChannel(name, options) {
      assert.deepEqual(options, { negotiated: true, id: 0 });
      let whole = '';
      this.channel = {
        readyState: 'connecting',
        send: (text) => {
          assert.ok(text.length < 200_000);
          whole += /^[+.]/.test(text) ? text.slice(1) : text;
          if (text[0] === '+') return;
          const q = JSON.parse(whole);
          whole = '';
          home.asked.push(q);
          const a = q.do === 'hello' ? { name: 'XIAO-PC', port: 41717, addresses: ['192.168.1.20', '81.2.69.9'] } : home.says(q);
          if (a) Promise.resolve(a).then((v) => home.there && this.channel.onmessage({ data: JSON.stringify({ ...v, id: q.id }) }));
        },
      };
      return this.channel;
    }

    async createOffer() {
      return { type: 'offer', sdp: 'v=0\r\na=mid:data\r\n' };
    }

    async setLocalDescription(d) {
      this.localDescription = d;
    }

    async setRemoteDescription(d) {
      this.answer = d.sdp;
      setTimeout(() => {
        if (!home.there) return this.channel.onclose();
        this.channel.readyState = 'open';
        this.channel.onopen();
      }, 1);
    }

    close() {
      this.channel.readyState = 'closed';
    }
  };
  home.leave = () => {
    home.there = false;
    const { channel } = home.lines.at(-1);
    channel.readyState = 'closed';
    channel.onclose();
  };
  home.pc = new Pc({ storage: storage(), Connection: home.Connection, Socket: null, onChange: () => home.changed && home.changed() });
  return home;
}
const found = (q, lead = 2, point = 40) => ({ visits: q.visits, winrate: 0.6, lead, moves: [{ point, visits: q.visits, winrate: 0.6, lead, prior: 0.5, line: [point] }], ownership: Array(q.size ** 2).fill(0.5) });
/** The question that starts the engine; the games in here are played on small boards. */
const wakes = (q) => q.do === 'search' && q.size === 19;
const paired = async (says) => {
  const home = computer(says);
  assert.ok(home.pc.pair(`https://example.org/#pc=${CODE}`));
  await home.pc.call();
  assert.ok(home.pc.linked);
  return home;
};

test('the code says where the computer is and how to know it', () => {
  const pairing = understand(`https://periltheskywing.github.io/lizzie-mod/#pc=${CODE}`);
  assert.deepEqual(pairing, {
    port: 41717, fingerprint: 'ab'.repeat(32), secret: '07'.repeat(16), addresses: ['192.168.1.20', '81.2.69.7'], name: '书房',
  });
  assert.deepEqual(understand(`  ${CODE}\n`), pairing);
  for (const other of ['', null, 'https://example.org', CODE.slice(0, 60), `2${CODE.slice(1)}`]) assert.equal(understand(other), null);
});

test('the phone writes down the answer the computer would have given', async () => {
  const sdp = await answer(understand(CODE), 'data');
  assert.match(sdp, /a=setup:passive/);
  assert.match(sdp, /a=fingerprint:sha-256 AB:AB:/);
  assert.match(sdp, /a=candidate:2 1 udp \d+ 81\.2\.69\.7 41717 typ host/);
  assert.match(sdp, /a=ice-ufrag:[0-9a-f]{8}\r\n/);
  assert.match(sdp, /a=ice-pwd:[0-9a-f]{32}\r\n/);
  assert.match(sdp, /a=mid:data\r\n/);
});

test('long texts are cut so that no letter breaks', () => {
  const text = `x${'😀'.repeat(70_000)}`;
  const parts = [...pieces(text)];
  assert.equal(parts.map((p) => p.slice(1)).join(''), text);
  assert.ok(parts.every((p) => p.length <= 60_001 && !/[\uD800-\uDBFF]$/.test(p)));
  assert.deepEqual(parts.map((p) => p[0]).join(''), '++.');
  assert.deepEqual([...pieces('short')], ['short']);
});

test('a long answer arrives in pieces', async () => {
  const text = `x${'😀'.repeat(70_000)}`;
  const home = await paired(() => null);
  const asked = home.pc.ask({ do: 'progress' });
  const { channel } = home.lines.at(-1);
  for (const piece of pieces(JSON.stringify({ id: home.asked.at(-1).id, text }))) channel.onmessage({ data: piece });
  assert.equal((await asked).text, text);
  home.pc.hold(true);
});

test('numbers for the side to move become Black\'s', () => {
  const a = asAnalysis(found({ visits: 9, size: 9 }), WHITE);
  assert.deepEqual([a.winrate, a.score, a.ownership[0], a.moves[0].score], [40, -2, -0.5, 2]);
});

test('it proves itself first, and learns where the computer is now', async () => {
  const { pc, asked } = await paired(() => ({}));
  assert.match(asked[0].key, /^[0-9a-f]{64}$/);
  assert.equal(pc.name, 'XIAO-PC');
  assert.deepEqual(pc.pairing.addresses, ['192.168.1.20', '81.2.69.9']);
  assert.equal(JSON.parse(pc.storage.getItem('lizzie-pc')).name, 'XIAO-PC');
  pc.forget();
  assert.ok(!pc.paired && !pc.linked && !pc.storage.getItem('lizzie-pc'));
});

test('what was asked when the line broke fails as lost', async () => {
  const home = await paired(() => null);
  const asked = home.pc.search(new Kifu({ size: 9 }).position(), 10);
  home.leave();
  await assert.rejects(asked, Lost);
  assert.ok(!home.pc.linked);
  home.pc.hold(true);
});

test('an engine that cannot start is not asked for again at once', async () => {
  const home = await paired(() => ({ error: 'No engine is set up.' }));
  assert.equal(await home.pc.wake(), false);
  assert.equal(home.pc.trouble, 'No engine is set up.');
  assert.equal(await home.pc.wake(), false);
  assert.equal(home.asked.filter(wakes).length, 1);
});

test('the engine is woken with a board every engine takes', async () => {
  const { pc, asked } = await paired((q) => (q.do === 'search' ? found(q) : {}));
  assert.equal(await pc.wake(), true);
  const { do: what, size, moves, visits } = asked.at(-1);
  assert.deepEqual({ what, size, moves, visits }, { what: 'search', size: 19, moves: [], visits: 1 });
});

const analysing = (k, pc, look) => new Analysis({ shows: () => ({ kifu: k, node: k.current }), onChange: () => {}, onState: () => {}, look, lanes: () => 1, pc });
const none = async () => assert.fail('the phone thought itself');
const over = (a) => until(() => !a.running && !a.auto);

test('the computer goes deeper step by step up to its limit', async () => {
  const { pc, asked } = await paired((q) => (q.do === 'search' ? found(q) : {}));
  await pc.wake();
  const k = new Kifu({ size: 9 });
  k.play(20);
  const a = analysing(k, pc, none);
  a.farLimit = 3000;
  a.toggle(true);
  await over(a);
  assert.equal(k.current.analysis.visits, 3000);
  assert.equal(k.current.analysis.score, -2);
  const searches = asked.filter((q) => q.do === 'search' && !wakes(q));
  assert.deepEqual(searches.map((q) => q.visits), [100, 400, 1600, 3000]);
  assert.deepEqual(searches[0].moves, [BLACK, 20]);
  a.follow();
  assert.equal(a.running, null);
});

test('a whole game goes on when the computer comes back', async () => {
  const home = await paired((q) => (q.do === 'search' ? found(q) : {}));
  const k = new Kifu({ size: 9 });
  for (const p of [20, 21, 22, 23, 24, 25]) k.play(p);
  let gone = false;
  home.says = (q) => {
    if (q.do === 'search' && !wakes(q) && !gone) {
      gone = true;
      setTimeout(() => {
        home.leave();
        home.there = true;
      });
      return null;
    }
    return q.do === 'search' ? found(q) : {};
  };
  const a = analysing(k, home.pc, none);
  assert.equal(await a.whole(k, 1, 300), true);
  assert.ok(k.mainLine().every((n) => n.analysis.visits === 300));
  assert.equal(home.lines.length, 2);
});

/** A look of the phone's own network, slow enough for things to happen meanwhile. */
const own = async () => {
  await wait(2);
  return { policy: Float32Array.from({ length: 82 }, () => 1 / 82), blackLead: 0, blackWin: 0.5, ownership: new Float32Array(81) };
};

test('a computer that comes while the phone analyses the game takes over, and looks deeper', async () => {
  const home = computer((q) => (q.do === 'search' ? found(q) : {}));
  home.there = false;
  home.pc.pair(`https://example.org/#pc=${CODE}`);
  await home.pc.call();
  const k = new Kifu({ size: 9 });
  for (let p = 20; p < 40; p++) k.play(p);
  const a = analysing(k, home.pc, own);
  home.changed = () => home.pc.linked && a.arrived();
  const run = a.whole(k, 1, 300);
  await until(() => a.auto.done > 2);
  assert.equal(a.auto.far, false);
  home.there = true;
  home.pc.call();
  assert.equal(await run, true);
  assert.ok(k.mainLine().every((n) => n.analysis.visits === 300));
});

test('whoever starts an analysis does not wait for the next look at the computer', async () => {
  const home = computer((q) => (q.do === 'search' ? found(q) : {}));
  home.there = false;
  home.pc.pair(`https://example.org/#pc=${CODE}`);
  assert.equal(await home.pc.call(), false);
  const k = new Kifu({ size: 9 });
  k.play(20);
  const a = analysing(k, home.pc, own);
  a.limit = 5000;
  a.farLimit = 100;
  home.changed = () => home.pc.linked && !a.far && a.arrived();
  home.there = true;
  a.toggle(true);
  await until(() => k.current.analysis && k.current.analysis.visits === 100 && !a.running);
  assert.equal(home.lines.length, 2);
});

test('KataGo plays from the computer, and from the phone when it is gone', async () => {
  const home = await paired((q) => (q.do === 'search' ? found(q, 1, 33) : {}));
  await home.pc.wake();
  const own = { look: async () => ({ policy: Float32Array.from({ length: 82 }, (_, i) => (i === 60 ? 1 : 0)), blackLead: 0, blackWin: 0.5, ownership: new Float32Array(81) }), lanes: 1 };
  const play = async (visits) => {
    const k = new Kifu({ size: 9 });
    const m = new Match({ bot: { kind: 'katago', visits }, colour: BLACK }, { onMove: (p, n) => (k.current = k.add(n, p)), onEnd: () => {}, onState: () => {}, engine: own, pc: home.pc, pause: 0 });
    await m.turn(k);
    return k.current.move.point;
  };
  assert.equal(await play(500), 33);
  assert.equal(home.asked.at(-1).visits, 500);
  home.pc.hold(true);
  home.leave();
  assert.equal(await play(4), 60);
});

test('KataGo over there gets the stones, the moves since, and a komi that counts what it cannot see', () => {
  const k = parse('(;GM[1]SZ[9]KM[0.5]RU[Chinese]HA[2]AB[cc][gg]PL[W];W[ee];B[eg];W[gc])');
  const node = k.mainLine().at(-1);
  assert.deepEqual(k.question(node), {
    size: 9, territory: false, black: [20, 60], white: [], komi: 0.5 + k.given, first: WHITE, moves: [WHITE, 40, BLACK, 58, WHITE, 24],
  });
  const empty = new Kifu({ size: 9 });
  assert.deepEqual([empty.question().first, empty.question().moves], [BLACK, []]);
});

/* ---- games on their way ---- */

test('a game keeps the day it began', () => {
  assert.equal(begun(new Date(2026, 11, 25, 9).getTime().toString(36) + 'ab1'), '2026-12-25');
});

test('games wait until the computer is there, and a new computer gets all of them', async () => {
  const sent = [];
  const pc = { paired: true, linked: false, pairing: { fingerprint: 'one' }, ask: async (q) => sent.push(q) };
  const games = { mya1: { title: 'A', sgf: '(;A)', changed: 1 }, myb1: { title: 'B', sgf: '(;B)', changed: 1 } };
  const place = storage();
  const load = async (id) => games[id] ?? null;
  const box = () => new Outbox({ pc, load, all: async () => Object.keys(games), storage: place, pause: 1 });
  const first = box();
  first.add('mya1');
  await wait(10);
  assert.equal(sent.length, 0);
  pc.linked = true;
  await first.send();
  assert.deepEqual(sent.map((q) => q.game), ['mya1', 'myb1']);
  assert.equal(sent[0].sgf, '(;A)');
  /* the same computer gets only what changed, also after the app was closed in between */
  pc.linked = false;
  first.add('myb1');
  const later = box();
  pc.linked = true;
  await later.send();
  assert.deepEqual(sent.map((q) => q.game), ['mya1', 'myb1', 'myb1']);
  await later.send();
  assert.equal(sent.length, 3);
});

test('a game that went on while it was sent goes again, and a lost line loses nothing', async () => {
  const game = { title: 'A', sgf: '(;1)', changed: 1 };
  const sent = [];
  let fail = false;
  const pc = { paired: true, linked: true, pairing: { fingerprint: 'one' }, ask: async (q) => {
    if (fail) throw new Lost('gone');
    sent.push(q.sgf);
    if (sent.length === 1) Object.assign(game, { sgf: '(;2)', changed: 2 });
  } };
  const box = new Outbox({ pc, load: async () => ({ ...game }), all: async () => ['mya1'], storage: storage(), pause: 1 });
  await box.send();
  await box.send();
  assert.deepEqual(sent, ['(;1)', '(;2)']);
  fail = true;
  box.add('mya1');
  await wait(10);
  assert.deepEqual([...box.waiting], ['mya1']);
  fail = false;
  await box.send();
  assert.equal(sent.length, 3);
});
