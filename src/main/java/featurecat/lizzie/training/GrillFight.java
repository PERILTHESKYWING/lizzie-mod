package featurecat.lizzie.training;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Optional;

/**
 * When a Grill Me puzzle is a fight that has to be played out, not just started well. After a good
 * answer the engine's reply is played, and the player answers again for as long as the engine's
 * moves still belong to the fight that the blunder was part of, up to {@link #MAX_MOVES} moves, the
 * way the engine's own variation plays it out.
 *
 * <p>A move belongs to the fight when it is played on its ground ({@link Area}: the points of the
 * blunder, the best move and every move of the fight so far, plus every stone of the groups they
 * touch) or within {@link #REACH} lines of it. A move far away still belongs when the engine's line
 * shows it is a short trip that comes straight back: it is answered where it was played and the
 * next move is on the fight's ground again, as with a ko threat and the ko after it. A big move
 * elsewhere, after which the line stays elsewhere, ends the fight. So does a fight that has calmed
 * down: when a move elsewhere is about as good as going on ({@link #urgent}), the player would
 * rightly turn away, so there is nothing left to find.
 *
 * <p>Everything comes from the analysis the engine already does (its best moves, their values and
 * their lines) and the stones on the board; there is no model of its own.
 */
public final class GrillFight {
  /** The player answers at most this many moves of one fight, the first answer included. */
  public static final int MAX_MOVES = 12;

  /** How many lines from the fight's ground a move may be and still belong to it. */
  static final int REACH = 2;

  /** The fight goes on only while the best move elsewhere loses at least this much win rate... */
  static final double URGENT_GAP = 3.0;

  /** ...or, where the game is decided, at least this many points. */
  static final double URGENT_POINTS = 1.5;

  private GrillFight() {}

  /**
   * The stones on the board: 0 for an empty point, 1 for black, 2 for white, at {@code x * height +
   * y}.
   */
  public record Stones(int width, int height, byte[] cells) {
    public static Stones empty(int width, int height) {
      return new Stones(width, height, new byte[width * height]);
    }

    int at(int x, int y) {
      return x < 0 || y < 0 || x >= width || y >= height ? -1 : cells[x * height + y];
    }

    /**
     * These stones with one more at {@code x}, {@code y}; for tests and positions built by hand.
     */
    public Stones with(int x, int y, boolean black) {
      byte[] next = cells.clone();
      next[x * height + y] = (byte) (black ? 1 : 2);
      return new Stones(width, height, next);
    }
  }

  /** The fight's ground: the points played in it and every stone of the groups they touch. */
  public static final class Area {
    private final int width;
    private final int height;
    private final boolean[] points;

    private Area(int width, int height, boolean[] points) {
      this.width = width;
      this.height = height;
      this.points = points;
    }

    public static Area empty(int width, int height) {
      return new Area(width, height, new boolean[width * height]);
    }

    /**
     * The ground with {@code point} added, and every group of {@code stones} on it or next to it:
     * the stones the move fights over.
     */
    public Area with(int[] point, Stones stones) {
      if (!onBoard(point)) {
        return this;
      }
      boolean[] next = points.clone();
      next[point[0] * height + point[1]] = true;
      if (stones != null && stones.width() == width && stones.height() == height) {
        int[][] around = {{0, 0}, {1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        for (int[] step : around) {
          int x = point[0] + step[0];
          int y = point[1] + step[1];
          if (stones.at(x, y) > 0 && !next[x * height + y]) {
            addGroup(next, stones, x, y);
          }
        }
      }
      return new Area(width, height, next);
    }

    private void addGroup(boolean[] into, Stones stones, int x0, int y0) {
      int color = stones.at(x0, y0);
      Deque<int[]> open = new ArrayDeque<>();
      open.push(new int[] {x0, y0});
      into[x0 * height + y0] = true;
      while (!open.isEmpty()) {
        int[] at = open.pop();
        for (int[] step : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
          int x = at[0] + step[0];
          int y = at[1] + step[1];
          if (stones.at(x, y) == color && !into[x * height + y]) {
            into[x * height + y] = true;
            open.push(new int[] {x, y});
          }
        }
      }
    }

    public boolean contains(int x, int y) {
      return x >= 0 && y >= 0 && x < width && y < height && points[x * height + y];
    }

    /** Whether {@code point} is within {@link #REACH} lines of the ground, either way. */
    public boolean near(int[] point) {
      if (!onBoard(point)) {
        return false;
      }
      for (int x = point[0] - REACH; x <= point[0] + REACH; x++) {
        for (int y = point[1] - REACH; y <= point[1] + REACH; y++) {
          if (contains(x, y)) {
            return true;
          }
        }
      }
      return false;
    }

    /** How many points the ground covers. */
    public int size() {
      int count = 0;
      for (boolean point : points) {
        if (point) {
          count++;
        }
      }
      return count;
    }

    private boolean onBoard(int[] point) {
      return point != null
          && point.length >= 2
          && point[0] >= 0
          && point[1] >= 0
          && point[0] < width
          && point[1] < height;
    }
  }

  /**
   * Whether the move that starts {@code line} (the engine's line, as board points) belongs to the
   * fight: it is near its ground, or it is a trip away that is answered on the spot and followed by
   * a move on the ground again, such as a ko threat.
   */
  public static boolean belongs(Area area, List<int[]> line) {
    if (area == null || line == null || line.isEmpty() || line.get(0) == null) {
      return false;
    }
    int[] move = line.get(0);
    if (area.near(move)) {
      return true;
    }
    return line.size() >= 3
        && line.get(1) != null
        && apart(line.get(1), move) <= REACH
        && area.near(line.get(2));
  }

  /**
   * Whether the fight is still the place to play for the side to move: every well-searched move
   * that does not belong to it is clearly worse than the best move. A fight that has calmed down,
   * where turning away is about as good, is over.
   *
   * @param candidates the engine's moves, best first
   * @param belongs for each candidate, whether its line belongs to the fight
   */
  public static boolean urgent(
      List<Candidate> candidates, List<Boolean> belongs, boolean hasScore) {
    if (candidates.isEmpty()) {
      return false;
    }
    Candidate best = candidates.get(0);
    boolean byPoints = hasScore && GrillVerdict.decided(best.winrate());
    for (int i = 1; i < candidates.size() && i < belongs.size(); i++) {
      Candidate other = candidates.get(i);
      if (Boolean.TRUE.equals(belongs.get(i)) || other.visits() * 10 < best.visits()) {
        continue; // part of the fight, or too little searched to compare
      }
      double gap =
          byPoints ? best.scoreLead() - other.scoreLead() : best.winrate() - other.winrate();
      if (gap < (byPoints ? URGENT_POINTS : URGENT_GAP)) {
        return false;
      }
    }
    return true;
  }

  /** How many lines apart two points are, the larger of the two directions. */
  static int apart(int[] a, int[] b) {
    return Math.max(Math.abs(a[0] - b[0]), Math.abs(a[1] - b[1]));
  }

  /**
   * The engine's reply to the answer, as "Q16", or empty when it is unknown or a pass.
   *
   * @param afterAnswer the search of the position after the answer, from the opponent's side; used
   *     when it has looked far enough
   * @param answerLine the engine's line starting with the answer, from the search before it, or an
   *     empty list
   */
  public static Optional<String> reply(Position afterAnswer, List<String> answerLine) {
    if (afterAnswer != null && afterAnswer.visits() >= GrillCheck.MIN_VISITS) {
      Optional<String> best = afterAnswer.best().map(Candidate::move);
      if (best.isPresent()) {
        return playable(best.get());
      }
    }
    if (answerLine != null && answerLine.size() >= 2) {
      return playable(answerLine.get(1));
    }
    return Optional.empty();
  }

  private static Optional<String> playable(String move) {
    String name = GrillJudge.normalize(move);
    return name.isEmpty() || name.equals("pass") ? Optional.empty() : Optional.of(name);
  }

  /**
   * The fight's next move for the player, as a puzzle of its own, once {@link #belongs} has said
   * the engine's best move there is part of the fight; empty without a searched move. A move counts
   * as found when it is about as good as the engine's (Good or better): many fights have more than
   * one way through.
   *
   * @param atReply the search of the position after the reply, from the player's side
   * @param moveNumber the number of the move the player now plays
   * @param black whether the player has Black
   */
  public static Optional<GrillPuzzle> nextMove(Position atReply, int moveNumber, boolean black) {
    List<Candidate> candidates = atReply.candidates();
    if (candidates.isEmpty()) {
      return Optional.empty();
    }
    Candidate best = candidates.get(0);
    Candidate second = candidates.size() > 1 ? candidates.get(1) : null;
    double gap = second == null ? 0 : Math.max(0, best.winrate() - second.winrate());
    double pointsGap =
        atReply.hasScore() && second != null
            ? Math.max(0, best.scoreLead() - second.scoreLead())
            : Double.NaN;
    // There is no game move to beat: the runner-up stands in for it, but never so close that a
    // good move would not count.
    double winrateLoss = Math.max(gap, GrillVerdict.GOOD_LOSS + GrillVerdict.MIN_IMPROVEMENT);
    return Optional.of(new GrillPuzzle(moveNumber, black, "", winrateLoss, pointsGap));
  }

  /** The verdict of a fight: its worst move. */
  public static GrillVerdict worst(GrillVerdict a, GrillVerdict b) {
    return a == null ? b : b == null ? a : a.compareTo(b) >= 0 ? a : b;
  }

  /** Shortcuts so callers can read the judge's records as fight inputs. */
  public record Position(
      int visits, double winrate, double scoreLead, boolean hasScore, List<Candidate> candidates) {
    public Position {
      candidates = List.copyOf(candidates);
    }

    public static Position of(GrillJudge.Position position) {
      return new Position(
          position.visits(),
          position.winrate(),
          position.scoreLead(),
          position.hasScore(),
          position.candidates().stream()
              .map(c -> new Candidate(c.move(), c.visits(), c.winrate(), c.scoreLead()))
              .toList());
    }

    Optional<Candidate> best() {
      return candidates.isEmpty() ? Optional.empty() : Optional.of(candidates.get(0));
    }
  }

  public record Candidate(String move, int visits, double winrate, double scoreLead) {}
}
