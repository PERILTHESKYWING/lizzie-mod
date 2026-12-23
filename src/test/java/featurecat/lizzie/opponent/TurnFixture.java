package featurecat.lizzie.opponent;

import featurecat.lizzie.rules.Stone;
import featurecat.lizzie.training.PositionReview;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

/** Small positions for the style tests: the AI is Black, the player White. */
final class TurnFixture {
  private TurnFixture() {}

  /** A 19x19 board with stones such as "B:Q16 W:D4", early in the game. */
  static OpponentBoard board(String stones) {
    return board(stones, 30);
  }

  static OpponentBoard board(String stones, int moveNumber) {
    Stone[] points = new Stone[361];
    Arrays.fill(points, Stone.EMPTY);
    OpponentBoard empty = new OpponentBoard(19, 19, points, true, moveNumber);
    for (String stone : stones.trim().split("\\s+")) {
      if (!stone.isEmpty()) {
        int[] point = empty.point(stone.substring(2));
        points[point[0] * 19 + point[1]] = stone.startsWith("B") ? Stone.BLACK : Stone.WHITE;
      }
    }
    return new OpponentBoard(19, 19, points, true, moveNumber);
  }

  /** A well-searched move that loses {@code loss} points. */
  static MoveOption option(String move, double share, double loss) {
    return new MoveOption(move, share, 20, 5.0 - loss, 10.0, loss);
  }

  static Turn turn(OpponentBoard board, MoveOption... options) {
    return new Turn(board, List.of(options), 5.0, Lookahead.NONE);
  }

  static Turn turn(OpponentBoard board, double lead, Lookahead lookahead, MoveOption... options) {
    return new Turn(board, List.of(options), lead, lookahead);
  }

  /** The player's view: a best move with {@code found} of the odds, the rest losing the stake. */
  static PositionReview problem(double found, double stake) {
    return new PositionReview(
        -5.0,
        20.0,
        List.of(
            new PositionReview.Candidate("K10", 30, -5.0),
            new PositionReview.Candidate("C3", 20, -5.0 - stake)),
        Map.of("K10", found, "C3", 1.0 - found));
  }
}
