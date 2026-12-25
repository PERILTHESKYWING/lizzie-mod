package org.teavm.classlib.java.security;

import java.security.NoSuchAlgorithmException;
import java.util.Arrays;

/** SHA-256, the only digest Lizzie uses. */
public class TMessageDigest {
  private static final int[] ROUNDS = new int[64];
  private static final int[] START = new int[8];

  static {
    int found = 0;
    for (int n = 2; found < 64; n++) {
      boolean prime = true;
      for (int d = 2; d * d <= n; d++) prime &= n % d != 0;
      if (!prime) continue;
      if (found < 8) START[found] = fraction(n, 2);
      ROUNDS[found++] = fraction(n, 3);
    }
  }

  private final int[] state = START.clone();
  private final byte[] block = new byte[64];
  private final int[] words = new int[64];
  private long length;

  protected TMessageDigest() {}

  /** The first 32 bits after the point of the square or cube root of a small number. */
  private static int fraction(int n, int root) {
    long low = 0;
    long high = 32;
    while (high - low > 1) {
      long middle = (low + high) / 2;
      if (power(middle, root) <= n) low = middle;
      else high = middle;
    }
    /* one bit after another, with the power taken of whole numbers in two halves */
    int bits = 0;
    java.math.BigInteger value = java.math.BigInteger.valueOf(low);
    java.math.BigInteger goal = java.math.BigInteger.valueOf(n);
    for (int i = 0; i < 32; i++) {
      value = value.shiftLeft(1);
      goal = goal.shiftLeft(root);
      java.math.BigInteger more = value.setBit(0);
      bits <<= 1;
      if (more.pow(root).compareTo(goal) <= 0) {
        value = more;
        bits |= 1;
      }
    }
    return bits;
  }

  private static long power(long value, int times) {
    return times == 2 ? value * value : value * value * value;
  }

  public static TMessageDigest getInstance(String algorithm) throws NoSuchAlgorithmException {
    if (!"SHA-256".equals(algorithm)) throw new NoSuchAlgorithmException(algorithm);
    return new TMessageDigest();
  }

  public void update(byte value) {
    block[(int) (length++ & 63)] = value;
    if ((length & 63) == 0) round();
  }

  public void update(byte[] bytes) {
    update(bytes, 0, bytes.length);
  }

  public void update(byte[] bytes, int from, int count) {
    for (int i = from; i < from + count; i++) update(bytes[i]);
  }

  public byte[] digest(byte[] bytes) {
    update(bytes);
    return digest();
  }

  public byte[] digest() {
    long bits = 8 * length;
    update((byte) 0x80);
    while ((length & 63) != 56) update((byte) 0);
    for (int shift = 56; shift >= 0; shift -= 8) update((byte) (bits >> shift));
    byte[] result = new byte[32];
    for (int i = 0; i < 32; i++) result[i] = (byte) (state[i / 4] >> 24 - 8 * (i % 4));
    reset();
    return result;
  }

  public void reset() {
    System.arraycopy(START, 0, state, 0, 8);
    length = 0;
  }

  public Object clone() throws CloneNotSupportedException {
    TMessageDigest copy = new TMessageDigest();
    System.arraycopy(state, 0, copy.state, 0, 8);
    System.arraycopy(block, 0, copy.block, 0, 64);
    copy.length = length;
    return copy;
  }

  private void round() {
    int[] w = words;
    for (int i = 0; i < 16; i++) {
      w[i] =
          block[4 * i] << 24
              | (block[4 * i + 1] & 255) << 16
              | (block[4 * i + 2] & 255) << 8
              | block[4 * i + 3] & 255;
    }
    for (int i = 16; i < 64; i++) {
      int a = w[i - 15];
      int b = w[i - 2];
      w[i] =
          w[i - 16]
              + (turn(a, 7) ^ turn(a, 18) ^ a >>> 3)
              + w[i - 7]
              + (turn(b, 17) ^ turn(b, 19) ^ b >>> 10);
    }
    int[] s = Arrays.copyOf(state, 8);
    for (int i = 0; i < 64; i++) {
      int e = s[4];
      int a = s[0];
      int first =
          s[7]
              + (turn(e, 6) ^ turn(e, 11) ^ turn(e, 25))
              + (e & s[5] ^ ~e & s[6])
              + ROUNDS[i]
              + w[i];
      int second = (turn(a, 2) ^ turn(a, 13) ^ turn(a, 22)) + (a & s[1] ^ a & s[2] ^ s[1] & s[2]);
      System.arraycopy(s, 0, s, 1, 7);
      s[4] += first;
      s[0] = first + second;
    }
    for (int i = 0; i < 8; i++) state[i] += s[i];
  }

  private static int turn(int value, int by) {
    return value >>> by | value << 32 - by;
  }
}
