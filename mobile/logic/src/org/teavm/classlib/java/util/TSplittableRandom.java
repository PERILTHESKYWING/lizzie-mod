package org.teavm.classlib.java.util;

/** The numbers of {@code java.util.SplittableRandom}, as far as Lizzie asks for them. */
public final class TSplittableRandom {
  private static final long STEP = 0x9e3779b97f4a7c15L;

  private long seed;

  public TSplittableRandom(long seed) {
    this.seed = seed;
  }

  public long nextLong() {
    long z = seed += STEP;
    z = (z ^ z >>> 30) * 0xbf58476d1ce4e5b9L;
    z = (z ^ z >>> 27) * 0x94d049bb133111ebL;
    return z ^ z >>> 31;
  }
}
