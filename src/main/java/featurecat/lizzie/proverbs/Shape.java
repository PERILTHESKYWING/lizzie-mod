package featurecat.lizzie.proverbs;

import featurecat.lizzie.explorer.GoPosition;
import featurecat.lizzie.practice.Chain;
import featurecat.lizzie.study.StudyMove;
import featurecat.lizzie.study.StudyQuery;

/**
 * A mistake as shapes on the board: the position, the move played, and the better one. Shapes are
 * the same whichever way the board is turned and whoever has Black.
 */
public final class Shape {
  private static final int[][] STRAIGHT = {{1, 0}, {0, 1}, {-1, 0}, {0, -1}};
  private static final int[][] DIAGONAL = {{1, 1}, {-1, 1}, {-1, -1}, {1, -1}};

  private final GoPosition before;
  private final byte me;
  private final byte you;
  private final int played;
  private final int best;
  private final int last;
  private final int reply;
  private final int number;
  private final int width;
  private final int height;

  /**
   * @param before the position the mistake was made in, with its side to move
   * @param played the move played
   * @param best the better move
   * @param last the opponent's move before it, or -1
   * @param reply the opponent's best answer to it, or -1 when unknown
   * @param number the move's number in the game
   */
  public Shape(GoPosition before, int played, int best, int last, int reply, int number) {
    this.before = before;
    this.me = before.isBlackToMove() ? GoPosition.BLACK : GoPosition.WHITE;
    this.you = before.isBlackToMove() ? GoPosition.WHITE : GoPosition.BLACK;
    this.played = played;
    this.best = best;
    this.last = last;
    this.reply = reply;
    this.number = number;
    this.width = before.width();
    this.height = before.height();
  }

  /**
   * @param reply the opponent's best answer to the move played, or null when unknown
   */
  public static Shape of(StudyMove move, String reply) {
    StudyQuery before = move.before();
    int width = before.width();
    int height = before.height();
    return new Shape(
        before.position(),
        StudyQuery.point(move.played(), width, height),
        StudyQuery.point(move.best(), width, height),
        before.lastPoint(),
        StudyQuery.point(reply, width, height),
        move.number());
  }

  // The board

  /** The point {@code dx}, {@code dy} away from {@code point}, or -1 off the board. */
  private int at(int point, int dx, int dy) {
    int x = point % width + dx;
    int y = point / width + dy;
    return x < 0 || y < 0 || x >= width || y >= height ? -1 : y * width + x;
  }

  private boolean is(int point, byte stone) {
    return point >= 0 && before.get(point) == stone;
  }

  private boolean isEmpty(int point) {
    return is(point, GoPosition.EMPTY);
  }

  /** The line of a point, 1 at the edge. */
  private int line(int point) {
    int x = point % width;
    int y = point / width;
    return 1 + Math.min(Math.min(x, width - 1 - x), Math.min(y, height - 1 - y));
  }

  private int far(int a, int b) {
    return Math.max(Math.abs(a % width - b % width), Math.abs(a / width - b / width));
  }

  private boolean touches(int point, byte stone) {
    for (int[] d : STRAIGHT) if (is(at(point, d[0], d[1]), stone)) return true;
    return false;
  }

  private GoPosition after(int move) {
    GoPosition next = before.copy();
    next.play(move, me);
    return next;
  }

  private static int liberties(GoPosition position, int stone) {
    Chain chain = Chain.at(position, stone);
    return chain == null ? 0 : chain.liberties().size();
  }

  // The proverbs

  boolean isHaneAtTheHead(int stones) {
    if (best < 0) return false;
    for (int[] d : STRAIGHT) {
      // The row runs away from the best move; its first stone has one of mine beside it.
      boolean row = true;
      for (int i = 1; i <= stones; i++) row &= is(at(best, d[0] * i, d[1] * i), you);
      if (!row || is(at(best, d[0] * (stones + 1), d[1] * (stones + 1)), you)) continue;
      for (int side = -1; side <= 1; side += 2) {
        boolean beside = true;
        for (int i = 1; i <= Math.min(2, stones); i++) {
          beside &= is(at(best, d[0] * i + side * d[1], d[1] * i + side * d[0]), me);
        }
        if (beside && line(best) > 2) return true;
      }
    }
    return false;
  }

  boolean isAtTheWaistOfAKnight() {
    if (best < 0 || line(best) < 2) return false;
    for (int[] d : STRAIGHT) {
      for (int side = -1; side <= 1; side += 2) {
        // Stones at one end beside the best move, and a knight's move away past it.
        int near = at(best, -d[0], -d[1]);
        int end = at(best, d[0] + side * d[1], d[1] + side * d[0]);
        int other = at(best, side * d[1], side * d[0]);
        if (is(near, you) && is(end, you) && isEmpty(other) && !touches(best, me)) return true;
      }
    }
    return false;
  }

  /** The points where cutting {@code stone}'s colour apart is possible: between two diagonals. */
  private boolean isCut(int point, byte stone) {
    if (!isEmpty(point)) return false;
    for (int i = 0; i < 4; i++) {
      int[] a = STRAIGHT[i];
      int[] b = STRAIGHT[(i + 1) % 4];
      int one = at(point, a[0], a[1]);
      int two = at(point, b[0], b[1]);
      int corner = at(point, a[0] + b[0], a[1] + b[1]);
      if (is(one, stone) && is(two, stone) && !is(corner, stone) && !connected(one, two)) {
        return true;
      }
      // Stones with one point between them.
      int[] c = STRAIGHT[(i + 2) % 4];
      if (i < 2 && is(one, stone) && is(at(point, c[0], c[1]), stone)) {
        if (!connected(one, at(point, c[0], c[1]))) return true;
      }
    }
    return false;
  }

  private boolean connected(int a, int b) {
    Chain chain = Chain.at(before, a);
    return chain != null && chain.stones().contains(b);
  }

  boolean peekedInsteadOfCutting() {
    return played >= 0
        && best >= 0
        && far(played, best) == 1
        && isBeside(played, best)
        && isCut(best, you)
        && !isCut(played, you);
  }

  private boolean isBeside(int a, int b) {
    return Math.abs(a % width - b % width) + Math.abs(a / width - b / width) == 1;
  }

  boolean leftAPeekUnanswered() {
    return last >= 0
        && best >= 0
        && isBeside(last, best)
        && isCut(best, me)
        && !is(played, me)
        && far(played, best) > 1;
  }

  boolean shouldExtendFromACrosscut() {
    if (last < 0 || best < 0) return false;
    for (int[] d : DIAGONAL) {
      int friend = at(last, d[0], d[1]);
      int one = at(last, d[0], 0);
      int two = at(last, 0, d[1]);
      if (!is(friend, you) || !is(one, me) || !is(two, me)) continue;
      boolean extends_ = isBeside(best, one) || isBeside(best, two);
      if (extends_ && !putsInAtari(best) && putsInAtari(played)) return true;
    }
    return false;
  }

  /** Whether the move leaves stones of the opponent next to it with one liberty. */
  private boolean putsInAtari(int move) {
    if (move < 0) return false;
    GoPosition after = after(move);
    for (int[] d : STRAIGHT) {
      int next = at(move, d[0], d[1]);
      if (is(next, you) && after.get(next) == you && liberties(after, next) == 1) return true;
    }
    return false;
  }

  /** How many stones the move takes. */
  private int captures(int move) {
    GoPosition after = after(move);
    int gone = 0;
    for (int p = 0; p < width * height; p++) {
      if (before.get(p) == you && after.get(p) == GoPosition.EMPTY) gone++;
    }
    return gone;
  }

  boolean leftCuttingStones() {
    if (best < 0 || captures(best) == 0 || captures(best) > 4) return false;
    // The stones it takes touch two groups of mine.
    for (int[] d : STRAIGHT) {
      int stone = at(best, d[0], d[1]);
      if (!is(stone, you) || liberties(before, stone) != 1) continue;
      Chain first = null;
      for (int taken : Chain.at(before, stone).stones()) {
        for (int[] e : STRAIGHT) {
          int mine = at(taken, e[0], e[1]);
          if (!is(mine, me)) continue;
          if (first == null) first = Chain.at(before, mine);
          else if (!first.stones().contains(mine)) return true;
        }
      }
    }
    return false;
  }

  boolean isOneTwoPoint() {
    if (best < 0) return false;
    int x = Math.min(best % width, width - 1 - best % width);
    int y = Math.min(best / width, height - 1 - best / width);
    return Math.min(x, y) == 0 && Math.max(x, y) == 1;
  }

  boolean shouldAnswerContactWithAHane() {
    if (last < 0 || best < 0 || line(last) < 2) return false;
    if (touches(last, you) || !touches(last, me)) return false;
    if (!isBeside(best, last) || touches(best, me)) return false;
    for (int[] d : DIAGONAL) { // a hane goes around: my stone is diagonal to it
      int mine = at(best, d[0], d[1]);
      if (is(mine, me) && isBeside(mine, last)) return !(isBeside(played, last) && isHane(played));
    }
    return false;
  }

  private boolean isHane(int move) {
    return move >= 0 && !touches(move, me);
  }

  private boolean makesEmptyTriangle(int move) {
    if (move < 0 || captures(move) > 0) return false;
    for (int[] d : DIAGONAL) {
      int one = at(move, d[0], 0);
      int two = at(move, 0, d[1]);
      int far = at(move, d[0], d[1]);
      // The move as the corner of the triangle, or as one of its arms.
      if (is(one, me) && is(two, me) && isEmpty(far)) return true;
      if (is(one, me) && is(far, me) && isEmpty(two)) return true;
      if (is(two, me) && is(far, me) && isEmpty(one)) return true;
    }
    return false;
  }

  boolean madeAnEmptyTriangle() {
    return played >= 0
        && best >= 0
        && far(played, best) <= 3 // the same thing in good shape was close by
        && line(played) > 1
        && makesEmptyTriangle(played)
        && !makesEmptyTriangle(best);
  }

  boolean gaveAThoughtlessAtari() {
    return putsInAtari(played) && !putsInAtari(best) && played >= 0 && captures(played) == 0;
  }

  boolean savedAFewStones() {
    if (played < 0 || best < 0 || far(played, best) < 5) return false;
    int saved = 0;
    for (int[] d : STRAIGHT) {
      int stone = at(played, d[0], d[1]);
      if (is(stone, me) && liberties(before, stone) == 1) {
        saved = Math.max(saved, Chain.at(before, stone).stones().size());
      }
    }
    return saved > 0 && saved <= 3;
  }

  boolean pushedFromBehind() {
    if (played < 0 || line(played) < 3 || best >= 0 && far(played, best) < 2) return false;
    for (int[] d : STRAIGHT) {
      if (!is(at(played, -d[0], -d[1]), me)) continue;
      for (int side = -1; side <= 1; side += 2) {
        int sx = side * d[1];
        int sy = side * d[0];
        // The opponent's row beside mine is already ahead.
        if (is(at(played, -d[0] + sx, -d[1] + sy), you)
            && is(at(played, sx, sy), you)
            && isEmpty(at(played, d[0], d[1]))
            && !is(at(played, -sx, -sy), you)) {
          return true;
        }
      }
    }
    return false;
  }

  boolean crawledOnTheSecondLine() {
    if (played < 0 || best < 0 || number > 140) return false;
    if (line(played) != 2 || line(best) <= 2) return false;
    for (int[] d : STRAIGHT) {
      int above = at(played, d[0], d[1]);
      if (above < 0 || line(above) != 3 || !is(above, you)) continue;
      return is(at(played, d[1], d[0]), me) || is(at(played, -d[1], -d[0]), me);
    }
    return false;
  }

  /** Whether nobody has a stone in the corner of {@code point} yet, and it is a corner move. */
  private boolean opensACorner(int point) {
    if (point < 0) return false;
    int x = point % width;
    int y = point / width;
    int dx = Math.min(x, width - 1 - x);
    int dy = Math.min(y, height - 1 - y);
    if (dx < 2 || dy < 2 || dx > 5 || dy > 5) return false;
    for (int j = 0; j < 7; j++) {
      for (int i = 0; i < 7; i++) {
        int there =
            (y < height / 2 ? j : height - 1 - j) * width + (x < width / 2 ? i : width - 1 - i);
        if (before.get(there) != GoPosition.EMPTY) return false;
      }
    }
    return true;
  }

  boolean shouldTakeACorner() {
    return width >= 15 && number <= 30 && opensACorner(best) && !opensACorner(played);
  }

  boolean leftTheFight() {
    return last >= 0
        && played >= 0
        && best >= 0
        && number > 12
        && far(best, last) <= 4
        && far(played, last) >= 8;
  }

  boolean followedTheOpponent() {
    return last >= 0 && played >= 0 && best >= 0 && far(played, last) <= 2 && far(best, last) >= 8;
  }

  boolean shouldJump() {
    if (best < 0 || line(best) < 4 || touches(best, me) || touches(best, you)) return false;
    for (int[] d : STRAIGHT) {
      int between = at(best, d[0], d[1]);
      int from = at(best, 2 * d[0], 2 * d[1]);
      // Out into the centre, away from the edge.
      if (isEmpty(between) && is(from, me) && line(from) < line(best)) {
        return played < 0 || far(played, best) <= 6;
      }
    }
    return false;
  }

  boolean isTheOpponentsPointToo() {
    return reply >= 0 && reply == best;
  }

  boolean blockedTheNarrowSide() {
    if (last < 0 || best < 0 || played < 0 || width != height) return false;
    int x = last % width;
    int y = last / width;
    int dx = x < width / 2 ? 1 : -1;
    int dy = y < height / 2 ? 1 : -1;
    boolean threeThree = Math.min(x, width - 1 - x) == 2 && Math.min(y, height - 1 - y) == 2;
    int one = at(last, dx, 0);
    int two = at(last, 0, dy);
    return threeThree
        && is(at(last, dx, dy), me)
        && (best == one && played == two || best == two && played == one);
  }
}
