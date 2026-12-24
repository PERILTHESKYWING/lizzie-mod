package featurecat.lizzie.music;

import java.util.Random;

/**
 * One plucked string (Karplus and Strong): a burst of noise goes round a loop as long as the
 * string's period and loses its high tones first, as a string does.
 */
final class Pluck {
  private final float[] loop;
  private final double fraction;
  private final double loss;
  private final double dull;
  private final float left;
  private final float right;
  private int at;
  private double before;
  private long remaining;

  /**
   * @param rate samples a second
   */
  Pluck(double frequency, double strength, double pan, double rate, Random random) {
    // The loop's own filter delays the sound by dull samples.
    this.dull = 0.32 + 0.16 * (1 - strength);
    double period = rate / frequency - dull;
    int length = Math.max(8, (int) Math.ceil(period));
    this.fraction = length - period; // read between the oldest sample and the one after it
    this.loop = new float[length];
    double seconds = Math.min(7, 2.6 * Math.pow(220 / frequency, 0.45) + 1.2);
    this.loss = Math.pow(10, -3 / (frequency * seconds)); // 60 dB down after so many seconds
    this.remaining = (long) (rate * seconds * 1.1);
    // A low string is plucked darker, or its high tones would ring like wire.
    double bright = Math.max(500, Math.min(3500, 8 * frequency * (0.5 + strength)));
    excite(strength, 1 - Math.exp(-2 * Math.PI * bright / rate), random);
    double angle = (Math.max(-1, Math.min(1, pan)) + 1) * Math.PI / 4;
    this.left = (float) Math.cos(angle);
    this.right = (float) Math.sin(angle);
  }

  /** Soft noise, plucked a fifth of the way along the string, without a constant part. */
  private void excite(double strength, double soft, Random random) {
    double value = 0;
    float[] noise = new float[loop.length];
    for (int pass = 0; pass < 2; pass++) { // twice, so that the filter's start is forgotten
      for (int i = 0; i < noise.length; i++) {
        if (pass == 0) noise[i] = (float) (2 * random.nextDouble() - 1);
        value += soft * (noise[i] - value);
        if (pass == 1) loop[i] = (float) value;
      }
    }
    int place = Math.max(1, loop.length / 5);
    float[] combed = new float[loop.length];
    double mean = 0;
    for (int i = 0; i < loop.length; i++) {
      combed[i] = loop[i] - loop[(i + loop.length - place) % loop.length];
      mean += combed[i] / loop.length;
    }
    double most = 1e-6;
    for (int i = 0; i < loop.length; i++) {
      combed[i] -= (float) mean;
      most = Math.max(most, Math.abs(combed[i]));
    }
    for (int i = 0; i < loop.length; i++) loop[i] = (float) (combed[i] * strength / most);
  }

  boolean isOver() {
    return remaining <= 0;
  }

  /** Adds the next {@code frames} samples to the two channels. */
  void add(float[] toLeft, float[] toRight, int from, int frames) {
    for (int i = from; i < frames && remaining > 0; i++, remaining--) {
      int next = at + 1 == loop.length ? 0 : at + 1;
      double now = loop[at] * (1 - fraction) + loop[next] * fraction;
      double out = loss * ((1 - dull) * now + dull * before);
      before = now;
      loop[at] = (float) out;
      at = next;
      toLeft[i] += (float) (out * left);
      toRight[i] += (float) (out * right);
    }
  }
}
