package featurecat.lizzie.tsumego;

import java.util.List;

/**
 * Writes a {@link CreatedProblem} as SGF: the stones as setup, Black to play, the main line as the
 * first variation and each tempting wrong move with White's refutation as the others. Headless; the
 * caller supplies the words.
 */
public final class TsumegoSgf {
  /** The comments written into the file, in the user's language. */
  public interface Wording {
    /** The task, at the root: for example "Black to kill". */
    String task(CreatedProblem problem);

    /** At the end of the main line: for example "Correct: White is dead". */
    String correct(CreatedProblem problem);

    /** At the first move of a wrong line: for example "Wrong: White lives". */
    String wrong(CreatedProblem problem, CreatedProblem.Variation variation);
  }

  private TsumegoSgf() {}

  public static String write(CreatedProblem problem, Wording wording, String application) {
    StringBuilder sb = new StringBuilder();
    sb.append("(;GM[1]FF[4]CA[UTF-8]");
    sb.append("AP[").append(escape(application)).append(']');
    sb.append("SZ[").append(problem.size()).append(']');
    sb.append("KM[0]PL[B]");
    sb.append("C[").append(escape(wording.task(problem))).append(']');
    appendSetup(sb, problem, TsumegoPosition.BLACK, "AB");
    appendSetup(sb, problem, TsumegoPosition.WHITE, "AW");
    sb.append('\n');
    appendLine(sb, problem.solution().moves(), wording.correct(problem), false);
    for (CreatedProblem.Variation v : problem.wrongMoves()) {
      appendLine(sb, v.moves(), wording.wrong(problem, v), true);
    }
    sb.append(")\n");
    return sb.toString();
  }

  private static void appendSetup(
      StringBuilder sb, CreatedProblem problem, byte colour, String key) {
    boolean any = false;
    for (int y = 0; y < problem.size(); y++) {
      for (int x = 0; x < problem.size(); x++) {
        if (problem.stoneAt(x, y) == colour) {
          if (!any) {
            sb.append(key);
            any = true;
          }
          sb.append('[').append(point(x, y)).append(']');
        }
      }
    }
  }

  /** A variation: Black first; the comment goes on the first move when wrong, else the last. */
  private static void appendLine(
      StringBuilder sb, List<int[]> moves, String comment, boolean commentFirst) {
    sb.append('(');
    for (int i = 0; i < moves.size(); i++) {
      int[] m = moves.get(i);
      sb.append(';').append(i % 2 == 0 ? 'B' : 'W').append('[').append(point(m[0], m[1]));
      sb.append(']');
      if (commentFirst ? i == 0 : i == moves.size() - 1) {
        sb.append("C[").append(escape(comment)).append(']');
      }
    }
    sb.append(")\n");
  }

  static String point(int x, int y) {
    return new String(new char[] {(char) ('a' + x), (char) ('a' + y)});
  }

  static String escape(String text) {
    return text.replace("\\", "\\\\").replace("]", "\\]");
  }
}
