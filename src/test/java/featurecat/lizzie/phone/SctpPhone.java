package featurecat.lizzie.phone;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.function.Consumer;

/** The browser's side of {@link Sctp}, as far as the tests need it: it opens and sends again. */
final class SctpPhone {
  private static final int TAG = 0x1234567;
  private static final int PART = 1000;

  final List<String> heard = new ArrayList<>();
  boolean open;
  boolean over;
  int answered;
  private final Consumer<byte[]> out;
  private final SortedMap<Integer, byte[]> flying = new TreeMap<>();
  private final SortedMap<Integer, byte[]> ahead = new TreeMap<>();
  private final ByteArrayOutputStream message = new ByteArrayOutputStream();
  private byte[] cookie;
  private int peer;
  private int next = 100;
  private int sequence;
  private int received;

  SctpPhone(Consumer<byte[]> out) {
    this.out = out;
  }

  /** Says again whatever has had no answer yet. */
  void tick() {
    if (cookie == null) {
      ByteBuffer hello = ByteBuffer.allocate(16);
      hello.putInt(TAG).putInt(200_000).putShort((short) 16).putShort((short) 16).putInt(next);
      packet(0, chunk(1, 0, hello.array()));
    } else if (!open) {
      packet(peer, chunk(10, 0, cookie));
    } else {
      flying.values().stream().limit(20).toList().forEach(chunk -> packet(peer, chunk));
    }
  }

  void send(String text) {
    byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
    for (int from = 0; from < bytes.length; from += PART) {
      int size = Math.min(PART, bytes.length - from);
      int flags = (from == 0 ? 2 : 0) | (from + size == bytes.length ? 1 : 0);
      ByteBuffer body = ByteBuffer.allocate(12 + size);
      body.putInt(next).putShort((short) 0).putShort((short) sequence).putInt(51);
      body.put(bytes, from, size);
      byte[] chunk = chunk(0, flags, body.array());
      flying.put(next++, chunk);
      if (open) packet(peer, chunk);
    }
    sequence++;
  }

  void receive(byte[] packet) {
    ByteBuffer all = ByteBuffer.wrap(packet.clone());
    int sum = ByteBuffer.wrap(packet).order(ByteOrder.LITTLE_ENDIAN).getInt(8);
    all.putInt(8, 0);
    if (sum != Sctp.checksum(all.array())) throw new AssertionError("checksum");
    if (all.getInt(4) != TAG) throw new AssertionError("tag");
    int at = 12;
    while (at < packet.length) {
      int length = all.getShort(at + 2) & 0xFFFF;
      ByteBuffer chunk = all.slice(at + 4, length - 4);
      switch (packet[at]) {
        case 0 -> take(chunk, packet[at + 1]);
        case 2 -> {
          peer = chunk.getInt(0);
          received = chunk.getInt(12) - 1;
          if (chunk.getShort(16) != 7) throw new AssertionError("no cookie");
          cookie = new byte[chunk.getShort(18) - 4];
          chunk.get(20, cookie);
          tick();
        }
        case 3 -> {
          answered++;
          int upTo = chunk.getInt(0);
          flying.headMap(upTo + 1).clear();
          for (int i = 0; i < chunk.getShort(8); i++) {
            int from = upTo + chunk.getShort(12 + 4 * i);
            int to = upTo + chunk.getShort(14 + 4 * i);
            flying.subMap(from, to + 1).clear();
          }
        }
        case 6 -> over = true;
        case 11 -> {
          if (!open) {
            open = true;
            tick();
          }
        }
        default -> {}
      }
      at += length + 3 & ~3;
    }
  }

  private void take(ByteBuffer chunk, int flags) {
    byte[] whole = new byte[1 + chunk.remaining()];
    whole[0] = (byte) flags;
    chunk.get(0, whole, 1, chunk.remaining());
    int number = chunk.getInt(0) - received;
    if (number > 0) ahead.put(number + received, whole);
    byte[] part;
    while ((part = ahead.remove(received + 1)) != null) {
      received++;
      if ((part[0] & 2) != 0) message.reset();
      message.write(part, 13, part.length - 13);
      if ((part[0] & 1) != 0) heard.add(message.toString(StandardCharsets.UTF_8));
    }
    ByteBuffer body = ByteBuffer.allocate(12 + 4 * ahead.size());
    body.putInt(received).putInt(200_000).putShort((short) ahead.size()).putShort((short) 0);
    for (int early : ahead.keySet()) {
      body.putShort((short) (early - received)).putShort((short) (early - received));
    }
    packet(peer, chunk(3, 0, body.array()));
  }

  private static byte[] chunk(int type, int flags, byte[] body) {
    ByteBuffer chunk = ByteBuffer.allocate(4 + body.length + 3 & ~3);
    chunk.put((byte) type).put((byte) flags).putShort((short) (4 + body.length)).put(body);
    return chunk.array();
  }

  private void packet(int tag, byte[] chunk) {
    ByteBuffer packet = ByteBuffer.allocate(12 + chunk.length);
    packet.putShort((short) 5000).putShort((short) 5000).putInt(tag).putInt(0).put(chunk);
    int sum = Sctp.checksum(packet.array());
    packet.order(ByteOrder.LITTLE_ENDIAN).putInt(8, sum);
    out.accept(packet.array());
  }
}
