package featurecat.lizzie.music;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Writes the music one phrase at a time: a few plucked notes of a five-tone scale, then silence.
 * The more is at stake on the board, the darker the scale, the quicker the notes and the shorter
 * the silence.
 */
final class Composer {
  /**
   * One note.
   *
   * @param at when it is plucked, in seconds from the start of the phrase
   * @param frequency in hertz
   * @param strength from 0 to 1
   * @param pan from -1 (left) to 1
   */
  record Note(double at, double frequency, double strength, double pan) {}

  /**
   * A phrase and the silence after it.
   *
   * @param seconds when the next one starts
   */
  record Phrase(List<Note> notes, double seconds) {}

  /** D3, the open string everything comes home to. */
  static final double HOME = 146.832;

  private static final int[] CALM = {0, 2, 4, 7, 9};
  private static final int[] WATCHFUL = {0, 2, 5, 7, 10};
  private static final int[] TENSE = {0, 1, 5, 7, 8};

  /** Steps of the scale the melody stays between; 0 is {@link #HOME}. */
  private static final int LOWEST = -2;

  private static final int HIGHEST = 9;

  private static final double[] LENGTHS = {1, 1, 1, 0.5, 0.5, 1.5, 2};

  private final Random random;
  private int step = 4;

  Composer(Random random) {
    this.random = random;
  }

  static int[] scale(double tension) {
    return tension < 0.34 ? CALM : tension < 0.67 ? WATCHFUL : TENSE;
  }

  /** The next phrase for a tension from 0 to 1. */
  Phrase next(double tension) {
    double t = Math.max(0, Math.min(1, tension));
    int[] scale = scale(t);
    double beat = 1.15 - 0.6 * t;
    int length = 3 + random.nextInt(3) + (int) Math.round(2 * t);
    List<Note> notes = new ArrayList<>();
    double at = 0;
    // The low string first, home or its fifth.
    boolean fifth = random.nextInt(4) == 0;
    notes.add(new Note(0, HOME / 2 * (fifth ? Math.pow(2, 7 / 12.0) : 1), 0.5 + 0.2 * t, -0.2));
    at += beat * (random.nextBoolean() ? 1 : 0.5);
    int turn = 1 + random.nextInt(length); // up to here the melody climbs, then it comes down
    for (int i = 0; i < length; i++) {
      boolean last = i == length - 1;
      if (last) step = home(step);
      else step = Math.max(LOWEST, Math.min(HIGHEST, step + move(i < turn)));
      double strength = 0.42 + 0.18 * t + 0.16 * random.nextDouble() - (last ? 0.08 : 0);
      double late = 0.018 * random.nextDouble(); // no hand is a clock
      notes.add(new Note(at + late, frequency(scale, step), strength, 0.12 * (step - 3) / 3.0));
      if (last && step >= 3 && random.nextInt(3) == 0) {
        notes.add(new Note(at + late + 0.03, frequency(scale, step - 5), strength * 0.7, -0.1));
      }
      at += beat * LENGTHS[random.nextInt(LENGTHS.length)];
    }
    double silence = (5.5 - 4.2 * t) * (0.7 + 0.6 * random.nextDouble());
    return new Phrase(List.copyOf(notes), at + silence);
  }

  /** Mostly to the next string, sometimes over one, now and then the same again. */
  private int move(boolean up) {
    int size = random.nextInt(10);
    int by = size == 0 ? 0 : size < 7 ? 1 : size < 9 ? 2 : 3;
    boolean along = random.nextInt(4) > 0;
    return up == along ? by : -by;
  }

  /** The nearest step that is home or its fifth. */
  private static int home(int step) {
    int best = 0;
    for (int candidate : new int[] {-2, 0, 3, 5, 8}) {
      if (Math.abs(candidate - step) < Math.abs(best - step)) best = candidate;
    }
    return best;
  }

  static double frequency(int[] scale, int step) {
    int octave = Math.floorDiv(step, scale.length);
    int semitones = 12 * octave + scale[Math.floorMod(step, scale.length)];
    return HOME * Math.pow(2, semitones / 12.0);
  }
}
