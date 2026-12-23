package featurecat.lizzie.rating;

import java.util.Arrays;
import java.util.Base64;
import org.json.JSONObject;

/**
 * How a graded game went, move by move, small enough to keep for every game: Black's win rate after
 * each move and what each move lost. A rated game keeps it, so charts, reports and seals can ask
 * about openings, endgames, comebacks and turning points without another search.
 */
public final class GameStory {
  /** The last move of the opening, and of the middle game. */
  public static final int OPENING = 50;

  public static final int MIDDLE = 150;

  private static final int UNKNOWN = 255;

  /** Black's win rate in percent after move i (0 is the empty board), 255 when unknown. */
  private final byte[] winrates;

  /** Points move i + 1 lost, in fifths of a point (at most 50 points), 255 when unknown. */
  private final byte[] losses;

  private GameStory(byte[] winrates, byte[] losses) {
    this.winrates = winrates;
    this.losses = losses;
  }

  /**
   * @param blackWinrates Black's win rate from 0 to 1 after each move, NaN when unknown
   * @param losses points lost by each move, NaN when unknown
   */
  public static GameStory of(double[] blackWinrates, double[] losses) {
    byte[] w = new byte[blackWinrates.length];
    for (int i = 0; i < w.length; i++) {
      double v = blackWinrates[i];
      w[i] = (byte) (Double.isFinite(v) ? Math.round(100 * Math.max(0, Math.min(1, v))) : UNKNOWN);
    }
    byte[] l = new byte[losses.length];
    for (int i = 0; i < l.length; i++) {
      double v = losses[i];
      l[i] = (byte) (Double.isFinite(v) ? Math.round(5 * Math.max(0, Math.min(50, v))) : UNKNOWN);
    }
    return new GameStory(w, l);
  }

  public int moves() {
    return losses.length;
  }

  /** The player's win rate from 0 to 1 after {@code move} moves, NaN when unknown. */
  public double winrate(boolean black, int move) {
    if (move < 0 || move >= winrates.length) return Double.NaN;
    int v = winrates[move] & 0xff;
    if (v == UNKNOWN) return Double.NaN;
    return black ? v / 100.0 : 1 - v / 100.0;
  }

  /** Points move {@code number} (from 1) lost, NaN when unknown. */
  public double loss(int number) {
    if (number < 1 || number > losses.length) return Double.NaN;
    int v = losses[number - 1] & 0xff;
    return v == UNKNOWN ? Double.NaN : v / 5.0;
  }

  /** The player's lowest win rate anywhere in the game, NaN when nothing is known. */
  public double lowest(boolean black) {
    double low = Double.NaN;
    for (int i = 0; i < winrates.length; i++) {
      double v = winrate(black, i);
      if (Double.isFinite(v) && !(low <= v)) low = v;
    }
    return low;
  }

  /**
   * Mean points lost per move by one side between two moves.
   *
   * @param blackFirst Black played move 1
   * @return NaN when fewer than 8 of the moves are known
   */
  public double averageLoss(boolean black, boolean blackFirst, int from, int to) {
    double sum = 0;
    int n = 0;
    for (int i = Math.max(1, from); i <= Math.min(to, losses.length); i++) {
      boolean blackMoved = (i % 2 == 1) == blackFirst;
      double v = loss(i);
      if (blackMoved != black || Double.isNaN(v)) continue;
      sum += Math.min(v, 20);
      n++;
    }
    return n < 8 ? Double.NaN : sum / n;
  }

  void toJson(JSONObject o) {
    o.put("wr", Base64.getEncoder().encodeToString(winrates));
    o.put("ls", Base64.getEncoder().encodeToString(losses));
  }

  /** The story in {@code o}, or null when the game was rated before stories were kept. */
  static GameStory fromJson(JSONObject o) {
    if (!o.has("wr") || !o.has("ls")) return null;
    try {
      return new GameStory(
          Base64.getDecoder().decode(o.getString("wr")),
          Base64.getDecoder().decode(o.getString("ls")));
    } catch (IllegalArgumentException e) {
      return null;
    }
  }

  @Override
  public boolean equals(Object other) {
    return other instanceof GameStory s
        && Arrays.equals(winrates, s.winrates)
        && Arrays.equals(losses, s.losses);
  }

  @Override
  public int hashCode() {
    return 31 * Arrays.hashCode(winrates) + Arrays.hashCode(losses);
  }
}
