package featurecat.lizzie.phone;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.UnknownHostException;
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
 * with the right name and signature gets an answer, so to anyone else the port looks closed. The
 * computer knocks at a phone that called it in the same way.
 */
final class Stun {
  private static final int COOKIE = 0x2112A442;
  private static final int REQUEST = 0x0001;
  private static final int RESPONSE = 0x0101;
  private static final int USERNAME = 0x0006;
  private static final int INTEGRITY = 0x0008;
  private static final int MAPPED_ADDRESS = 0x0001;
  private static final int XOR_ADDRESS = 0x0020;
  private static final int PRIORITY = 0x0024;
  private static final int CONTROLLED = 0x8029;
  private static final int FINGERPRINT = 0x8028;
  private static final int HEADER = 20;

  /** What a browser gives a way that it only learns from a knock (RFC 8445, 5.1.2.1). */
  private static final int PEER_PRIORITY = 110 << 24 | 0xFFFF << 8 | 255;

  /** How long the number of a request is, by which its answer is known. */
  static final int TRANSACTION = 12;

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

  /** The name of who sent a request that {@link #answer} took; both names are in it. */
  static String caller(byte[] request) {
    ByteBuffer in = ByteBuffer.wrap(request);
    for (int at = HEADER; at + 4 <= request.length; ) {
      int size = in.getShort(at + 2) & 0xFFFF;
      if ((in.getShort(at) & 0xFFFF) == USERNAME) {
        String user = new String(request, at + 4, size, StandardCharsets.UTF_8);
        return user.substring(user.indexOf(':') + 1);
      }
      at += 4 + (size + 3 & ~3);
    }
    return "";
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
    return signed(out, password);
  }

  /** Puts the signature and the checksum behind a message; there is just room for them. */
  private static byte[] signed(ByteBuffer out, String password) {
    byte[] signature = sign(Arrays.copyOf(out.array(), out.position()), password);
    out.putShort((short) INTEGRITY).putShort((short) 20).put(signature);
    out.putShort(2, (short) (out.capacity() - HEADER));
    CRC32 crc = new CRC32();
    crc.update(out.array(), 0, out.position());
    out.putShort((short) FINGERPRINT).putShort((short) 4);
    out.putInt((int) crc.getValue() ^ 0x5354554E);
    return out.array();
  }

  /**
   * A knock at a phone's browser, signed with the phone's own password.
   *
   * @param user the phone's name and ours, with a colon between them
   */
  static byte[] knock(String user, String password, byte[] transaction) {
    byte[] name = user.getBytes(StandardCharsets.UTF_8);
    int padded = name.length + 3 & ~3;
    int told = 4 + padded + 8 + 12;
    ByteBuffer out = ByteBuffer.allocate(HEADER + told + 24 + 8);
    out.putShort((short) REQUEST).putShort((short) (told + 24)).putInt(COOKIE).put(transaction);
    out.putShort((short) USERNAME).putShort((short) name.length).put(name);
    out.position(HEADER + 4 + padded);
    out.putShort((short) PRIORITY).putShort((short) 4).putInt(PEER_PRIORITY);
    // the phone decides which way is taken; the number would only matter if both wanted to
    out.putShort((short) CONTROLLED).putShort((short) 8).put(transaction, 0, 8);
    return signed(out, password);
  }

  /** Asks a public server where this packet comes from. */
  static byte[] question(byte[] transaction) {
    ByteBuffer out = ByteBuffer.allocate(HEADER);
    return out.putShort((short) REQUEST)
        .putShort((short) 0)
        .putInt(COOKIE)
        .put(transaction)
        .array();
  }

  /** What a public server answered to {@link #question}; null when this is something else. */
  static InetSocketAddress seen(byte[] response, byte[] transaction) {
    if (!isStun(response)) return null;
    ByteBuffer in = ByteBuffer.wrap(response);
    int end = HEADER + (in.getShort(2) & 0xFFFF);
    boolean ours = Arrays.equals(response, 8, HEADER, transaction, 0, TRANSACTION);
    if (in.getShort(0) != RESPONSE || end > response.length || !ours) return null;
    InetSocketAddress plain = null;
    int size;
    for (int at = HEADER; at + 4 <= end; at += 4 + (size + 3 & ~3)) {
      int type = in.getShort(at) & 0xFFFF;
      size = in.getShort(at + 2) & 0xFFFF;
      if (at + 4 + size > end) return null;
      if (type != XOR_ADDRESS && type != MAPPED_ADDRESS || size != 8 && size != 20) continue;
      byte[] address = Arrays.copyOfRange(response, at + 8, at + 4 + size);
      int port = in.getShort(at + 6) & 0xFFFF;
      if (type == XOR_ADDRESS) {
        for (int i = 0; i < address.length; i++) address[i] ^= response[4 + i];
        port ^= COOKIE >>> 16;
      }
      try {
        InetSocketAddress found = new InetSocketAddress(InetAddress.getByAddress(address), port);
        if (type == XOR_ADDRESS) return found;
        plain = found;
      } catch (UnknownHostException e) {
        return null;
      }
    }
    return plain;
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
