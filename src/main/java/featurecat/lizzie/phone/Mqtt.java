package featurecat.lizzie.phone;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The few words of MQTT 3.1.1 that it takes to leave notes at a public meeting point and to pick
 * them up: say hello, listen to a topic, publish, and show that one is still there.
 */
final class Mqtt {
  static final int WELCOME = 2;
  static final int NOTE = 3;
  static final int LISTENING = 9;
  static final int STILL_THERE = 13;

  /** More than any note of ours; a stranger must not fill the memory. */
  private static final int LONGEST = 1 << 20;

  private Mqtt() {}

  /** One packet: its kind and what follows the length. */
  record Packet(int kind, byte[] body) {
    /** Whether a hello or a wish to listen was granted. */
    boolean isGranted() {
      if (kind == WELCOME) return body.length == 2 && body[1] == 0;
      return kind == LISTENING && body.length == 3 && body[2] == 0;
    }

    /** What a {@link #NOTE} says; null when it is broken. */
    byte[] note() {
      if (body.length < 2) return null;
      int from = 2 + (ByteBuffer.wrap(body).getShort() & 0xFFFF);
      return from > body.length ? null : Arrays.copyOfRange(body, from, body.length);
    }
  }

  /** A hello; without a word for {@code seconds} the other side gives us up. */
  static byte[] hello(String name, int seconds) {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    text(out, "MQTT");
    out.write(4);
    out.write(2); // nothing is kept for us while we are away
    out.write(seconds >>> 8);
    out.write(seconds);
    text(out, name);
    return packet(0x10, out);
  }

  static byte[] listen(String topic) {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    out.write(0);
    out.write(1);
    text(out, topic);
    out.write(0);
    return packet(0x82, out);
  }

  static byte[] publish(String topic, byte[] note) {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    text(out, topic);
    out.writeBytes(note);
    return packet(0x30, out);
  }

  static byte[] stillThere() {
    return new byte[] {(byte) 0xC0, 0};
  }

  private static void text(ByteArrayOutputStream out, String text) {
    byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
    out.write(bytes.length >>> 8);
    out.write(bytes.length);
    out.writeBytes(bytes);
  }

  private static byte[] packet(int kind, ByteArrayOutputStream body) {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    out.write(kind);
    int left = body.size();
    do {
      out.write(left > 127 ? left & 127 | 128 : left);
      left >>>= 7;
    } while (left > 0);
    out.writeBytes(body.toByteArray());
    return out.toByteArray();
  }

  /** Puts packets together again; the web cuts them as it likes. */
  static final class Reader {
    private byte[] rest = new byte[0];

    List<Packet> read(ByteBuffer data) throws IOException {
      byte[] all = Arrays.copyOf(rest, rest.length + data.remaining());
      data.get(all, rest.length, data.remaining());
      List<Packet> packets = new ArrayList<>();
      int at = 0;
      while (true) {
        int length = 0;
        int from = at + 1;
        boolean whole = false;
        for (int shift = 0; from < all.length && !whole; shift += 7) {
          if (shift > 21) throw new IOException("Not MQTT.");
          length |= (all[from] & 127) << shift;
          whole = all[from++] >= 0;
        }
        if (length > LONGEST) throw new IOException("A packet of " + length + " bytes.");
        if (!whole || from + length > all.length) break;
        packets.add(
            new Packet((all[at] & 0xF0) >>> 4, Arrays.copyOfRange(all, from, from + length)));
        at = from + length;
      }
      rest = Arrays.copyOfRange(all, at, all.length);
      return packets;
    }
  }
}
