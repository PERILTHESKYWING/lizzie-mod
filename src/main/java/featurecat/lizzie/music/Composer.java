package featurecat.lizzie.music;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Writes the music phrase after phrase: a melody on a five-tone scale over low strings that go on
 * while the melody takes a breath, so the music never stops. Two phrases belong together: a
 * question, and an answer that begins like it and comes home. The more is at stake on the board,
 * the darker the scale and the quicker the notes.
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
   * A phrase with the low strings under it, and the breath after it.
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
  private static final int LOWEST = 0;

  private static final int HIGHEST = 9;

  /** Beats from one note of the melody to the next. */
  private static final double[] SLOW = {1, 1, 1, 0.5, 0.5, 1.5, 2};

  private static final double[] QUICK = {0.5, 0.5, 0.5, 1, 1, 1.5};

  /** Beats in a bar; the low strings play on most of them. */
  private static final int BAR = 4;

  /** The last note of the melody comes so many beats before the end and rings in the breath. */
  private static final int BREATH = 2;

  /** A beat on which the low strings only ring, if the melody has a note there. */
  private static final int REST = Integer.MIN_VALUE;

  /** The low strings of a bar at home, in semitones from {@link #HOME}. */
  private static final int[][] AT_HOME = {
    {-12, -5, 0, -5}, {-12, 0, -5, 0}, {-12, -5, 0, REST}, {-12, REST, -5, 0}, {-5, 0, -12, -5}
  };

  /** Bars away from home, on tones of the scale and under the melody. */
  private static final int[][] CALM_AWAY = {
    {-10, -3, 2, -3}, {-3, -8, -3, 4}, {-5, 2, 7, 2}, {-10, 2, REST, -3}
  };

  private static final int[][] WATCHFUL_AWAY = {
    {-14, -7, -2, -7}, {-7, 0, 5, 0}, {-5, 2, REST, 2}, {-14, -2, -7, REST}
  };

  private static final int[][] TENSE_AWAY = {
    {-11, -4, 1, -4}, {-7, 0, 5, 0}, {-11, 1, -4, 1}, {-7, 5, 0, REST}
  };

  /** The steps a question ends on, the fifths, and those that are home. */
  private static final int[] FIFTHS = {3, 8};

  private static final int[] HOMES = {0, 5};

  private final Random random;
  private int step = 4;

  /** The question the next phrase answers: when its notes come and how far each goes; or null. */
  private List<Double> asked;

  private List<Integer> askedMoves;

  /** The last bar of the low strings, which never comes twice in a row. */
  private int[] lastBar;

  Composer(Random random) {
    this.random = random;
  }

  static int[] scale(double tension) {
    return tension < 0.34 ? CALM : tension < 0.67 ? WATCHFUL : TENSE;
  }

  private int[] bar(boolean home, int[] scale) {
    int[][] away = scale == CALM ? CALM_AWAY : scale == WATCHFUL ? WATCHFUL_AWAY : TENSE_AWAY;
    int[][] bars = home ? AT_HOME : away;
    int[] bar;
    do bar = bars[random.nextInt(bars.length)];
    while (bar == lastBar);
    lastBar = bar;
    return bar;
  }

  /** The next phrase for a tension from 0 to 1. */
  Phrase next(double tension) {
    double t = Math.max(0, Math.min(1, tension));
    int[] scale = scale(t);
    double beat = 0.95 - 0.47 * t;
    boolean answer = asked != null;
    List<Double> times = answer ? asked : times(t < 0.67 ? SLOW : QUICK);
    int bars = (int) Math.round((times.get(times.size() - 1) + BREATH) / BAR);
    List<Integer> moves = new ArrayList<>();
    List<Note> notes = new ArrayList<>();
    int turn = 1 + random.nextInt(times.size()); // up to here it climbs, then it comes down
    for (int i = 0; i < times.size(); i++) {
      boolean last = i == times.size() - 1;
      boolean same = answer && i < times.size() / 2;
      int move = same ? askedMoves.get(i) : move(i < turn);
      moves.add(move);
      if (last) step = nearest(step, answer ? HOMES : FIFTHS);
      else step = Math.max(LOWEST, Math.min(HIGHEST, step + move));
      double strength = 0.42 + 0.16 * t + 0.14 * random.nextDouble() - (last ? 0.06 : 0);
      double at = times.get(i) * beat + late();
      notes.add(new Note(at, frequency(scale, step), strength, 0.12 * (step - 3) / 3.0));
      if (last && step >= 3 && random.nextInt(3) == 0) {
        notes.add(new Note(at + 0.03, frequency(scale, step - 5), strength * 0.7, -0.1));
      }
    }
    asked = answer ? null : times;
    askedMoves = moves;
    for (int bar = 0; bar < bars; bar++) {
      boolean home = bar == bars - 1 || bar == 0 && (bars > 2 || random.nextBoolean());
      int[] low = bar(home, scale);
      for (int i = 0; i < BAR; i++) {
        double when = bar * BAR + i;
        boolean sung = times.stream().anyMatch(at -> at >= when && at < when + 1);
        if (low[i] == REST && sung) continue;
        // Now and then the melody has a beat for itself.
        if (i > 0 && times.contains(when) && random.nextInt(3) == 0) continue;
        double strength = (i == 0 ? 0.36 : 0.22) + 0.06 * t + 0.06 * random.nextDouble();
        double frequency = HOME * Math.pow(2, (low[i] == REST ? low[i - 1] : low[i]) / 12.0);
        notes.add(new Note(when * beat + late(), frequency, strength, i == 0 ? -0.2 : -0.35));
      }
    }
    return new Phrase(List.copyOf(notes), bars * BAR * beat);
  }

  /** When the notes of a melody come, in beats: two or three bars with a breath at the end. */
  private List<Double> times(double[] lengths) {
    double end = (2 + random.nextInt(2)) * BAR - BREATH;
    List<Double> times = new ArrayList<>();
    for (double at = random.nextInt(3) * 0.5; at < end; ) {
      times.add(at);
      at += lengths[random.nextInt(lengths.length)];
    }
    times.add(end);
    return times;
  }

  /** No hand is a clock. */
  private double late() {
    return 0.018 * random.nextDouble();
  }

  /** Mostly to the next string, sometimes over one, now and then the same again. */
  private int move(boolean up) {
    int size = random.nextInt(10);
    int by = size == 0 ? 0 : size < 7 ? 1 : size < 9 ? 2 : 3;
    boolean along = random.nextInt(4) > 0;
    return up == along ? by : -by;
  }

  private static int nearest(int step, int[] steps) {
    int best = steps[0];
    for (int candidate : steps) {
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
