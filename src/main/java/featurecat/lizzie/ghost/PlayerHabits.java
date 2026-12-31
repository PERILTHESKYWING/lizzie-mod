package featurecat.lizzie.ghost;

import featurecat.lizzie.explorer.CanonicalPosition;
import featurecat.lizzie.explorer.GoPosition;
import featurecat.lizzie.explorer.PlayedGame;
import featurecat.lizzie.explorer.PositionKey;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/**
 * How one player plays, learnt from their games: the openings and corner patterns they choose, and
 * the shapes they reach for more often than the people they play. Their opponents are the measure
 * of what is usual, because they are of the same strength. Colours do not matter: everything is
 * seen from the side to move.
 *
 * <p>What it knows changes the odds that any player of the rank would play a move, step by step:
 * shapes first, then what the player did in a corner that looked the same, then what they did in
 * the same position. The more often something was seen, the more it counts.
 */
public final class PlayerHabits {
  /** The moves of a game that are kept position by position. */
  private static final int BOOK = 60;

  /** How many games of its own the usual play counts for, in a position and in a corner. */
  private static final double POSITION_DOUBT = 2;

  private static final double CORNER_DOUBT = 4;

  /** How many times a shape must be expected before the player's own count is believed. */
  private static final double SHAPE_DOUBT = 8;

  private static final double MOST = 3;

  private static final int NOTHING = -2;

  /** What the player did, by the canonical point: how often each, and how often in all. */
  private static final class Choices {
    /** Points and their counts in turn; most positions were met once. */
    private int[] counts = new int[2];

    private int all;

    void add(int move) {
      all++;
      for (int i = 0; i < counts.length; i += 2) {
        if (counts[i + 1] == 0) counts[i] = move;
        if (counts[i] != move) continue;
        counts[i + 1]++;
        return;
      }
      int end = counts.length;
      counts = Arrays.copyOf(counts, 2 * end);
      counts[end] = move;
      counts[end + 1] = 1;
    }

    int of(int move) {
      for (int i = 0; i < counts.length; i += 2) if (counts[i] == move) return counts[i + 1];
      return 0;
    }
  }

  private final boolean onlyPositions;
  private final Map<PositionKey, Choices> positions = new HashMap<>();
  private final Map<Long, Choices> corners = new HashMap<>();
  private final ShapeCounts shapes = new ShapeCounts();
  private int games;

  public PlayerHabits() {
    this(false);
  }

  /**
   * @param onlyPositions for players of 9 dan and above: what they did in the very same position
   *     tells their next move, their corners and shapes only mislead. Measured on newer games than
   *     were learnt from, of 16 professionals and a 9 dan; for players of 8 kyu to 4 dan all of it
   *     helps
   */
  PlayerHabits(boolean onlyPositions) {
    this.onlyPositions = onlyPositions;
  }

  public int games() {
    return games;
  }

  /** Learns from one 19x19 game; {@code black} is the player's colour. */
  public void add(PlayedGame game, boolean black) {
    if (game.start().width() != 19 || game.start().height() != 19) return;
    GoPosition board = game.start().copy();
    ShapeCounts.Reader reader = shapes.new Reader();
    for (int i = 0; i < game.length(); i++) {
      int move = game.moves()[i];
      byte colour = game.colour(i);
      if (move >= 0) {
        boolean own = game.black()[i] == black;
        if (!onlyPositions) reader.count(board, move, colour, own);
        if (own) {
          byte[] cells = Seen.from(board, colour);
          if (i < BOOK) {
            CanonicalPosition same = position(board, cells);
            positions.computeIfAbsent(same.key(), k -> new Choices()).add(same.canonicalMove(move));
          }
          Seen.Corner corner = onlyPositions ? null : Seen.corner(cells, move);
          if (corner != null) {
            corners.computeIfAbsent(corner.key(), k -> new Choices()).add(corner.canonical(move));
          }
        }
      }
      if (move >= 0) board.play(move, colour);
    }
    games++;
  }

  private static CanonicalPosition position(GoPosition board, byte[] cells) {
    return CanonicalPosition.of(19, 19, cells, true, board.koPoint());
  }

  /**
   * What the player is likely to play where any player of the rank plays {@code points} with the
   * odds {@code usual}.
   *
   * @param board a 19x19 position
   * @param blackToMove whose move it is: the player's
   * @return their odds, in the same order and with the same sum
   */
  public double[] odds(GoPosition board, boolean blackToMove, int[] points, double[] usual) {
    return odds(board, blackToMove, points, usual, GoPosition.PASS);
  }

  /**
   * The same in a position of a game that was learnt from, as if it had not been.
   *
   * @param forgotten what the player did there, or a pass for a position of another game
   */
  double[] odds(
      GoPosition board, boolean blackToMove, int[] points, double[] usual, int forgotten) {
    double[] odds = usual.clone();
    if (games == 0 || board.width() != 19 || board.height() != 19) return odds;
    byte[] cells = Seen.from(board, blackToMove ? GoPosition.BLACK : GoPosition.WHITE);
    double all = sum(usual);
    if (all <= 0) return odds;
    scale(odds, 1);
    if (!onlyPositions) {
      for (int i = 0; i < odds.length; i++) {
        odds[i] *= shapes.liking(Seen.shape(cells, points[i]), SHAPE_DOUBT, MOST);
      }
      scale(odds, 1);
      byCorner(cells, points, odds, forgotten);
    }
    CanonicalPosition same = position(board, cells);
    Choices known = positions.get(same.key());
    if (known != null) {
      int forget = forgotten < 0 ? NOTHING : same.canonicalMove(forgotten);
      for (int i = 0; i < odds.length; i++) {
        odds[i] = lean(odds[i], known, same.canonicalMove(points[i]), POSITION_DOUBT, forget);
      }
    }
    scale(odds, all);
    return odds;
  }

  /**
   * What the player did when a position, or a corner of it, was the same.
   *
   * @param times how often they played the move
   * @param of how often they moved there
   */
  public record Known(int times, int of) {}

  /** How often the player made this move before, where it looked the same. */
  public Known known(GoPosition board, boolean blackToMove, int point) {
    if (board.width() != 19 || board.height() != 19) return new Known(0, 0);
    byte[] cells = Seen.from(board, blackToMove ? GoPosition.BLACK : GoPosition.WHITE);
    CanonicalPosition same = position(board, cells);
    Known whole = known(positions.get(same.key()), same.canonicalMove(point));
    Seen.Corner corner = onlyPositions ? null : Seen.corner(cells, point);
    if (corner == null) return whole;
    Known part = known(corners.get(corner.key()), corner.canonical(point));
    return part.of() > whole.of() ? part : whole;
  }

  private static Known known(Choices choices, int move) {
    return choices == null ? new Known(0, 0) : new Known(choices.of(move), choices.all);
  }

  /** Shifts the odds within each corner that the player has seen before; its sum stays. */
  private void byCorner(byte[] cells, int[] points, double[] odds, int forgotten) {
    double[] before = new double[4];
    double[] after = new double[4];
    double[] changed = odds.clone();
    Seen.Corner[] seen = new Seen.Corner[4];
    for (int i = 0; i < points.length; i++) {
      int where = Seen.cornerOf(points[i]);
      if (where >= 0) before[where] += odds[i];
    }
    for (int i = 0; i < points.length; i++) {
      int where = Seen.cornerOf(points[i]);
      if (where < 0 || before[where] <= 0) continue;
      if (seen[where] == null) seen[where] = Seen.corner(cells, points[i]);
      Choices known = corners.get(seen[where].key());
      if (known == null) continue;
      int forget =
          forgotten >= 0 && Seen.cornerOf(forgotten) == where
              ? seen[where].canonical(forgotten)
              : NOTHING;
      int point = seen[where].canonical(points[i]);
      changed[i] =
          before[where] * lean(odds[i] / before[where], known, point, CORNER_DOUBT, forget);
      after[where] += changed[i];
    }
    for (int i = 0; i < points.length; i++) {
      int where = Seen.cornerOf(points[i]);
      if (where >= 0 && after[where] > 0) odds[i] = changed[i] * before[where] / after[where];
    }
  }

  /**
   * @param forget a move the player made there once that does not count, or {@link #NOTHING}
   */
  private static double lean(double usual, Choices known, int move, double doubt, int forget) {
    boolean less = forget != NOTHING && known.of(forget) > 0;
    int times = known.of(move) - (less && move == forget ? 1 : 0);
    return (doubt * usual + times) / (doubt + known.all - (less ? 1 : 0));
  }

  private static double sum(double[] values) {
    double sum = 0;
    for (double value : values) sum += value;
    return sum;
  }

  private static void scale(double[] values, double to) {
    double sum = sum(values);
    if (sum <= 0) return;
    for (int i = 0; i < values.length; i++) values[i] *= to / sum;
  }
}
