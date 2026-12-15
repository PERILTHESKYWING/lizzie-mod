package featurecat.lizzie.tsumego;

/**
 * Writes a problem found by {@link TrapHunt} as SGF, the way problem books show it: Black to play
 * (colours are swapped when White was to play) in the top-right corner, the main line as the first
 * variation, then each tempting wrong move (the network's instinct first) with the engine's
 * refutation.
 *
 * <p>The rest of the board carries the frame the problem was judged with (two empty lines beyond
 * its stones, then each side's area, komi set to balance them), so KataGo analysing the file in
 * Lizzie sees the problem exactly as it was checked.
 */
public final class HuntedSgf {
  static final int SIZE = TrapHunt.SIZE;

  private HuntedSgf() {}

  /**
   * @param task the comment at the root, for example "Black to kill"
   * @param note a second line for the root comment (the difficulty estimate), empty for none
   * @param correct the comment at the end of the main line
   * @param wrong the comment on the wrong first move
   */
  public static String write(
      TrapHunt.Found f,
      String task,
      String note,
      String correct,
      String wrong,
      String application) {
    boolean swap = f.toPlay == TsumegoPosition.WHITE;
    TsumegoFrame.Framed framed = TrapHunt.problem(f.stones, f.attacker).framed();
    double komi = swap ? -framed.komi : framed.komi;
    StringBuilder sb = new StringBuilder();
    sb.append("(;GM[1]FF[4]CA[UTF-8]");
    sb.append("AP[").append(escape(application)).append(']');
    sb.append("SZ[").append(SIZE).append("]KM[").append(komi(komi)).append("]PL[B]");
    sb.append("C[").append(escape(note.isEmpty() ? task : task + "\n" + note)).append(']');
    for (byte colour : new byte[] {TsumegoPosition.BLACK, TsumegoPosition.WHITE}) {
      byte shown = swap ? (byte) (3 - colour) : colour;
      boolean any = false;
      for (int p = 0; p < framed.stones.length; p++) {
        if (framed.stones[p] == colour) {
          if (!any) {
            sb.append(shown == TsumegoPosition.BLACK ? "AB" : "AW");
            any = true;
          }
          sb.append('[').append(point(p)).append(']');
        }
      }
    }
    sb.append('\n');
    appendLine(sb, f.mainLine, correct, false);
    for (int[] line : f.wrongLines) {
      appendLine(sb, line, wrong, true);
    }
    sb.append(")\n");
    return sb.toString();
  }

  /** Black first; the comment goes on the first move when wrong, else on the last. */
  private static void appendLine(StringBuilder sb, int[] moves, String comment, boolean first) {
    sb.append('(');
    for (int i = 0; i < moves.length; i++) {
      sb.append(';').append(i % 2 == 0 ? 'B' : 'W').append('[');
      if (moves[i] >= 0) {
        sb.append(point(moves[i]));
      }
      sb.append(']');
      if (first ? i == 0 : i == moves.length - 1) {
        sb.append("C[").append(escape(comment)).append(']');
      }
    }
    sb.append(")\n");
  }

  static String komi(double komi) {
    return komi == Math.rint(komi) ? String.valueOf((long) komi) : String.valueOf(komi);
  }

  /** The SGF point of a top-left board index, mirrored into the top-right corner. */
  static String point(int p) {
    int x = SIZE - 1 - p % SIZE;
    int y = p / SIZE;
    return new String(new char[] {(char) ('a' + x), (char) ('a' + y)});
  }

  static String escape(String text) {
    return text.replace("\\", "\\\\").replace("]", "\\]");
  }
}
