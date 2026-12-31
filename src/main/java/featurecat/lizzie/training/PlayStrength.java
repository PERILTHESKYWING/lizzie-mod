package featurecat.lizzie.training;

import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Any strength an opponent can have, also those between the coach's levels: one made of a single
 * player's games is as strong as that player, not as strong as a rank.
 *
 * <p>Two things make a strength. The {@code rank} says whose moves the opponent thinks of, the
 * {@code reading} how far it reads before it plays one of them: an endless lambda plays a move of
 * the rank blindly, 2 is the rank as it plays on Fox, and with next to nothing it only plays what
 * the search likes. The same moves with a smaller lambda are the same style, played better.
 *
 * @param rank a Fox rank: 1 is 1 dan, 9 is 9 dan, 0 is 1 kyu and -16 is 17 kyu
 * @param professional whether it thinks of the moves of today's professionals, not of {@code rank}
 */
public record PlayStrength(int rank, boolean professional, Reading reading) {
  public static final int WEAKEST = -16;
  public static final int STRONGEST = 9;

  /** The profile of today's professional players; KataGo's human network knows games up to 2023. */
  public static final String PROFESSIONALS = "proyear_2023";

  /** The lambda at which an opponent plays like its rank. */
  public static final double OWN = 2.0;

  /**
   * What is left of the lambda of a player about one rank stronger who thinks of the same moves.
   */
  private static final double NEXT_RANK = 0.35;

  public PlayStrength {
    if (professional) rank = STRONGEST;
    rank = Math.max(WEAKEST, Math.min(STRONGEST, rank));
  }

  public static PlayStrength ofRank(int rank) {
    return new PlayStrength(rank, false, Reading.even(OWN));
  }

  /** A professional who reads as a 9 dan does. */
  public static PlayStrength ofProfessional() {
    return new PlayStrength(STRONGEST, true, Reading.even(OWN));
  }

  public PlayStrength reading(Reading value) {
    return new PlayStrength(rank, professional, value);
  }

  /** The same reading with the moves of the next lower rank; itself at the bottom. */
  public PlayStrength lower() {
    return new PlayStrength(professional ? STRONGEST : rank - 1, false, reading);
  }

  /** The nearest of the coach's levels, whose name and other rules a game goes by. */
  public CoachLevel level() {
    double place =
        (professional ? STRONGEST + 1 : rank)
            + Math.log(reading.usual() / OWN) / Math.log(NEXT_RANK);
    CoachLevel nearest = CoachLevel.DEFAULT;
    double least = Double.POSITIVE_INFINITY;
    for (CoachLevel level : CoachLevel.values()) {
      double off = Math.abs(place(level) - place);
      if (off < least) {
        least = off;
        nearest = level;
      }
    }
    return nearest;
  }

  private static double place(CoachLevel level) {
    if (level.compareTo(CoachLevel.DAN_9) > 0) {
      return 9 + 0.5 * (level.ordinal() - CoachLevel.DAN_9.ordinal());
    }
    return rankOf(level) + (level.strong() ? 0.5 : 0);
  }

  private static int rankOf(CoachLevel level) {
    String name = level.play().profile().substring("rank_".length());
    int number = Integer.parseInt(name.substring(0, name.length() - 1));
    return name.endsWith("d") ? number : 1 - number;
  }

  /** The HumanSL profile whose moves this strength thinks of. */
  public String profile() {
    if (professional) return PROFESSIONALS;
    return "rank_" + (rank > 0 ? rank + "d" : 1 - rank + "k");
  }

  /** How the opponent plays its moves. */
  public HumanSlPlaySettings play() {
    return HumanSlPlaySettings.person(profile()).reading(reading);
  }

  public JSONObject json() {
    return new JSONObject()
        .put("rank", rank)
        .put("professional", professional)
        .put(
            "reading",
            new JSONArray().put(reading.opening()).put(reading.middle()).put(reading.endgame()));
  }

  public static PlayStrength read(JSONObject json) {
    JSONArray reading = json.getJSONArray("reading");
    return new PlayStrength(
        json.getInt("rank"),
        json.getBoolean("professional"),
        new Reading(reading.getDouble(0), reading.getDouble(1), reading.getDouble(2)));
  }
}
