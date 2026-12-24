package featurecat.lizzie.music;

/** The quiet room the strings sound in: a few echoes that lose their high tones (Schroeder). */
final class Room {
  private static final double WET = 0.3;
  private static final double[] ECHOES = {0.0297, 0.0371, 0.0411, 0.0437};
  private static final double SECONDS = 2.4;

  /** One side of the room. */
  private static final class Side {
    private final float[][] echoes = new float[ECHOES.length][];
    private final int[] at = new int[ECHOES.length];
    private final float[] dark = new float[ECHOES.length];
    private final float[] back = new float[ECHOES.length];
    private final float[][] smear;
    private final int[] smearAt = new int[2];

    Side(double rate, double wider) {
      for (int i = 0; i < ECHOES.length; i++) {
        echoes[i] = new float[(int) (ECHOES[i] * wider * rate)];
        back[i] = (float) Math.pow(10, -3 * ECHOES[i] * wider / SECONDS);
      }
      smear = new float[][] {new float[(int) (0.005 * rate)], new float[(int) (0.0017 * rate)]};
    }

    float next(float in) {
      float sum = 0;
      for (int i = 0; i < echoes.length; i++) {
        float out = echoes[i][at[i]];
        dark[i] += 0.55f * (out - dark[i]);
        echoes[i][at[i]] = in + dark[i] * back[i];
        if (++at[i] == echoes[i].length) at[i] = 0;
        sum += out;
      }
      sum /= echoes.length;
      for (int i = 0; i < smear.length; i++) {
        float held = smear[i][smearAt[i]];
        float out = held - 0.6f * sum;
        smear[i][smearAt[i]] = sum + 0.6f * out;
        if (++smearAt[i] == smear[i].length) smearAt[i] = 0;
        sum = out;
      }
      return sum;
    }
  }

  private final Side left;
  private final Side right;

  Room(double rate) {
    left = new Side(rate, 1);
    right = new Side(rate, 1.037);
  }

  /** Adds the room to the dry sound in the two channels. */
  void add(float[] toLeft, float[] toRight, int frames) {
    for (int i = 0; i < frames; i++) {
      float dry = (toLeft[i] + toRight[i]) * 0.5f;
      toLeft[i] = (float) (toLeft[i] * (1 - WET) + left.next(dry) * WET * 2);
      toRight[i] = (float) (toRight[i] * (1 - WET) + right.next(dry) * WET * 2);
    }
  }
}
