package featurecat.lizzie.ghost;

import featurecat.lizzie.explorer.GoPosition;
import featurecat.lizzie.opponent.MoveOption;
import featurecat.lizzie.opponent.OpponentBoard;
import featurecat.lizzie.opponent.OpponentStyle;
import featurecat.lizzie.opponent.Turn;
import featurecat.lizzie.rules.Stone;
import java.util.Arrays;
import java.util.List;

/** The AI Coach's opponent that plays like one player: their openings, corners and shapes. */
public final class GhostStyle implements OpponentStyle {
  public static final String ID = "ghost";

  private final Ghost ghost;

  public GhostStyle(Ghost ghost) {
    this.ghost = ghost;
  }

  public Ghost ghost() {
    return ghost;
  }

  @Override
  public String id() {
    return ID;
  }

  @Override
  public double[] appeal(Turn turn) {
    List<MoveOption> options = turn.options();
    double[] appeal = new double[options.size()];
    Arrays.fill(appeal, 1);
    GoPosition board = position(turn.board());
    int[] points = new int[options.size()];
    double[] usual = new double[options.size()];
    for (int i = 0; i < points.length; i++) {
      int[] at = turn.board().point(options.get(i).move());
      if (at == null) return appeal;
      points[i] = at[1] * board.width() + at[0];
      usual[i] = options.get(i).share();
    }
    double[] odds = ghost.habits().odds(board, turn.board().blackToPlay(), points, usual);
    for (int i = 0; i < appeal.length; i++) if (usual[i] > 0) appeal[i] = odds[i] / usual[i];
    return appeal;
  }

  private static GoPosition position(OpponentBoard board) {
    GoPosition position = new GoPosition(board.width(), board.height());
    for (int y = 0; y < board.height(); y++) {
      for (int x = 0; x < board.width(); x++) {
        Stone stone = board.stone(x, y);
        if (stone != Stone.BLACK && stone != Stone.WHITE) continue;
        byte colour = stone == Stone.BLACK ? GoPosition.BLACK : GoPosition.WHITE;
        position.setStone(y * board.width() + x, colour);
      }
    }
    return position;
  }
}
