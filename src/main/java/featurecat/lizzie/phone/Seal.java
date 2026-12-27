package featurecat.lizzie.phone;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.util.Arrays;
import java.util.HexFormat;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;

/**
 * Closes what goes through a meeting point so that only the two who know the code can read it, and
 * nobody can change it or send it back to where it came from (AES-256-GCM).
 */
final class Seal {
  /** Who wrote it; both sides use the same key, so this keeps their letters apart. */
  enum From {
    PHONE(1),
    COMPUTER(2);

    final byte mark;

    From(int mark) {
      this.mark = (byte) mark;
    }
  }

  static final int NONCE = 12;

  private static final int TAG = 128;

  private final SecretKeySpec key;

  /**
   * @param key 64 hexadecimal digits
   */
  Seal(String key) {
    this.key = new SecretKeySpec(HexFormat.of().parseHex(key), "AES");
  }

  /** Closes a letter; the same {@code nonce} must never come twice. */
  byte[] close(From from, byte[] nonce, String text) {
    try {
      return cipher(Cipher.ENCRYPT_MODE, from, nonce)
          .doFinal(text.getBytes(StandardCharsets.UTF_8));
    } catch (GeneralSecurityException e) {
      throw new IllegalStateException(e);
    }
  }

  /** What a closed letter says, or null when it is not from {@code from} or was changed. */
  String open(From from, byte[] nonce, byte[] closed) {
    try {
      return new String(
          cipher(Cipher.DECRYPT_MODE, from, nonce).doFinal(closed), StandardCharsets.UTF_8);
    } catch (GeneralSecurityException e) {
      return null;
    }
  }

  private Cipher cipher(int mode, From from, byte[] nonce) throws GeneralSecurityException {
    Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
    cipher.init(mode, key, new GCMParameterSpec(TAG, nonce));
    cipher.updateAAD(new byte[] {from.mark});
    return cipher;
  }

  /** The nonce of the {@code number}th letter of one side, where a key serves one talk only. */
  static byte[] nonce(From from, int number) {
    return ByteBuffer.allocate(NONCE).put(from.mark).putInt(8, number).array();
  }

  static byte[] join(byte[]... parts) {
    int length = Arrays.stream(parts).mapToInt(part -> part.length).sum();
    ByteBuffer all = ByteBuffer.allocate(length);
    for (byte[] part : parts) all.put(part);
    return all.array();
  }
}
