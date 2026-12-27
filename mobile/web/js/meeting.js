/**
 * Where the phone calls your computer when it does not get in by itself. A firewall or a router
 * keeps strangers out, but it lets in the answer to what went out from the computer first. So the
 * phone leaves a note at a public meeting point (an MQTT broker) that the computer listens to, and
 * the computer calls the phone. If no way opens at all, the talk goes through the meeting point.
 *
 * Whatever lies there is closed with a key from the code on the computer's screen (AES-GCM), under
 * a topic that tells nobody whose it is. The computer's side is `phone/MeetingPoints.java` and
 * `phone/Reception.java`.
 */

/** Each may be away for a day, so both sides go to all of them. */
export const POINTS = [
  'wss://broker.emqx.io:8084/mqtt',
  'wss://broker.hivemq.com:8884/mqtt',
  'wss://test.mosquitto.org:8081/mqtt',
];

/** Tell the phone how it looks from outside, for the note. */
export const OUTSIDE = ['stun:stun.l.google.com:19302', 'stun:stun.cloudflare.com:3478'];

const AGAIN = 2500;
const STILL_THERE = 15_000;
const SILENT = 45_000;

const CALL = 1;
const TALK = 2;
const PHONE = 1;
const COMPUTER = 2;
const GOODBYE = '-';

const bytes = (text) => new TextEncoder().encode(text);
const hex = (all) => Array.from(all, (b) => b.toString(16).padStart(2, '0')).join('');
const unhex = (text) => Uint8Array.from(text.match(/../g), (b) => parseInt(b, 16));
const random = (count) => crypto.getRandomValues(new Uint8Array(count));

/** What both sides make of the code's secret for one use, in hexadecimal digits. */
export async function derived(secret, use) {
  return hex(new Uint8Array(await crypto.subtle.digest('SHA-256', new Uint8Array([...unhex(secret), ...bytes(use)]))));
}

/** Closes letters, and opens those of the other side. */
export class Seal {
  static async of(key) {
    return new Seal(await crypto.subtle.importKey('raw', unhex(key), 'AES-GCM', false, ['encrypt', 'decrypt']));
  }

  constructor(key) {
    this.key = key;
  }

  async close(from, nonce, text) {
    return new Uint8Array(await crypto.subtle.encrypt(Seal.how(from, nonce), this.key, bytes(text)));
  }

  /** What a letter says, or null when it is from someone else or was changed. */
  async open(from, nonce, closed) {
    try {
      return new TextDecoder().decode(await crypto.subtle.decrypt(Seal.how(from, nonce), this.key, closed));
    } catch {
      return null;
    }
  }

  static how(from, nonce) {
    return { name: 'AES-GCM', iv: nonce, additionalData: Uint8Array.of(from), tagLength: 128 };
  }

  /** For the `number`th letter of one side, where a key serves one call only. */
  static nonce(from, number) {
    const nonce = new Uint8Array(12);
    nonce[0] = from;
    new DataView(nonce.buffer).setUint32(8, number);
    return nonce;
  }
}

/** The few words of MQTT 3.1.1 that this takes. */
export const mqtt = {
  WELCOME: 2,
  NOTE: 3,
  LISTENING: 9,

  packet(kind, ...parts) {
    const size = parts.reduce((n, p) => n + p.length, 0);
    const head = [kind];
    let left = size;
    do {
      head.push(left > 127 ? (left & 127) | 128 : left);
      left >>>= 7;
    } while (left > 0);
    const all = new Uint8Array(head.length + size);
    all.set(head);
    let at = head.length;
    for (const part of parts) {
      all.set(part, at);
      at += part.length;
    }
    return all;
  },

  text(text) {
    const b = bytes(text);
    return Uint8Array.of(b.length >> 8, b.length & 255, ...b);
  },

  hello: (name) => mqtt.packet(0x10, mqtt.text('MQTT'), [4, 2, 0, 60], mqtt.text(name)),
  listen: (topic) => mqtt.packet(0x82, [0, 1], mqtt.text(topic), [0]),
  publish: (topic, note) => mqtt.packet(0x30, mqtt.text(topic), note),

  /** Puts packets together again; the web cuts them as it likes. Returns what takes the next bytes. */
  reader(take) {
    let rest = new Uint8Array(0);
    return (data) => {
      const all = new Uint8Array(rest.length + data.length);
      all.set(rest);
      all.set(data, rest.length);
      let at = 0;
      for (;;) {
        let length = 0;
        let from = at + 1;
        let whole = false;
        for (let shift = 0; from < all.length && !whole; shift += 7) {
          if (shift > 21) throw new Error('Not MQTT.');
          length |= (all[from] & 127) << shift;
          whole = all[from++] < 128;
        }
        if (!whole || from + length > all.length) break;
        take(all[at] >> 4, all.slice(from, from + length));
        at = from + length;
      }
      rest = all.slice(at);
    };
  },
};

/** One call to the computer. */
export class Meeting {
  /**
   * @param secret the code's
   * @param onAnswer called with the places the computer is at, each [address, port], maybe twice
   * @param onMet called once a meeting point let us in
   */
  constructor({ secret, onAnswer, onMet = () => {}, Socket = globalThis.WebSocket, points = POINTS }) {
    Object.assign(this, { secret, onAnswer, onMet, Socket });
    this.id = hex(random(16));
    /** The computer's part of the call's name, once it answered and will talk here too. */
    this.ours = null;
    this.answered = false;
    /** Whether any meeting point let us in. */
    this.met = false;
    this.over = false;
    this.note = null;
    /** Where the computer answered first. */
    this.spot = null;
    this.channel = null;
    this.spots = [];
    this.begun = this.begin(points);
    this.timer = setInterval(() => !this.answered && this.leave(), AGAIN);
  }

  async begin(points) {
    const { secret } = this;
    const [topic, key] = await Promise.all([derived(secret, 'topic'), derived(secret, 'notes')]);
    this.topic = topic.slice(0, 32);
    this.notes = await Seal.of(key);
    if (!this.over) this.spots = points.map((where) => this.visit(where)).filter(Boolean);
  }

  visit(where) {
    let socket;
    try {
      socket = new this.Socket(where, 'mqtt');
    } catch {
      return null;
    }
    socket.binaryType = 'arraybuffer';
    const spot = { socket, listening: false, reading: Promise.resolve() };
    const read = mqtt.reader((kind, body) => this.packet(spot, kind, body));
    socket.onopen = () => socket.send(mqtt.hello(hex(random(10))));
    socket.onmessage = ({ data }) => {
      try {
        read(new Uint8Array(data));
      } catch {
        socket.close();
      }
    };
    socket.onclose = () => {
      spot.listening = false;
      if (this.spot === spot && this.channel) this.end();
    };
    return spot;
  }

  packet(spot, kind, body) {
    if (this.over) return;
    if (kind === mqtt.WELCOME) {
      if (body[1] === 0) spot.socket.send(mqtt.listen(`${this.topic}/${this.id}`));
      else spot.socket.close();
    } else if (kind === mqtt.LISTENING) {
      if (body[2] !== 0) {
        spot.socket.close();
        return;
      }
      spot.listening = true;
      this.leave(spot);
      if (this.met) return;
      this.met = true;
      this.onMet();
    } else if (kind === mqtt.NOTE) {
      const note = body.slice(2 + body[0] * 256 + body[1]);
      /* opening takes a moment, and the order counts */
      spot.reading = spot.reading.then(() => this.read(spot, note)).catch(() => {});
    }
  }

  /** Calls the computer, or tells it more: {user, password, places} of this phone's side. */
  call(note) {
    this.note = note;
    this.leave();
  }

  async leave(only = null) {
    const { note, id } = this;
    const spots = (only ? [only] : this.spots).filter((spot) => spot.listening);
    if (!note || !spots.length) return;
    const nonce = random(12);
    const closed = await this.notes.close(PHONE, nonce, JSON.stringify({ call: id, ...note }));
    for (const spot of spots) this.send(spot, 'c', Uint8Array.of(CALL, ...nonce, ...closed));
  }

  send(spot, to, note) {
    if (spot.socket.readyState === 1) spot.socket.send(mqtt.publish(`${this.topic}/${to}`, note));
  }

  async read(spot, note) {
    if (note[0] === CALL) {
      const text = await this.notes.open(COMPUTER, note.slice(1, 13), note.slice(13));
      const said = text && JSON.parse(text);
      if (!said || said.call !== this.id || this.over) return;
      this.answered = true;
      this.spot ||= spot;
      if (said.ours) this.ours = said.ours;
      this.onAnswer(said.places || []);
    } else if (note[0] === TALK && this.channel && spot === this.spot) {
      await this.channel.read(note);
    }
  }

  /** Talks through the meeting point from now on; the channel is used like a data channel. */
  async talk() {
    const seal = await Seal.of(await derived(this.secret, `call ${this.id} ${this.ours}`));
    if (this.over || !this.spot.listening) throw new Error('The meeting point is gone.');
    clearInterval(this.timer);
    for (const spot of this.spots) if (spot !== this.spot) spot.socket.close();
    const head = [TALK, ...unhex(this.id)];
    let out = 0;
    let next = 0;
    let heard = Date.now();
    let sending = Promise.resolve();
    const channel = {
      readyState: 'open',
      onmessage: null,
      onclose: null,
      send: (text) => {
        const number = out++;
        sending = sending.then(async () => {
          const closed = await seal.close(PHONE, Seal.nonce(PHONE, number), text);
          const note = new Uint8Array(head.length + 4 + closed.length);
          note.set(head);
          new DataView(note.buffer).setUint32(head.length, number);
          note.set(closed, head.length + 4);
          this.send(this.spot, 'c', note);
        }).catch(() => this.end());
      },
      read: async (note) => {
        const number = new DataView(note.buffer, note.byteOffset).getUint32(head.length);
        const text = await seal.open(COMPUTER, Seal.nonce(COMPUTER, number), note.slice(head.length + 4));
        if (text === null || number < next || channel.readyState !== 'open') return;
        heard = Date.now();
        /* a letter that is missing will not come any more */
        if (number > next++ || text === GOODBYE) this.end();
        else if (text && channel.onmessage) channel.onmessage({ data: text });
      },
    };
    this.channel = channel;
    this.timer = setInterval(() => {
      if (Date.now() - heard > SILENT) this.end();
      else channel.send('');
    }, STILL_THERE);
    return channel;
  }

  /** The talk broke off or is over. */
  end() {
    const { channel } = this;
    this.close();
    if (channel && channel.onclose) channel.onclose();
  }

  close() {
    if (this.over) return;
    this.over = true;
    clearInterval(this.timer);
    const { channel, spot } = this;
    const shut = () => {
      for (const { socket } of this.spots) {
        socket.onclose = null;
        socket.close();
      }
    };
    if (!channel || channel.readyState !== 'open') {
      shut();
      return;
    }
    channel.send(GOODBYE);
    channel.readyState = 'closed';
    /* the goodbye is closed first, which takes a moment */
    spot.socket.onclose = null;
    setTimeout(shut, 200);
  }
}
