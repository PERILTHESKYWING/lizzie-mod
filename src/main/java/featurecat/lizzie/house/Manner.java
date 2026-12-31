package featurecat.lizzie.house;

import featurecat.lizzie.rating.KifuGame;
import java.util.List;

/**
 * How one side played one game, seen from nothing but where the stones went. Two habits stay with a
 * player from game to game: whether they answer close by or go somewhere else, and whether they
 * build on the third line or on the fourth.
 *
 * @param reach the share of moves far from the stones just played, less the share right beside them
 * @param height the share of early stones on the fourth line less that on the third, star points
 *     and 3-4 points counting once more
 */
public record Manner(double reach, double height) {
  /**
   * The moves it is seen from. Later ones say hardly more, and some records of Fox end here; a
   * shorter game says nothing.
   */
  public static final int MOVES = 100;

  private static final int OPENING = 40;
  private static final int CORNERS_DONE = 70;

  /** Squared distances: beside a stone, near one and far from one. */
  private static final int BESIDE = 2;

  private static final int NEAR = 10;
  private static final int FAR = 49;

  /** Both sides of a game, Black first, or null when it says nothing about them. */
  public static List<Manner> of(KifuGame game) {
    if (game.size() != 19 || game.setup() || game.moves().size() < MOVES) return null;
    int[] at = new int[MOVES];
    for (int i = 0; i < MOVES; i++) at[i] = point(game.moves().get(i)[1]);
    Tally black = new Tally();
    Tally white = new Tally();
    for (int i = 0; i < MOVES; i++) {
      if (at[i] < 0) continue;
      Tally side = game.moves().get(i)[0].equals("B") ? black : white;
      side.add(i, at[i], i > 1 ? at[i - 2] : -1, i > 0 ? at[i - 1] : -1);
    }
    if (black.opening == 0 || white.opening == 0) return null;
    return List.of(black.manner(), white.manner());
  }

  private static int point(String move) {
    int x = move.length() < 2 ? -1 : "ABCDEFGHJKLMNOPQRST".indexOf(move.charAt(0));
    if (x < 0) return -1;
    int y = 0;
    for (int i = 1; i < move.length(); i++) {
      int digit = Character.digit(move.charAt(i), 10);
      if (digit < 0) return -1;
      y = y * 10 + digit;
    }
    return y < 1 || y > 19 ? -1 : (y - 1) * 19 + x;
  }

  /** What one side did so far. */
  private static final class Tally {
    private int moves;
    private int far;
    private int close;
    private int opening;
    private int early;
    private int openingLines;
    private int earlyLines;
    private int corners;

    void add(int number, int at, int own, int other) {
      moves++;
      if (own >= 0) {
        int away = distance(at, own);
        if (away > FAR) far++;
        if (away <= NEAR) close++;
      }
      if (other >= 0) {
        int away = distance(at, other);
        if (away > FAR) far++;
        if (away <= BESIDE) close++;
      }
      if (number >= CORNERS_DONE) return;
      int across = edge(at % 19);
      int up = edge(at / 19);
      int low = Math.min(across, up);
      int line = low == 4 ? 1 : low == 3 ? -1 : 0;
      early++;
      earlyLines += line;
      if (number >= OPENING) return;
      opening++;
      openingLines += line;
      if (Math.max(across, up) == 4) corners += line;
    }

    Manner manner() {
      double lines = ((double) openingLines / opening + (double) earlyLines / early) / 2;
      return new Manner((double) (far - close) / moves, lines + corners / 8.0);
    }

    private static int edge(int i) {
      return Math.min(i, 18 - i) + 1;
    }

    private static int distance(int a, int b) {
      int x = a % 19 - b % 19;
      int y = a / 19 - b / 19;
      return x * x + y * y;
    }
  }
}
