package featurecat.lizzie.ghost;

import featurecat.lizzie.explorer.GoPosition;
import featurecat.lizzie.opponent.MoveOption;
import featurecat.lizzie.opponent.OpponentBoard;
import featurecat.lizzie.opponent.OpponentStyle;
import featurecat.lizzie.opponent.Turn;
import featurecat.lizzie.rules.Stone;
import featurecat.lizzie.training.OwnStrength;
import featurecat.lizzie.training.PlayStrength;
import java.util.Arrays;
import java.util.List;

/** The AI Coach's opponent that plays like one player: their openings, at their strength. */
public final class GhostStyle implements OpponentStyle, OwnStrength {
  public static final String ID = "ghost";

  private final Ghost ghost;
  private final Ghost like;
  private final int above;
  private final PlayStrength strength;
  private final boolean openings;
  private final int forgotten;

  /** As strong as the player, with their openings. */
  public GhostStyle(Ghost ghost) {
    this(ghost, ghost, 0, true);
  }

  /**
   * @param like the ghost of the player whose strength it has
   * @param above so many ranks stronger than that
   * @param openings whether it plays what its own player played in the same position
   */
  public GhostStyle(Ghost ghost, Ghost like, int above, boolean openings) {
    this(ghost, like, above, like.strength(above), openings, GoPosition.PASS);
  }

  private GhostStyle(
      Ghost ghost, Ghost like, int above, PlayStrength strength, boolean openings, int forgotten) {
    this.ghost = ghost;
    this.like = like;
    this.above = above;
    this.strength = strength;
    this.openings = openings;
    this.forgotten = forgotten;
  }

  /**
   * For one position of a game the ghost learnt from, as if it had not.
   *
   * @param played what the player did there
   */
  GhostStyle forgetting(int played) {
    return new GhostStyle(ghost, like, above, strength, openings, played);
  }

  /** For a game that began with this strength, whatever was found out since. */
  public GhostStyle keeping(PlayStrength strength) {
    return new GhostStyle(ghost, like, above, strength, openings, forgotten);
  }

  /** The ghost of the player whose strength it has. */
  public Ghost like() {
    return like;
  }

  /** So many ranks stronger than that player. */
  public int above() {
    return above;
  }

  /** Whether it plays what its player played in the same position. */
  public boolean playsOpenings() {
    return openings;
  }

  public Ghost ghost() {
    return ghost;
  }

  @Override
  public PlayStrength strength() {
    return strength;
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
    if (!openings) return appeal;
    GoPosition board = position(turn.board());
    int[] points = new int[options.size()];
    double[] usual = new double[options.size()];
    for (int i = 0; i < points.length; i++) {
      int[] at = turn.board().point(options.get(i).move());
      if (at == null) return appeal;
      points[i] = at[1] * board.width() + at[0];
      usual[i] = options.get(i).share();
    }
    double[] odds =
        ghost.habits().odds(board, turn.board().blackToPlay(), points, usual, forgotten);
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
