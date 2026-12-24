package featurecat.lizzie.highlights;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * One of the few moments of a game worth telling: a move that turned it, threw points away, or took
 * many stones.
 *
 * @param from the first scene shown
 * @param at the scene with the move it is about
 * @param to the last scene shown
 * @param black whether the move is Black's
 * @param amount the points lost, or the stones taken
 */
public record Moment(Kind kind, int from, int at, int to, boolean black, int amount) {
  public enum Kind {
    /** The move gave away {@code amount} points, and the lead with them. */
    TURN,
    /** The move gave away {@code amount} points. */
    LOSS,
    /** The move took {@code amount} stones. */
    CAPTURE
  }

  /** A story has at most so many. */
  static final int MOST = 5;

  /** ... and at least so many when the game has anything to tell. */
  static final int FEWEST = 3;

  private static final int BEFORE = 6;
  private static final int AFTER = 4;

  /** A moment of this drama is always worth telling. */
  private static final double GRIPPING = 0.25;

  /** Nothing happened below this. */
  private static final double DULL = 0.04;

  private static final int MANY_STONES = 6;

  private record Candidate(int at, double drama, Kind kind, int amount) {}

  /** The most dramatic moments of the game in the order played, never overlapping. */
  public static List<Moment> of(List<Scene> scenes) {
    List<Candidate> candidates = new ArrayList<>();
    for (int i = 1; i < scenes.size(); i++) {
      Candidate candidate = candidate(scenes, i);
      if (candidate != null) candidates.add(candidate);
    }
    candidates.sort(Comparator.comparingDouble(c -> -c.drama()));
    List<Candidate> chosen = new ArrayList<>();
    for (Candidate c : candidates) {
      if (chosen.size() == MOST) break;
      if (chosen.size() >= FEWEST && c.drama() < GRIPPING) break;
      if (chosen.stream().allMatch(o -> Math.abs(o.at() - c.at()) > BEFORE + AFTER)) chosen.add(c);
    }
    return chosen.stream()
        .sorted(Comparator.comparingInt(Candidate::at))
        .map(
            c ->
                new Moment(
                    c.kind(),
                    Math.max(0, c.at() - BEFORE),
                    c.at(),
                    Math.min(scenes.size() - 1, c.at() + AFTER),
                    scenes.get(c.at()).black(),
                    c.amount()))
        .toList();
  }

  private static Candidate candidate(List<Scene> scenes, int at) {
    Scene before = scenes.get(at - 1);
    Scene now = scenes.get(at);
    if (now.point() < 0) return null;
    double lost = 0;
    double swing = 0;
    boolean turned = false;
    if (before.isKnown() && now.isKnown()) {
      double sign = now.black() ? 1 : -1;
      lost = sign * (before.lead() - now.lead());
      swing = Math.max(0, sign * (before.winrate() - now.winrate()));
      double chance = now.black() ? before.winrate() : 1 - before.winrate();
      turned = chance > 0.5 && chance - swing < 0.5 && swing >= 0.15;
    }
    // Points count while the game is open, stones always look good.
    double mistake = swing + Math.min(0.3, Math.max(0, lost) / 100);
    double capture = now.taken() >= MANY_STONES ? 0.1 + Math.min(0.5, now.taken() / 40.0) : 0;
    double drama = Math.max(mistake + (turned ? 0.15 : 0), capture + 0.5 * swing);
    if (drama < DULL) return null;
    boolean stones = capture > mistake;
    if (!stones && Math.round(lost) < 1) return null;
    Kind kind = stones ? Kind.CAPTURE : turned ? Kind.TURN : Kind.LOSS;
    return new Candidate(at, drama, kind, stones ? now.taken() : (int) Math.round(lost));
  }
}
