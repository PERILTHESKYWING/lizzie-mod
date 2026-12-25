package featurecat.lizzie.phoneapp;

import featurecat.lizzie.tsumego.TsumegoOutcome;
import featurecat.lizzie.tsumego.TsumegoPosition;
import featurecat.lizzie.tsumego.TsumegoProblems;
import featurecat.lizzie.tsumego.TsumegoReport;
import featurecat.lizzie.tsumego.TsumegoSolution;
import featurecat.lizzie.tsumego.TsumegoSolver;
import java.text.MessageFormat;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;
import org.teavm.jso.JSBody;
import org.teavm.jso.JSExport;

/**
 * The exact life-and-death solver. It thinks for seconds without a break, so it is a program of its
 * own that runs in a worker, away from the page; the page stops it by ending the worker.
 */
public final class Tsumego {
  /** How long one solve may run before it says that it has no proof. */
  private static final double LIMIT_MILLIS = 30_000;

  /** A table of 2 << 18 positions, about 12 MB. */
  private static final int TABLE_LOG2 = 18;

  private Tsumego() {}

  /**
   * Solves the problem on a board.
   *
   * @param stones the board row by row: b, w or a dot
   * @return JSON: refusal, or headline, details and line (points, -1 for a pass)
   */
  @JSExport
  public static String solve(int width, int height, String stones, boolean black) {
    byte[] columns = new byte[width * height];
    for (int i = 0; i < stones.length(); i++) {
      char c = stones.charAt(i);
      columns[i % width * height + i / width] =
          c == 'b'
              ? TsumegoPosition.BLACK
              : c == 'w' ? TsumegoPosition.WHITE : TsumegoPosition.EMPTY;
    }
    TsumegoPosition position =
        TsumegoProblems.fromColumns(width, height, columns, TsumegoPosition.EMPTY);
    JSONObject out = new JSONObject();
    if (position == null) {
      return out.put("refusal", text("TsumegoSolve.noStones")).toString();
    }
    int empty = TsumegoProblems.emptyPoints(position);
    if (empty > TsumegoProblems.MAX_EMPTY) {
      return out.put("refusal", MessageFormat.format(text("TsumegoSolve.tooOpen"), empty))
          .toString();
    }
    byte toMove = black ? TsumegoPosition.BLACK : TsumegoPosition.WHITE;
    double start = now();
    TsumegoSolver solver = new TsumegoSolver(Long.MAX_VALUE, TABLE_LOG2);
    solver.setCancelled(() -> now() - start > LIMIT_MILLIS);
    TsumegoSolution solution = solver.solve(position, toMove);
    TsumegoReport report = new TsumegoReport(Tsumego::text);
    out.put("headline", report.headline(solution, toMove == position.attacker(), name(toMove)));
    out.put("details", new JSONArray(details(solution, height)));
    JSONArray line = new JSONArray();
    for (int[] move : solution.mainLine()) {
      if (move != null && move.length > 2 && move[2] == 1) {
        // a ko threat elsewhere and its answer
        line.put(-1).put(-1);
      }
      line.put(move == null ? -1 : move[1] * width + move[0]);
    }
    return out.put("line", line).toString();
  }

  /**
   * What the solver found, in fewer and plainer words than in the desktop's dialog, which writes
   * out the main line too: here a button puts it on the board.
   */
  private static List<String> details(TsumegoSolution solution, int height) {
    TsumegoOutcome best = solution.best();
    if (!best.complete()) return List.of(text("TsumegoSolve.unproven"));
    List<String> lines = new ArrayList<>();
    if (best.kind() == TsumegoOutcome.Kind.KO) lines.add(ko(best.killThreats()));
    if (best.kind() == TsumegoOutcome.Kind.KO_FOR_SEKI) lines.add(ko(best.sekiThreats()));
    List<String> works = new ArrayList<>();
    for (int[] move : solution.correctMoves()) {
      works.add(TsumegoReport.coordinate(move[0], move[1], height));
    }
    lines.add(
        works.isEmpty()
            ? text("TsumegoSolve.noCorrect")
            : works.size() == 1
                ? "Only " + works.get(0) + " works."
                : works.size() + " first moves work: " + String.join(", ", works) + ".");
    if (!solution.unsettledMoves().isEmpty()) {
      lines.add(
          MessageFormat.format(text("TsumegoSolve.unsettled"), solution.unsettledMoves().size()));
    }
    return lines;
  }

  /**
   * @param threats how many more ko threats than the defender the attacker needs; below 0, how many
   *     more the defender needs
   */
  private static String ko(int threats) {
    if (threats == 0) return text("TsumegoSolve.ko.even");
    int count = Math.abs(threats);
    // the solver counts no further
    boolean more = threats > TsumegoOutcome.RANGE || -threats >= TsumegoOutcome.RANGE;
    return "The "
        + (threats > 0 ? "attacker" : "defender")
        + " needs "
        + count
        + (more ? " or more" : "")
        + " ko "
        + (count == 1 ? "threat" : "threats")
        + " more than the "
        + (threats > 0 ? "defender" : "attacker")
        + ".";
  }

  private static String name(byte colour) {
    return text(colour == TsumegoPosition.BLACK ? "TsumegoSolve.black" : "TsumegoSolve.white");
  }

  @JSBody(params = "key", script = "return globalThis.lizzieWords[key] || key;")
  private static native String text(String key);

  @JSBody(script = "return performance.now();")
  private static native double now();
}
