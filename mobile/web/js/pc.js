/**
 * Lizzie on your computer, thinking for the phone. The code on the computer's screen says where it
 * is and how to be sure of it; from then on both talk straight to each other over an encrypted data
 * channel (WebRTC), with no server in between. What the computer cannot do now, the phone does.
 */

const KEPT = 'lizzie-pc';
/** A computer that does not answer by then is off, asleep or somewhere else. */
const PATIENCE = 9000;
/** The computer puts its engine away after four minutes without questions. */
const AWAKE = 200_000;
/** An engine that could not start over there is left alone for a while. */
const AGAIN = 60_000;
const COMING_BACK = 15_000;
const RETRIES = [3000, 8000, 20_000, 60_000];

/** The computer is not there, or no longer. */
export class Lost extends Error {}

const hex = (bytes) => Array.from(bytes, (b) => b.toString(16).padStart(2, '0')).join('');

/** Reads the code of the computer: {port, fingerprint, secret, addresses, name}, or null. */
export function understand(text) {
  const m = /(?:#pc=|^\s*)([\w-]{70,400})\s*$/.exec(text || '');
  if (!m) return null;
  let bytes;
  try {
    bytes = Uint8Array.from(atob(m[1].replace(/-/g, '+').replace(/_/g, '/')), (c) => c.charCodeAt(0));
  } catch {
    return null;
  }
  if (bytes[0] !== 1 || bytes.length < 52) return null;
  const count = bytes[51];
  const end = 52 + 4 * count;
  if (bytes.length < end) return null;
  return {
    port: bytes[1] * 256 + bytes[2],
    fingerprint: hex(bytes.subarray(3, 35)),
    secret: hex(bytes.subarray(35, 51)),
    addresses: Array.from({ length: count }, (_, i) => bytes.subarray(52 + 4 * i, 56 + 4 * i).join('.')),
    name: new TextDecoder().decode(bytes.subarray(end)),
  };
}

async function derived(secret, use) {
  const bytes = secret.match(/../g).map((b) => parseInt(b, 16));
  const all = new Uint8Array([...bytes, ...new TextEncoder().encode(use)]);
  return hex(new Uint8Array(await crypto.subtle.digest('SHA-256', all)));
}

/** What the computer would have answered to our offer; it is all in the code already. */
export async function answer({ port, fingerprint, secret, addresses }, mid = '0') {
  const name = (await derived(secret, 'name')).slice(0, 8);
  const password = (await derived(secret, 'password')).slice(0, 32);
  return [
    'v=0', 'o=- 1 1 IN IP4 0.0.0.0', 's=-', 't=0 0', 'a=ice-lite', `a=group:BUNDLE ${mid}`,
    'm=application 9 UDP/DTLS/SCTP webrtc-datachannel', 'c=IN IP4 0.0.0.0', `a=mid:${mid}`,
    `a=ice-ufrag:${name}`, `a=ice-pwd:${password}`,
    `a=fingerprint:sha-256 ${fingerprint.toUpperCase().match(/../g).join(':')}`,
    'a=setup:passive', 'a=sctp-port:5000', 'a=max-message-size:262144',
    ...addresses.map((a, i) => `a=candidate:${i + 1} 1 udp ${2130706431 - i * 256} ${a} ${port} typ host`),
    'a=end-of-candidates', '',
  ].join('\r\n');
}

/** The computer's numbers as the app keeps them: Black's side for the position, the player's for moves. */
export function asAnalysis(found, toMove) {
  const black = toMove === 1;
  return {
    visits: found.visits,
    winrate: 100 * (black ? found.winrate : 1 - found.winrate),
    score: black ? found.lead : -found.lead,
    moves: found.moves.map((m) => ({
      point: m.point, visits: m.visits, winrate: 100 * m.winrate, score: m.lead, prior: m.prior, pv: m.line,
    })),
    ownership: found.ownership ? found.ownership.map((v) => (black ? v : -v)) : null,
  };
}

/** Browsers send no message longer than 256 KB; this many letters always fit. */
const PIECE = 60_000;

export function* pieces(text) {
  if (text.length <= PIECE) {
    yield text;
    return;
  }
  for (let from = 0; from < text.length;) {
    let to = Math.min(text.length, from + PIECE);
    /* a letter outside the first 65536 is two halves that must stay together */
    if (to < text.length && /[\uD800-\uDBFF]/.test(text[to - 1])) to--;
    yield (to < text.length ? '+' : '.') + text.slice(from, to);
    from = to;
  }
}

export class Pc {
  /**
   * @param storage where the pairing is kept
   * @param onChange the computer came, went, woke up or fell asleep
   */
  constructor({ storage = localStorage, onChange = () => {}, Connection = globalThis.RTCPeerConnection } = {}) {
    Object.assign(this, { storage, onChange, Connection });
    this.pairing = null;
    try {
      this.pairing = JSON.parse(storage.getItem(KEPT));
    } catch {
      /* no computer yet */
    }
    this.line = null;
    this.channel = null;
    this.calling = null;
    /** What the computer said of itself: {name, version}. */
    this.about = null;
    /** Why the engine over there does not start. */
    this.trouble = null;
    this.answered = -Infinity;
    this.failed = -Infinity;
    this.waking = null;
    this.waits = new Map();
    this.last = 0;
    this.tries = 0;
    this.timer = 0;
    this.held = false;
    /** Whether the human network is over there. */
    this.human = true;
    /** Visits a second, as measured over the last searches. */
    this.speed = 0;
    this.busy = { since: 0, visits: 0, running: 0 };
  }

  get paired() {
    return !!this.pairing;
  }

  get linked() {
    return !!this.about && !!this.channel && this.channel.readyState === 'open';
  }

  /** Whether the engine over there is running, so an answer comes at once. */
  get awake() {
    return this.linked && Date.now() - this.answered < AWAKE;
  }

  get name() {
    return (this.about && this.about.name) || (this.pairing && this.pairing.name) || 'your PC';
  }

  /** Pairs with the computer whose code this is; false when it is none. */
  pair(text) {
    const pairing = understand(text);
    if (!pairing) return false;
    this.hangUp();
    this.keep(pairing);
    this.call();
    return true;
  }

  forget() {
    this.hangUp();
    this.keep(null);
    this.onChange();
  }

  keep(pairing) {
    this.pairing = pairing;
    try {
      if (pairing) this.storage.setItem(KEPT, JSON.stringify(pairing));
      else this.storage.removeItem(KEPT);
    } catch {
      /* a private window forgets it with everything else */
    }
  }

  /** Connects, unless that is done or under way. Resolves with whether it worked. */
  call() {
    clearTimeout(this.timer);
    if (!this.pairing || !this.Connection) return Promise.resolve(false);
    if (this.linked) return Promise.resolve(true);
    if (this.calling) return this.calling;
    const { pairing } = this;
    const calling = this.connect(pairing).then(() => {
      this.tries = 0;
      return true;
    }, () => {
      /* another computer may have been paired meanwhile */
      if (this.calling === calling) {
        this.drop();
        this.again();
      }
      return false;
    }).finally(() => {
      if (this.calling === calling) this.calling = null;
      this.onChange();
    });
    this.calling = calling;
    this.onChange();
    return calling;
  }

  /** Tries again later, less often each time, while the app is on the screen. */
  again() {
    clearTimeout(this.timer);
    if (this.held || !this.pairing) return;
    this.timer = setTimeout(() => this.call(), RETRIES[Math.min(this.tries++, RETRIES.length - 1)]);
  }

  /** While the app is off the screen nothing is tried; coming back tries at once. */
  hold(on) {
    this.held = on;
    clearTimeout(this.timer);
    if (on || !this.pairing) return;
    this.tries = 0;
    if (!this.linked) {
      this.call();
      return;
    }
    /* a line that slept with the phone may be dead without knowing it */
    this.ask({ do: 'hello' }, 3000).catch(() => {
      this.drop();
      this.call();
    });
  }

  async connect(pairing) {
    const line = new this.Connection({ iceServers: [] });
    this.line = line;
    const channel = line.createDataChannel('lizzie', { negotiated: true, id: 0 });
    this.channel = channel;
    const opened = new Promise((yes, no) => {
      channel.onopen = yes;
      channel.onclose = () => no(new Lost());
      setTimeout(() => no(new Lost()), PATIENCE);
    });
    opened.catch(() => {});
    channel.onmessage = ({ data }) => this.channel === channel && this.heard(JSON.parse(data));
    await line.setLocalDescription(await line.createOffer());
    const mid = (/^a=mid:(\S+)/m.exec(line.localDescription.sdp) || [])[1] || '0';
    await line.setRemoteDescription({ type: 'answer', sdp: await answer(pairing, mid) });
    await opened;
    channel.onclose = () => {
      if (this.channel !== channel) return;
      this.drop();
      this.again();
      this.onChange();
    };
    const about = await this.ask({ do: 'hello', key: await derived(pairing.secret, 'key') }, PATIENCE);
    this.about = about;
    /* the router may give the computer another address one day; it says so while both are here */
    if (Array.isArray(about.addresses) && about.addresses.length) {
      this.keep({ ...pairing, port: about.port || pairing.port, addresses: about.addresses, name: about.name || pairing.name });
    }
  }

  drop() {
    const { line, waits } = this;
    this.line = null;
    this.channel = null;
    this.about = null;
    this.waits = new Map();
    this.busy = { since: 0, visits: 0, running: 0 };
    if (line) line.close();
    for (const { no } of waits.values()) no(new Lost(`The connection to ${this.name} was lost.`));
  }

  hangUp() {
    clearTimeout(this.timer);
    this.calling = null;
    this.drop();
    this.answered = this.failed = -Infinity;
    this.trouble = null;
    this.human = true;
    this.tries = 0;
  }

  /** Asks one question; the answer may take as long as a search does. */
  ask(question, patience = 200_000) {
    const { channel, waits } = this;
    if (!channel || channel.readyState !== 'open') return Promise.reject(new Lost(`${this.name} is not connected.`));
    const id = ++this.last;
    return new Promise((yes, no) => {
      const late = setTimeout(() => {
        waits.delete(id);
        no(new Lost(`${this.name} did not answer.`));
      }, patience);
      const end = (then) => (v) => {
        clearTimeout(late);
        then(v);
      };
      waits.set(id, { yes: end(yes), no: end(no) });
      for (const piece of pieces(JSON.stringify({ ...question, id }))) channel.send(piece);
    });
  }

  heard(said) {
    const wait = this.waits.get(said.id);
    if (!wait) return;
    this.waits.delete(said.id);
    if (said.human === false) this.human = false;
    if (said.error) wait.no(new Error(said.error));
    else wait.yes(said);
  }

  /** Starts the engine over there. Resolves with whether it runs. */
  wake() {
    if (this.awake) return Promise.resolve(true);
    if (!this.linked || Date.now() - this.failed < AGAIN) return Promise.resolve(false);
    this.waking ||= this.ask({ do: 'wake' }).then(() => {
      this.answered = Date.now();
      this.trouble = null;
      return true;
    }, (error) => {
      if (!(error instanceof Lost)) {
        this.trouble = error.message;
        this.failed = Date.now();
      }
      return false;
    }).finally(() => {
      this.waking = null;
      this.onChange();
    });
    return this.waking;
  }

  /** After a lost line: waits until the computer is there again and its engine runs. */
  async back(stop = () => false) {
    for (let left = COMING_BACK; left > 0 && !stop();) {
      const from = Date.now();
      if ((await this.call()) && (await this.wake())) return true;
      await new Promise((go) => setTimeout(go, 500));
      /* the time the phone sleeps in between does not count */
      left -= Math.min(Date.now() - from, PATIENCE + 1000);
    }
    return false;
  }

  /** Searches a position; the analysis as the app keeps it. */
  async search(position, visits) {
    const { busy } = this;
    if (!busy.running++) Object.assign(busy, { since: performance.now(), visits: 0 });
    try {
      const found = await this.ask({ do: 'search', ...position.question(), visits, ownership: true });
      this.answered = Date.now();
      busy.visits += found.visits;
      const took = performance.now() - busy.since;
      if (took > 200) this.speed = (1000 * busy.visits) / took;
      return asAnalysis(found, position.toMove);
    } finally {
      busy.running--;
    }
  }

  /** One look with the human network, like the phone's own. */
  async look(position, { profile }) {
    const v = await this.ask({ do: 'look', ...position.question(), profile });
    this.answered = Date.now();
    const black = position.toMove === 1;
    return {
      policy: Float32Array.from(v.policy, (p) => Math.max(0, p)),
      blackWin: black ? v.winrate : 1 - v.winrate,
      blackLead: black ? v.lead : -v.lead,
      ownership: Float32Array.from(v.ownership, (o) => (black ? o : -o)),
    };
  }
}
