package featurecat.lizzie.music;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;

/**
 * Short phrases on plucked strings that say what happened: a good move, a fight won, who comes on
 * stage. They keep to the scales of {@link Composer}, so they also fit when the quiet music plays.
 */
public final class Phrases {
  /** Samples a second that are enough for a plucked string. */
  public static final int RATE = 22050;

  /**
   * One note.
   *
   * @param at when it is plucked, in seconds
   * @param tone semitones above {@link Composer#HOME}
   * @param strength from 0 to 1; a weak one also sounds darker
   */
  private record Note(double at, int tone, double strength) {}

  /**
   * @param loud the highest peak, from 0 to 1; a stone's click has 0.4
   * @param ring how long the last note rings, in seconds
   */
  private record Phrase(double loud, double ring, List<Note> notes) {}

  private static final double FADE_IN = 0.001;

  /** The part of the last note's ring in which everything fades away. */
  private static final double FADE_OUT = 0.6;

  private static final Map<String, Phrase> ALL = new TreeMap<>();

  static {
    // What happened.
    put("good", 0.2, 1.1, note(0, 19, 0.5), note(0.13, 24, 0.6));
    put("only", 0.3, 2.8, note(0, 0, 1), note(0, -12, 0.7));
    put("bad", 0.2, 0.8, note(0, -7, 0.12));
    // Goes on where "good" ends, as it comes right after it.
    put("stage", 0.22, 1.8, note(0.22, 0, 0.6), note(0.22, 26, 0.5), note(0.37, 31, 0.6));
    put(
        "won",
        0.3,
        2.4,
        note(0, 12, 0.6),
        note(0.18, 14, 0.6),
        note(0.36, 19, 0.7),
        note(0.54, 21, 0.6),
        note(0.8, 19, 0.6),
        note(1.12, 0, 0.6),
        note(1.12, 24, 0.9));
    put("lost", 0.22, 2.2, note(0, 14, 0.5), note(0.42, 12, 0.45), note(0.95, 7, 0.4));

    // Who it is. The Dragon's third note also stands alone, when it lies down.
    put("dragon", 0.28, 2.6, note(0, 0, 0.8), note(0.42, 7, 0.8), note(0.95, 10, 0.9));
    // Two soft steps, then it leaps.
    put("tiger", 0.28, 1.9, note(0, -5, 0.4), note(0.26, -5, 0.4), note(0.62, 7, 1));
    put(
        "fox",
        0.22,
        1.4,
        note(0, 26, 0.5),
        note(0.1, 21, 0.4),
        note(0.2, 24, 0.5),
        note(0.42, 19, 0.6));
    // From branch to branch.
    put(
        "monkey",
        0.24,
        1.4,
        note(0, 12, 0.6),
        note(0.14, 24, 0.5),
        note(0.28, 14, 0.6),
        note(0.5, 26, 0.6));
    put("tortoise", 0.28, 2.2, note(0, 0, 0.6), note(0.6, 2, 0.6), note(1.2, 0, 0.7));
    // The same step twice, and an answer.
    put(
        "rival",
        0.26,
        1.8,
        note(0, 7, 0.7),
        note(0.2, 7, 0.6),
        note(0.4, 12, 0.8),
        note(0.72, 10, 0.7));
    // There and back.
    put(
        "mirror",
        0.24,
        2,
        note(0, 12, 0.6),
        note(0.3, 19, 0.6),
        note(0.75, 19, 0.35),
        note(1.05, 12, 0.35));
    put("immortal", 0.26, 3, note(0, 24, 0.6), note(0.5, 19, 0.6), note(1.05, 26, 0.7));
    put(
        "mountain",
        0.26,
        3,
        note(0, 0, 0.7),
        note(0.3, 7, 0.6),
        note(0.6, 14, 0.6),
        note(1, 21, 0.7));
  }

  private Phrases() {}

  private static void put(String name, double loud, double ring, Note... notes) {
    ALL.put(name, new Phrase(loud, ring, List.of(notes)));
  }

  private static Note note(double at, int tone, double strength) {
    return new Note(at, tone, strength);
  }

  public static List<String> names() {
    return new ArrayList<>(ALL.keySet());
  }

  /**
   * A phrase as one channel of samples from -1 to 1, the same ones every time. "dragon.2" is the
   * second note of "dragon" alone.
   *
   * @return null when no phrase has this name
   */
  public static float[] of(String name, int rate) {
    int dot = name.indexOf('.');
    Phrase phrase = ALL.get(dot < 0 ? name : name.substring(0, dot));
    if (phrase == null) return null;
    if (dot >= 0) {
      int which = name.length() == dot + 2 ? name.charAt(dot + 1) - '1' : -1;
      if (which < 0 || which >= phrase.notes().size()) return null;
      Note one = phrase.notes().get(which);
      phrase =
          new Phrase(
              phrase.loud(), phrase.ring(), List.of(new Note(0, one.tone(), one.strength())));
    }
    return play(phrase, rate, new Random(name.hashCode()));
  }

  private static float[] play(Phrase phrase, int rate, Random random) {
    double last = 0;
    for (Note note : phrase.notes()) last = Math.max(last, note.at());
    int length = (int) Math.round((last + phrase.ring()) * rate);
    float[] left = new float[length];
    float[] right = new float[length];
    for (Note note : phrase.notes()) {
      double frequency = Composer.HOME * Math.pow(2, note.tone() / 12.0);
      new Pluck(frequency, note.strength(), 0, rate, random)
          .add(left, right, (int) Math.round(note.at() * rate), length);
    }
    new Room(rate).add(left, right, length);
    double most = 1e-6;
    for (int i = 0; i < length; i++) {
      left[i] = (left[i] + right[i]) / 2;
      most = Math.max(most, Math.abs(left[i]));
    }
    double in = FADE_IN * rate;
    double out = FADE_OUT * phrase.ring() * rate;
    for (int i = 0; i < length; i++) {
      double end = Math.min(1, (length - 1 - i) / out);
      double gain = Math.min(1, i / in) * end * end * (3 - 2 * end);
      left[i] = (float) (left[i] * gain * phrase.loud() / most);
    }
    return left;
  }
}
