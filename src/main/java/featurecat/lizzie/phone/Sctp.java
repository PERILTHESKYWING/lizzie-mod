package featurecat.lizzie.phone;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.zip.CRC32C;

/**
 * Whole messages in order over single packets that may get lost: the part of SCTP (RFC 9260) a
 * browser's data channel needs (RFC 8831), for one channel agreed on beforehand and with the phone
 * as the one who opens. Used by the link's own thread only.
 */
final class Sctp {
  private static final int DATA = 0;
  private static final int INIT = 1;
  private static final int INIT_ACK = 2;
  private static final int SACK = 3;
  private static final int HEARTBEAT = 4;
  private static final int HEARTBEAT_ACK = 5;
  private static final int ABORT = 6;
  private static final int SHUTDOWN = 7;
  private static final int SHUTDOWN_ACK = 8;
  private static final int COOKIE_ECHO = 10;
  private static final int COOKIE_ACK = 11;

  private static final int LAST_PART = 1;
  private static final int FIRST_PART = 2;

  /** The kinds of message a data channel has; an empty text is sent as one zero byte. */
  private static final int TEXT = 51;

  private static final int EMPTY_TEXT = 56;

  private static final int PORT = 5000;
  private static final int STREAM = 0;
  private static final int HEADER = 12;

  /** The text in one packet, so that with everything around it 1200 bytes are enough. */
  static final int PART = 1100;

  private static final int WINDOW = 256 * 1024;
  private static final int MOST_AHEAD = 512;
  private static final int LONGEST_MESSAGE = 1 << 20;
  private static final long FIRST_WAIT = 500;
  private static final long SHORTEST_WAIT = 200;
  private static final long LONGEST_WAIT = 4000;
  private static final int MOST_TRIES = 8;

  /** A packet's worth of a message on its way. */
  private static final class Part {
    final int number;
    final byte[] chunk;
    long sent;
    int times;
    int passed;
    boolean arrived;

    Part(int number, byte[] chunk) {
      this.number = number;
      this.chunk = chunk;
    }
  }

  private final Consumer<byte[]> out;
  private final Consumer<String> in;
  private final int tag;
  private int peerTag;
  private boolean met;
  private boolean open;
  private boolean closed;

  /** The last part received without a gap before it. */
  private int received;

  private final Map<Integer, byte[]> ahead = new HashMap<>();
  private final ByteArrayOutputStream message = new ByteArrayOutputStream();

  private int next;
  private int sequence;
  private final Deque<Part> waiting = new ArrayDeque<>();
  private final Deque<Part> flying = new ArrayDeque<>();
  private int room = WINDOW;
  private double speed = 10 * PART;
  private double usual;
  private long patience = FIRST_WAIT;
  private long late;

  /**
   * @param out takes packets for the phone
   * @param in takes the phone's messages
   */
  Sctp(Consumer<byte[]> out, Consumer<String> in, SecureRandom random) {
    this.out = out;
    this.in = in;
    this.tag = random.nextInt() | 1;
    this.next = random.nextInt();
  }

  boolean isOpen() {
    return open && !closed;
  }

  boolean isClosed() {
    return closed;
  }

  void receive(byte[] packet, long now) {
    if (closed || packet.length < HEADER + 4) return;
    ByteBuffer all = ByteBuffer.wrap(packet);
    int sum = ByteBuffer.wrap(packet).order(ByteOrder.LITTLE_ENDIAN).getInt(8);
    all.putInt(8, 0);
    if (sum != checksum(packet)) return;
    boolean data = false;
    int at = HEADER;
    while (at + 4 <= packet.length && !closed) {
      int type = packet[at] & 0xFF;
      int flags = packet[at + 1] & 0xFF;
      int length = all.getShort(at + 2) & 0xFFFF;
      if (length < 4 || at + length > packet.length) return;
      // only a first greeting may come without our tag
      if (type != INIT && all.getInt(4) != tag) return;
      ByteBuffer chunk = all.slice(at + 4, length - 4);
      switch (type) {
        case INIT -> greet(chunk);
        case COOKIE_ECHO -> {
          if (!met) return;
          open = true;
          send(COOKIE_ACK, 0, new byte[0]);
        }
        case DATA -> {
          if (!open) return;
          data = true;
          take(chunk, flags);
        }
        case SACK -> arrived(chunk, now);
        case HEARTBEAT -> send(HEARTBEAT_ACK, 0, bytes(chunk));
        case SHUTDOWN -> {
          send(SHUTDOWN_ACK, 0, new byte[0]);
          closed = true;
        }
        case ABORT -> closed = true;
        default -> {
          // the two highest bits say whether the rest of the packet still counts
          if ((type & 0x80) == 0) return;
        }
      }
      at += length + 3 & ~3;
    }
    if (data && !closed) sendReceived();
    push(now);
  }

  private void greet(ByteBuffer chunk) {
    if (chunk.remaining() < 16) return;
    if (!met) {
      peerTag = chunk.getInt(0);
      room = chunk.getInt(4);
      received = chunk.getInt(12) - 1;
      met = true;
    } else if (chunk.getInt(0) != peerTag) {
      return;
    }
    ByteBuffer answer = ByteBuffer.allocate(16 + 8);
    answer.putInt(tag).putInt(WINDOW).putShort((short) 1024).putShort((short) 1024).putInt(next);
    // the cookie is for servers that must not remember anyone yet; DTLS already checked this one
    answer.putShort((short) 7).putShort((short) 8).putInt(tag);
    send(INIT_ACK, 0, answer.array());
  }

  /* ---- what the phone says ---- */

  private void take(ByteBuffer chunk, int flags) {
    if (chunk.remaining() < 12) return;
    int number = chunk.getInt(0);
    int distance = number - received;
    if (distance <= 0 || distance > MOST_AHEAD || ahead.containsKey(number)) return;
    byte[] whole = new byte[1 + chunk.remaining()];
    whole[0] = (byte) flags;
    chunk.get(0, whole, 1, chunk.remaining());
    ahead.put(number, whole);
    byte[] part;
    while ((part = ahead.remove(received + 1)) != null) {
      received++;
      add(part);
    }
  }

  /** The parts of one message always follow one another. */
  private void add(byte[] part) {
    if ((part[0] & FIRST_PART) != 0) message.reset();
    message.write(part, 13, part.length - 13);
    if (message.size() > LONGEST_MESSAGE) {
      abort();
      return;
    }
    if ((part[0] & LAST_PART) == 0) return;
    int kind = ByteBuffer.wrap(part).getInt(9);
    String text = message.toString(StandardCharsets.UTF_8);
    message.reset();
    if (kind == TEXT) in.accept(text);
  }

  private void sendReceived() {
    List<int[]> gaps = new ArrayList<>();
    if (!ahead.isEmpty()) {
      int[] offsets = ahead.keySet().stream().mapToInt(n -> n - received).sorted().toArray();
      for (int offset : offsets) {
        int[] last = gaps.isEmpty() ? null : gaps.get(gaps.size() - 1);
        if (last != null && last[1] == offset - 1) last[1] = offset;
        else if (gaps.size() < 64) gaps.add(new int[] {offset, offset});
      }
    }
    ByteBuffer body = ByteBuffer.allocate(12 + 4 * gaps.size());
    body.putInt(received).putInt(WINDOW).putShort((short) gaps.size()).putShort((short) 0);
    for (int[] gap : gaps) body.putShort((short) gap[0]).putShort((short) gap[1]);
    send(SACK, 0, body.array());
  }

  /* ---- what we say ---- */

  /** Sends a message; it arrives whole and after those before it. */
  void send(String text, long now) {
    if (closed) return;
    byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
    int kind = bytes.length == 0 ? EMPTY_TEXT : TEXT;
    if (bytes.length == 0) bytes = new byte[1];
    for (int from = 0; from < bytes.length; from += PART) {
      int size = Math.min(PART, bytes.length - from);
      int flags = (from == 0 ? FIRST_PART : 0) | (from + size == bytes.length ? LAST_PART : 0);
      ByteBuffer body = ByteBuffer.allocate(12 + size);
      body.putInt(next).putShort((short) STREAM).putShort((short) sequence).putInt(kind);
      body.put(bytes, from, size);
      waiting.add(new Part(next++, chunk(DATA, flags, body.array())));
    }
    sequence++;
    push(now);
  }

  /** Sends what the way and the phone have room for. */
  private void push(long now) {
    if (!open || closed) return;
    int underway = 0;
    for (Part part : flying) if (!part.arrived) underway += PART;
    while (!waiting.isEmpty()
        && (underway == 0 || underway + PART <= Math.min(speed, Math.max(0, room)))) {
      Part part = waiting.poll();
      if (flying.isEmpty()) late = now + patience;
      flying.add(part);
      launch(part, now);
      underway += PART;
    }
  }

  private void launch(Part part, long now) {
    part.sent = now;
    part.times++;
    part.passed = 0;
    packet(part.chunk);
  }

  private void arrived(ByteBuffer chunk, long now) {
    if (chunk.remaining() < 12) return;
    int upTo = chunk.getInt(0);
    int gaps = chunk.getShort(8) & 0xFFFF;
    if (chunk.remaining() < 12 + 4 * gaps) return;
    boolean progress = false;
    while (!flying.isEmpty() && flying.peek().number - upTo <= 0) {
      progress |= landed(flying.poll(), now);
    }
    int highest = upTo;
    for (int i = 0; i < gaps; i++) {
      int from = upTo + (chunk.getShort(12 + 4 * i) & 0xFFFF);
      int to = upTo + (chunk.getShort(14 + 4 * i) & 0xFFFF);
      for (Part part : flying) {
        if (part.number - from >= 0 && part.number - to <= 0) {
          progress |= landed(part, now);
          if (part.number - highest > 0) highest = part.number;
        }
      }
    }
    int underway = 0;
    for (Part part : flying) if (!part.arrived) underway += PART;
    room = chunk.getInt(4) - underway;
    if (progress) late = now + patience;
    boolean lost = false;
    for (Part part : flying) {
      if (part.arrived || part.number - highest >= 0 || ++part.passed < 3) continue;
      launch(part, now);
      lost = true;
    }
    if (lost) speed = Math.max(4 * PART, speed / 2);
  }

  /** Whether this is news. */
  private boolean landed(Part part, long now) {
    if (part.arrived) return false;
    part.arrived = true;
    speed = Math.min(WINDOW, speed + PART);
    if (part.times == 1) {
      long took = now - part.sent;
      usual = usual == 0 ? took : usual * 0.875 + took * 0.125;
      patience = Math.max(SHORTEST_WAIT, Math.min(LONGEST_WAIT, Math.round(usual * 2 + 100)));
    }
    return true;
  }

  /** Sends again what nobody confirmed in time. */
  void tick(long now) {
    if (closed || !open || flying.isEmpty() || now < late) return;
    speed = Math.max(2 * PART, speed / 2);
    patience = Math.min(LONGEST_WAIT, patience * 2);
    late = now + patience;
    int sent = 0;
    for (Part part : flying) {
      if (part.arrived) continue;
      if (part.times >= MOST_TRIES) {
        abort();
        return;
      }
      launch(part, now);
      if (++sent * PART >= speed) break;
    }
  }

  /** Whether something is still on its way or waits for it. */
  boolean isBusy() {
    return !flying.isEmpty() || !waiting.isEmpty();
  }

  void abort() {
    if (closed) return;
    if (met) send(ABORT, 0, new byte[0]);
    closed = true;
  }

  /* ---- packets ---- */

  private void send(int type, int flags, byte[] body) {
    packet(chunk(type, flags, body));
  }

  private static byte[] chunk(int type, int flags, byte[] body) {
    ByteBuffer chunk = ByteBuffer.allocate(4 + body.length + 3 & ~3);
    chunk.put((byte) type).put((byte) flags).putShort((short) (4 + body.length)).put(body);
    return chunk.array();
  }

  private void packet(byte[] chunk) {
    ByteBuffer packet = ByteBuffer.allocate(HEADER + chunk.length);
    packet.putShort((short) PORT).putShort((short) PORT).putInt(peerTag).putInt(0).put(chunk);
    int sum = checksum(packet.array());
    packet.order(ByteOrder.LITTLE_ENDIAN).putInt(8, sum);
    out.accept(packet.array());
  }

  /** The checksum of a packet whose own checksum field is zero. */
  static int checksum(byte[] packet) {
    CRC32C crc = new CRC32C();
    crc.update(packet);
    return (int) crc.getValue();
  }

  private static byte[] bytes(ByteBuffer chunk) {
    byte[] bytes = new byte[chunk.remaining()];
    chunk.get(0, bytes);
    return bytes;
  }
}
