package featurecat.lizzie.phone;

import java.net.InetSocketAddress;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.zip.CRC32;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * The first knock of a phone: a browser that wants to talk to a computer sends STUN binding
 * requests signed with the computer's password (RFC 8445, the "lite" side of it). Only a request
 * with the right name and signature gets an answer, so to anyone else the port looks closed.
 */
final class Stun {
  private static final int COOKIE = 0x2112A442;
  private static final int REQUEST = 0x0001;
  private static final int RESPONSE = 0x0101;
  private static final int USERNAME = 0x0006;
  private static final int INTEGRITY = 0x0008;
  private static final int XOR_ADDRESS = 0x0020;
  private static final int FINGERPRINT = 0x8028;
  private static final int HEADER = 20;

  private Stun() {}

  /** Whether a datagram is a STUN message rather than part of an encrypted connection. */
  static boolean isStun(byte[] data) {
    return data.length >= HEADER
        && (data[0] & 0xC0) == 0
        && ByteBuffer.wrap(data).getInt(4) == COOKIE;
  }

  /**
   * The answer to a request of someone who knows the name and the password; null for all others.
   */
  static byte[] answer(byte[] request, String name, String password, InetSocketAddress from) {
    if (!isStun(request)) return null;
    ByteBuffer in = ByteBuffer.wrap(request);
    int length = in.getShort(2) & 0xFFFF;
    if (in.getShort(0) != REQUEST || HEADER + length > request.length) return null;
    boolean named = false;
    int at = HEADER;
    while (at + 4 <= HEADER + length) {
      int type = in.getShort(at) & 0xFFFF;
      int size = in.getShort(at + 2) & 0xFFFF;
      if (at + 4 + size > HEADER + length) return null;
      if (type == USERNAME) {
        String user = new String(request, at + 4, size, StandardCharsets.UTF_8);
        named = user.startsWith(name + ":");
      } else if (type == INTEGRITY) {
        if (!named || size != 20) return null;
        byte[] signed = Arrays.copyOf(request, at);
        // the signature counts the message as ending with itself
        ByteBuffer.wrap(signed).putShort(2, (short) (at + 24 - HEADER));
        byte[] given = Arrays.copyOfRange(request, at + 4, at + 24);
        return MessageDigest.isEqual(given, sign(signed, password))
            ? response(Arrays.copyOfRange(request, 8, HEADER), password, from)
            : null;
      }
      at += 4 + (size + 3 & ~3);
    }
    return null;
  }

  private static byte[] response(byte[] transaction, String password, InetSocketAddress to) {
    byte[] address = to.getAddress().getAddress();
    int told = 4 + address.length;
    ByteBuffer out = ByteBuffer.allocate(HEADER + 4 + told + 24 + 8);
    out.putShort((short) RESPONSE).putShort((short) (4 + told + 24)).putInt(COOKIE);
    out.put(transaction);
    out.putShort((short) XOR_ADDRESS).putShort((short) told);
    out.putShort((short) (address.length == 4 ? 1 : 2));
    out.putShort((short) (to.getPort() ^ COOKIE >>> 16));
    byte[] mask = ByteBuffer.allocate(16).putInt(COOKIE).put(transaction).array();
    for (int i = 0; i < address.length; i++) out.put((byte) (address[i] ^ mask[i]));
    byte[] signature = sign(Arrays.copyOf(out.array(), out.position()), password);
    out.putShort((short) INTEGRITY).putShort((short) 20).put(signature);
    out.putShort(2, (short) (out.capacity() - HEADER));
    CRC32 crc = new CRC32();
    crc.update(out.array(), 0, out.position());
    out.putShort((short) FINGERPRINT).putShort((short) 4);
    out.putInt((int) crc.getValue() ^ 0x5354554E);
    return out.array();
  }

  static byte[] sign(byte[] message, String password) {
    try {
      Mac mac = Mac.getInstance("HmacSHA1");
      mac.init(new SecretKeySpec(password.getBytes(StandardCharsets.UTF_8), "HmacSHA1"));
      return mac.doFinal(message);
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException(e);
    }
  }
}
