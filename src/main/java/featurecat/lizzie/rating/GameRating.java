package featurecat.lizzie.rating;

import org.json.JSONObject;

/**
 * How each side of one game played, by the app's strength model ({@code PlayerStrengthEstimator}):
 * the level the moves were played at (its rank scale: 1-9 dan, 10 professional, 11 top
 * professional, 12 AI; below 1 kyu) and the figures behind it.
 *
 * @param digest SHA-256 of the record, so a game is rated once however often it is imported
 * @param analysedMoves moves of the main line that were analysed (at most {@link
 *     GameRater#MAX_MOVES})
 * @param totalMoves moves of the main line
 * @param visits visits per position the engine searched
 * @param story how the game went move by move, or null when it was rated before stories were kept
 */
public record GameRating(
    String digest,
    int analysedMoves,
    int totalMoves,
    int visits,
    String network,
    Side black,
    Side white,
    GameStory story) {

  public GameRating(
      String digest,
      int analysedMoves,
      int totalMoves,
      int visits,
      String network,
      Side black,
      Side white) {
    this(digest, analysedMoves, totalMoves, visits, network, black, white, null);
  }

  /**
   * One side's play.
   *
   * @param rank the level, or NaN when too few moves could be judged
   * @param moves moves judged
   * @param firstChoice share of moves that were the engine's first choice
   * @param match the strength dialog's blend of first choices, good moves and few mistakes
   * @param weightedLoss points lost per move, weighted toward hard positions
   * @param mistakes share of moves losing 4 points or more
   */
  public record Side(
      double rank,
      int moves,
      double firstChoice,
      double match,
      double weightedLoss,
      double mistakes) {
    public Side {
      rank = Double.isFinite(rank) ? round(rank) : Double.NaN;
      firstChoice = round(firstChoice);
      match = round(match);
      weightedLoss = round(weightedLoss);
      mistakes = round(mistakes);
    }

    /** Moves a side needs for its level to count. */
    public static final int MIN_MOVES = 20;

    public boolean counts() {
      return moves >= MIN_MOVES && Double.isFinite(rank);
    }

    /**
     * How closely the moves resemble an AI's, from 0 to 1: the strength dialog's own measure
     * ({@code StrengthStats.aiLikelihood}), which marks a stretch at 0.70 and above.
     */
    public double aiLikeness() {
      double m = clamp((match - 0.72) / 0.22);
      double f = clamp((firstChoice - 0.50) / 0.18);
      double l = clamp((3.2 - weightedLoss) / 3.2);
      double x = 1.0 - clamp(mistakes / 0.05);
      return clamp(0.35 * m + 0.30 * f + 0.25 * l + 0.10 * x);
    }

    private static double clamp(double v) {
      return Math.max(0.0, Math.min(1.0, v));
    }

    JSONObject toJson() {
      JSONObject o = new JSONObject();
      if (Double.isFinite(rank)) o.put("r", round(rank));
      o.put("n", moves);
      o.put("f", round(firstChoice));
      o.put("m", round(match));
      o.put("l", round(weightedLoss));
      o.put("x", round(mistakes));
      return o;
    }

    static Side fromJson(JSONObject o) {
      return new Side(
          o.has("r") ? o.getDouble("r") : Double.NaN,
          o.optInt("n"),
          o.optDouble("f", 0),
          o.optDouble("m", 0),
          o.optDouble("l", 0),
          o.optDouble("x", 0));
    }

    private static double round(double v) {
      return Double.isFinite(v) ? Math.round(v * 1000) / 1000.0 : 0;
    }
  }

  public JSONObject toJson() {
    JSONObject o =
        new JSONObject()
            .put("d", digest)
            .put("a", analysedMoves)
            .put("t", totalMoves)
            .put("v", visits)
            .put("net", network)
            .put("b", black.toJson())
            .put("w", white.toJson());
    if (story != null) story.toJson(o);
    return o;
  }

  public static GameRating fromJson(JSONObject o) {
    return new GameRating(
        o.getString("d"),
        o.optInt("a"),
        o.optInt("t"),
        o.optInt("v"),
        o.optString("net"),
        Side.fromJson(o.getJSONObject("b")),
        Side.fromJson(o.getJSONObject("w")),
        GameStory.fromJson(o));
  }
}
