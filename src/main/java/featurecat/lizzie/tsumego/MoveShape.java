package featurecat.lizzie.tsumego;

import java.util.ArrayList;
import java.util.List;

/**
 * What a move looks like on the board, to tell a tesuji from a plain move: a sacrifice (the stone
 * is left in atari), a placement (it touches only the opponent), a first-line move, a capture.
 */
final class MoveShape {
  /** Scores at or below this are not worth a problem: captures and plain solid moves. */
  static final int DULL = -3;

  private final boolean captures;
  private final boolean sacrifice;
  private final boolean placement;
  private final boolean firstLine;
  private final boolean ataris;
  private final boolean solid;
  private final boolean nearDefender;

  private MoveShape(
      boolean captures,
      boolean sacrifice,
      boolean placement,
      boolean firstLine,
      boolean ataris,
      boolean solid,
      boolean nearDefender) {
    this.captures = captures;
    this.sacrifice = sacrifice;
    this.placement = placement;
    this.firstLine = firstLine;
    this.ataris = ataris;
    this.solid = solid;
    this.nearDefender = nearDefender;
  }

  /** The shape of {@code colour} playing at (x, y); an illegal move is all false and dull. */
  static MoveShape of(TsumegoPosition position, int x, int y, byte colour) {
    byte other = (byte) (3 - colour);
    boolean near = false;
    for (int dy = -1; dy <= 1; dy++) {
      for (int dx = -1; dx <= 1; dx++) {
        int nx = x + dx;
        int ny = y + dy;
        if (nx >= 0
            && ny >= 0
            && nx < position.width()
            && ny < position.height()
            && position.stoneAt(nx, ny) == position.defender()) {
          near = true;
        }
      }
    }
    int own = 0;
    int opponent = 0;
    int[][] d = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
    for (int[] dd : d) {
      int nx = x + dd[0];
      int ny = y + dd[1];
      if (nx < 0 || ny < 0 || nx >= position.width() || ny >= position.height()) {
        continue;
      }
      byte s = position.stoneAt(nx, ny);
      own += s == colour ? 1 : 0;
      opponent += s == other ? 1 : 0;
    }
    SearchBoard board = new SearchBoard(position);
    int p = board.pointAt(x, y);
    int before = count(board, other);
    if (!board.play(p, colour, true)) {
      return new MoveShape(true, false, false, false, false, true, near);
    }
    boolean captures = count(board, other) < before;
    int liberties = board.liberties(p, 3);
    boolean ataris = false;
    for (int dd : board.dirs()) {
      int q = p + dd;
      if (board.at(q) == other && board.liberties(q, 2) == 1) {
        ataris = true;
      }
    }
    boolean firstLine = x == 0 || y == 0 || x == position.width() - 1 || y == position.height() - 1;
    return new MoveShape(
        captures,
        !captures && liberties == 1,
        own == 0 && opponent >= 1,
        firstLine,
        ataris,
        own > 0 && liberties >= 3,
        near);
  }

  private static int count(SearchBoard board, byte colour) {
    int n = 0;
    for (int y = 0; y < board.height; y++) {
      for (int x = 0; x < board.width; x++) {
        n += board.at(board.point(x, y)) == colour ? 1 : 0;
      }
    }
    return n;
  }

  boolean captures() {
    return captures;
  }

  boolean nearDefender() {
    return nearDefender;
  }

  /** Higher is more tesuji-like. */
  int tesujiScore() {
    if (captures) {
      return DULL - 2;
    }
    int score = 0;
    score += sacrifice ? 4 : 0;
    score += placement ? 3 : 0;
    score += firstLine ? 1 : 0;
    score -= ataris && !sacrifice ? 1 : 0;
    score -= solid ? 2 : 0;
    return score;
  }

  /** Short names of what the move is, for the problem's description. */
  List<String> tags() {
    List<String> tags = new ArrayList<>();
    if (sacrifice) {
      tags.add("sacrifice");
    }
    if (placement) {
      tags.add("placement");
    }
    if (firstLine) {
      tags.add("first-line");
    }
    return tags;
  }
}
