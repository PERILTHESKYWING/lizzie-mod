package featurecat.lizzie.highlights;

import featurecat.lizzie.explorer.GoPosition;
import featurecat.lizzie.rules.BoardData;
import featurecat.lizzie.rules.BoardHistoryNode;
import featurecat.lizzie.rules.Stone;
import featurecat.lizzie.study.GameMoves;
import featurecat.lizzie.study.StudyQuery;
import java.util.ArrayList;
import java.util.List;

/**
 * The board after one move of the main line, and how the game stands there.
 *
 * @param number the move's number, 0 for the start
 * @param board the stones on the board
 * @param point the move, or -1 for a pass or the start
 * @param black whether Black made it
 * @param taken how many stones it took
 * @param lead Black's lead in points, or NaN when it was not analysed
 * @param winrate Black's chance to win, from 0 to 1, or NaN
 * @param best the engine's next move, or -1 when it is unknown
 */
public record Scene(
    int number,
    GoPosition board,
    int point,
    boolean black,
    int taken,
    double lead,
    double winrate,
    int best) {

  /** The main line of the game that starts at {@code root}, one scene for each move. */
  public static List<Scene> of(BoardHistoryNode root, int width, int height) {
    List<Scene> scenes = new ArrayList<>();
    for (BoardHistoryNode node = root; node != null; node = node.next().orElse(null)) {
      BoardData data = node.getData();
      GoPosition board = new GoPosition(width, height);
      for (int i = 0; i < Math.min(data.stones.length, width * height); i++) {
        int point = i % height * width + i / height; // the board counts down its columns
        if (data.stones[i].isBlack()) board.setStone(point, GoPosition.BLACK);
        else if (data.stones[i] != Stone.EMPTY) board.setStone(point, GoPosition.WHITE);
      }
      int[] move = data.lastMove.orElse(null);
      int taken = 0;
      if (!scenes.isEmpty() && move != null) {
        int before = stones(scenes.get(scenes.size() - 1).board());
        taken = Math.max(0, before + 1 - stones(board));
      }
      GameMoves.Outlook outlook = GameMoves.outlook(node);
      scenes.add(
          new Scene(
              scenes.isEmpty() ? 0 : data.moveNumber,
              board,
              scenes.isEmpty() || move == null ? -1 : move[1] * width + move[0],
              data.lastMoveColor.isBlack(),
              taken,
              outlook == null ? Double.NaN : outlook.lead(),
              outlook == null ? Double.NaN : outlook.winrate(),
              Math.max(-1, StudyQuery.point(GameMoves.best(node), width, height))));
    }
    return scenes;
  }

  /** The board with the engine's move on it in place of the one {@code next} played. */
  Scene withBest(Scene next) {
    GoPosition better = board.copy();
    better.play(best, next.black() ? GoPosition.BLACK : GoPosition.WHITE);
    return new Scene(next.number(), better, best, next.black(), 0, lead, winrate, -1);
  }

  private static int stones(GoPosition board) {
    int stones = 0;
    for (int i = 0; i < board.width() * board.height(); i++) {
      if (board.get(i) != GoPosition.EMPTY) stones++;
    }
    return stones;
  }

  boolean isKnown() {
    return !Double.isNaN(lead) && !Double.isNaN(winrate);
  }
}
