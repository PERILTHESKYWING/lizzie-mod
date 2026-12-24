package featurecat.lizzie.explorer;

import java.util.Arrays;
import java.util.List;

/**
 * The main line of a stored game: who played, and every move, ready to be replayed to any point.
 *
 * @param id what names the game in the drills' answers, such as a library id
 * @param start the stones on the board before the first move, with the side to move
 * @param moves the points played, {@link GoPosition#PASS} for a pass
 * @param black who played each move
 */
public record PlayedGame(
    String id, GameMetadata info, GoPosition start, int[] moves, boolean[] black) {
  public PlayedGame {
    if (moves.length != black.length) throw new IllegalArgumentException("moves and colours");
  }

  /** Reads the main line of a record; null when it is no game this can replay. */
  public static PlayedGame read(String id, GameMetadata info, String record) {
    try {
      List<SgfReader.Node> roots = SgfReader.parse(record);
      if (roots.isEmpty()) return null;
      SgfReader.Node root = roots.get(0);
      int[] size = SgfGameIndexer.parseSize(root.first("SZ"));
      GoPosition start = new GoPosition(size[0], size[1]);
      int[] moves = new int[1024];
      boolean[] black = new boolean[moves.length];
      int count = 0;
      for (SgfReader.Node node = root; node != null && count < moves.length; ) {
        boolean plays = node.has("B") || node.has("W");
        if (count == 0) SgfGameIndexer.applySetupForReplay(node, start);
        else if (node.has("AB") || node.has("AW") || node.has("AE")) break;
        if (plays) {
          black[count] = node.has("B");
          moves[count] =
              SgfGameIndexer.parseMove(
                  node.first(black[count] ? "B" : "W"), start.width(), start.height());
          count++;
        }
        node = node.children().isEmpty() ? null : node.children().get(0);
      }
      return count == 0
          ? null
          : new PlayedGame(
              id, info, start, Arrays.copyOf(moves, count), Arrays.copyOf(black, count));
    } catch (RuntimeException e) {
      return null;
    }
  }

  public int length() {
    return moves.length;
  }

  /** The board after the first {@code count} moves, with the side that played next to move. */
  public GoPosition after(int count) {
    GoPosition position = start.copy();
    for (int i = 0; i < count; i++) position.play(moves[i], colour(i));
    if (count < moves.length) position.setBlackToMove(black[count]);
    return position;
  }

  public byte colour(int move) {
    return black[move] ? GoPosition.BLACK : GoPosition.WHITE;
  }

  /** The komi to count with: the record's, or the usual one when it says none. */
  public double komi(double usual) {
    double komi = info.komi();
    return Double.isNaN(komi) || Math.abs(komi) > 100 ? usual : komi;
  }
}
