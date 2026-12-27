import './stubs.mjs';
import assert from 'node:assert/strict';
import { test } from 'node:test';
import { derived, Meeting, mqtt, Seal } from '../web/js/meeting.js';
import { answer, Pc } from '../web/js/pc.js';

const SECRET = '07'.repeat(16);
const PAIRING = { port: 41717, fingerprint: 'ab'.repeat(32), secret: SECRET, addresses: ['192.168.1.20'], name: 'PC' };
const hex = (b) => Buffer.from(b).toString('hex');
const wait = (ms) => new Promise((yes) => setTimeout(yes, ms));
const until = async (f) => {
  for (let i = 0; i < 4000 && !f(); i++) await wait(1);
  assert.ok(f());
};

/** A meeting point; `Socket` is how the phone gets there. */
function broker({ refuses = false } = {}) {
  const here = new Set();
  const point = {
    asked: [], here, onNote: () => {},
    leave(topic, note) {
      for (const s of here) if (s.topic === topic) s.onmessage({ data: mqtt.publish(topic, note).slice().buffer });
    },
  };
  point.Socket = class {
    constructor(where, protocol) {
      assert.equal(protocol, 'mqtt');
      point.asked.push(where);
      this.readyState = 0;
      this.read = mqtt.reader((kind, body) => this.packet(kind, body));
      setTimeout(() => {
        if (refuses) return this.close();
        this.readyState = 1;
        here.add(this);
        this.onopen();
      }, 1);
    }

    send(data) {
      assert.equal(this.readyState, 1);
      this.read(data);
    }

    packet(kind, body) {
      const back = (...b) => setTimeout(() => this.readyState === 1 && this.onmessage({ data: Uint8Array.from(b).buffer }), 1);
      if (kind === 1) back(0x20, 2, 0, 0);
      if (kind === 8) {
        this.topic = Buffer.from(body.slice(4, -1)).toString();
        back(0x90, 3, body[0], body[1], 0);
      }
      if (kind === 3) {
        const size = body[0] * 256 + body[1];
        point.onNote(Buffer.from(body.slice(2, 2 + size)).toString(), body.slice(2 + size));
      }
    }

    close() {
      if (this.readyState === 3) return;
      this.readyState = 3;
      here.delete(this);
      setTimeout(() => this.onclose && this.onclose(), 0);
    }
  };
  return point;
}

/** The computer's side, as `phone/Reception.java` is; `says` answers a question of the talk. */
async function home(point, { ours = '1c'.repeat(16), says = () => null, places = [['81.2.69.7', 4660]] } = {}) {
  const topic = (await derived(SECRET, 'topic')).slice(0, 32);
  const notes = await Seal.of(await derived(SECRET, 'notes'));
  const pc = { calls: [], letters: [], out: 0 };
  let reading = Promise.resolve();
  pc.write = async (text) => {
    const number = pc.out++;
    const closed = await pc.seal.close(2, Seal.nonce(2, number), text);
    point.leave(`${topic}/${pc.id}`, Uint8Array.of(2, ...Buffer.from(pc.id, 'hex'), 0, 0, 0, number, ...closed));
  };
  const take = async (note) => {
    if (note[0] === 1) {
      const said = JSON.parse(await notes.open(1, note.slice(1, 13), note.slice(13)));
      pc.calls.push(said);
      if (pc.id !== said.call) Object.assign(pc, { id: said.call, out: 0, seal: await Seal.of(await derived(SECRET, `call ${said.call} ${ours}`)) });
      const nonce = new Uint8Array(12).fill(pc.calls.length);
      const closed = await notes.close(2, nonce, JSON.stringify({ call: said.call, places, ...(ours && { ours }) }));
      point.leave(`${topic}/${pc.id}`, Uint8Array.of(1, ...nonce, ...closed));
      return;
    }
    const number = Buffer.from(note).readUInt32BE(17);
    const text = await pc.seal.open(1, Seal.nonce(1, number), note.slice(21));
    pc.letters.push([number, text]);
    if (!text || text === '-') return;
    const q = JSON.parse(text);
    const a = q.do === 'hello' ? { name: 'XIAO-PC', port: 41717, addresses: ['192.168.1.20'] } : says(q);
    if (a) await pc.write(JSON.stringify({ ...a, id: q.id }));
  };
  point.onNote = (to, note) => {
    assert.equal(to, `${topic}/c`);
    reading = reading.then(() => take(note));
  };
  return pc;
}

/** A browser whose straight way opens only when the test says so. */
function browser() {
  const lines = [];
  class Connection {
    constructor(how) {
      Object.assign(this, { how, added: [] });
      lines.push(this);
    }

    createDataChannel() {
      this.channel = {
        readyState: 'connecting',
        send: (text) => {
          const { id } = JSON.parse(text);
          setTimeout(() => this.channel.onmessage({ data: JSON.stringify({ id, name: 'XIAO-PC' }) }), 1);
        },
      };
      return this.channel;
    }

    async createOffer() {
      return { type: 'offer', sdp: 'v=0\r\na=mid:7\r\na=ice-ufrag:fone\r\na=ice-pwd:abcdefghijklmnopqrstuvwx\r\n' };
    }

    async setLocalDescription(d) {
      this.localDescription = d;
      const found = (candidate) => this.onicecandidate({ candidate: candidate && { candidate } });
      setTimeout(() => {
        found('candidate:1 1 udp 2113937151 0a-1b.local 5000 typ host generation 0');
        found('candidate:2 1 tcp 2113937151 0a-1b.local 9 typ host tcptype active');
        found('candidate:3 1 udp 1677729535 81.2.69.160 6000 typ srflx raddr 0.0.0.0 rport 0');
        found(null);
      }, 1);
    }

    async setRemoteDescription(d) {
      this.answer = d.sdp;
    }

    async addIceCandidate(c) {
      this.added.push(c);
      if (this.onAdded) this.onAdded();
    }

    open() {
      this.channel.readyState = 'open';
      this.channel.onopen();
    }

    close() {
      this.closed = true;
      this.channel.readyState = 'closed';
    }
  }
  return { Connection, lines };
}

const PACE = { patience: 4000, headStart: 40, straight: 40 };
const storage = (pairing) => ({ kept: JSON.stringify(pairing), getItem() { return this.kept; }, setItem(_, v) { this.kept = v; }, removeItem() { this.kept = null; } });

test('both sides close a letter the same way', async () => {
  /* the computer's test (SealTest.java) has the same letter */
  const seal = await Seal.of('0b'.repeat(32));
  const closed = await seal.close(1, Seal.nonce(1, 258), '书房 ok');
  assert.equal(hex(closed), 'a46c4f495794fb9d274d997f6a25b19f0ecc25960f15d76976');
  assert.equal(await seal.open(1, Seal.nonce(1, 258), closed), '书房 ok');
  assert.equal(await seal.open(2, Seal.nonce(1, 258), closed), null);
});

test('MQTT is spoken as the standard says', () => {
  assert.equal(hex(mqtt.hello('lz')), '100e00044d5154540402003c00026c7a');
  assert.equal(hex(mqtt.listen('ab')), '820700010002616200');
  assert.equal(hex(mqtt.publish('ab', new Uint8Array(200))).slice(0, 6), '30cc01');
  const got = [];
  const read = mqtt.reader((kind, body) => got.push([kind, body.length]));
  for (const b of [...mqtt.publish('ab', new Uint8Array(200)), 0x20, 2, 0, 0]) read(Uint8Array.of(b));
  assert.deepEqual(got, [[3, 204], [2, 2]]);
});

test('a phone that gets in by itself asks nobody', async () => {
  const point = broker();
  const { Connection, lines } = browser();
  const pc = new Pc({ storage: storage(PAIRING), Connection, Socket: point.Socket, points: ['wss://a'], pace: { ...PACE, headStart: 2000 } });
  const calling = pc.call();
  await until(() => lines[0] && lines[0].answer);
  lines[0].open();
  assert.ok(await calling);
  await wait(5);
  assert.deepEqual(point.asked, []);
  assert.equal(pc.pairing.called, false);
  pc.hangUp();
});

test('where the phone does not get in, the computer calls and says where it is', async () => {
  const point = broker();
  const there = await home(point);
  const { Connection, lines } = browser();
  const pc = new Pc({ storage: storage({ ...PAIRING, called: true }), Connection, Socket: point.Socket, points: ['wss://a', 'wss://b'], pace: { ...PACE, straight: 3000 } });
  const calling = pc.call();
  await until(() => lines[0]);
  lines[0].onAdded = () => lines[0].open();
  assert.ok(await calling);
  assert.deepEqual(lines[0].added, [{ candidate: 'candidate:3 1 udp 2130705919 81.2.69.7 4660 typ host', sdpMid: '7' }]);
  const { call, ...note } = there.calls.at(-1);
  assert.match(call, /^[0-9a-f]{32}$/);
  assert.deepEqual(note, { user: 'fone', password: 'abcdefghijklmnopqrstuvwx', places: [['0a-1b.local', 5000], ['81.2.69.160', 6000]] });
  assert.ok(pc.linked && !pc.relayed && pc.pairing.called);
  await until(() => !point.here.size);
  pc.hangUp();
});

test('where no way opens, the talk goes through the meeting point', async () => {
  const point = broker();
  const there = await home(point, { says: (q) => ({ twice: q.text + q.text }) });
  const { Connection, lines } = browser();
  let changes = 0;
  const pc = new Pc({ storage: storage({ ...PAIRING, called: true }), Connection, Socket: point.Socket, points: ['wss://a', 'wss://b'], pace: PACE, onChange: () => changes++ });
  assert.ok(await pc.call());
  assert.ok(pc.linked && pc.relayed && lines[0].closed);
  assert.equal(point.here.size, 1);
  const all = await Promise.all(['a', '书', 'c'].map((text) => pc.ask({ do: 'x', text })));
  assert.deepEqual(all.map((a) => a.twice), ['aa', '书书', 'cc']);
  assert.deepEqual(there.letters.map(([n]) => n), [0, 1, 2, 3]);
  /* a letter that got lost ends it, and the phone calls again */
  const before = changes;
  there.out++;
  await there.write('{}');
  await until(() => !pc.linked && changes > before);
  pc.hangUp();
  await until(() => !point.here.size);
  assert.equal(there.letters.at(-1)[1], '-');
});

test('the phone knows whether it is alone or the computer is silent', async () => {
  const lonely = broker({ refuses: true });
  const point = broker();
  for (const [Socket, missing] of [[lonely.Socket, 'alone'], [point.Socket, 'silent']]) {
    const pc = new Pc({ storage: storage({ ...PAIRING, called: true }), Connection: browser().Connection, Socket, points: ['wss://a'], pace: PACE });
    pc.held = true;
    pc.call();
    await until(() => pc.meeting && (missing === 'alone' || pc.meeting.met));
    await wait(5);
    pc.drop();
    assert.equal(pc.missing, missing);
    pc.hangUp();
  }
});

test('a meeting that is over before it began leaves nobody waiting', async () => {
  const point = broker();
  const meeting = new Meeting({ secret: SECRET, onAnswer: () => {}, Socket: point.Socket, points: ['wss://a'] });
  meeting.close();
  await wait(20);
  assert.deepEqual(point.asked, []);
  assert.match(await answer(PAIRING), /192\.168\.1\.20 41717 typ host\r\n$/);
});
