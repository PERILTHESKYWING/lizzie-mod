package featurecat.lizzie.tsumego;

import java.text.MessageFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

/** Words for a {@link TsumegoSolution}, from localized patterns looked up by key. */
public final class TsumegoReport {
  private static final String LETTERS = "ABCDEFGHJKLMNOPQRSTUVWXYZ";
  private final Function<String, String> text;

  /**
   * @param text returns the pattern for a key such as {@code TsumegoSolve.result.ko}
   */
  public TsumegoReport(Function<String, String> text) {
    this.text = text;
  }

  private String format(String key, Object... args) {
    return args.length == 0 ? text.apply(key) : MessageFormat.format(text.apply(key), args);
  }

  /** The result in a few words, as seen by the side to move ({@code moverName}). */
  public String headline(TsumegoSolution solution, boolean attackerToMove, String moverName) {
    switch (solution.best().kind()) {
      case CLEAN_KILL:
        return attackerToMove
            ? format("TsumegoSolve.result.cleanKill")
            : format("TsumegoSolve.result.dies", moverName);
      case CLEAN_LIFE:
        return attackerToMove
            ? format("TsumegoSolve.result.cannotKill", moverName)
            : format("TsumegoSolve.result.cleanLife");
      case KO:
        return format("TsumegoSolve.result.ko");
      case SEKI:
        return format("TsumegoSolve.result.seki");
      case KO_FOR_SEKI:
        return format("TsumegoSolve.result.koForSeki");
      default:
        return format("TsumegoSolve.result.unknown");
    }
  }

  /** The lines under the headline: ko threats, correct moves, main line, effort. */
  public List<String> details(TsumegoSolution solution, int boardHeight, double seconds) {
    return details(solution, boardHeight, seconds, false);
  }

  /**
   * The lines under the headline; an unproven result says whether the user stopped it or the time
   * ran out.
   */
  public List<String> details(
      TsumegoSolution solution, int boardHeight, double seconds, boolean stoppedByUser) {
    List<String> lines = new ArrayList<>();
    TsumegoOutcome best = solution.best();
    if (!best.complete()) {
      lines.add(format(stoppedByUser ? "TsumegoSolve.stopped" : "TsumegoSolve.unproven"));
    }
    TsumegoOutcome.Kind kind = best.kind();
    if (kind == TsumegoOutcome.Kind.KO) {
      lines.add(koLine(best.killThreats()));
    } else if (kind == TsumegoOutcome.Kind.KO_FOR_SEKI) {
      lines.add(koLine(best.sekiThreats()));
    }
    if (best.complete()) {
      List<int[]> correct = solution.correctMoves();
      if (correct.isEmpty()) {
        lines.add(format("TsumegoSolve.noCorrect"));
      } else {
        lines.add(format("TsumegoSolve.correct", points(correct, boardHeight)));
        lines.add(
            correct.size() == 1
                ? format("TsumegoSolve.unique")
                : format("TsumegoSolve.notUnique", correct.size()));
      }
      if (!solution.unsettledMoves().isEmpty()) {
        lines.add(format("TsumegoSolve.unsettled", solution.unsettledMoves().size()));
      }
      if (!solution.mainLine().isEmpty()) {
        lines.add(format("TsumegoSolve.mainLine", line(solution.mainLine(), boardHeight)));
        if (solution.mainLine().stream().anyMatch(m -> m != null && m.length > 2 && m[2] == 1)) {
          lines.add(format("TsumegoSolve.threatNote"));
        }
      }
    }
    lines.add(
        format(
            "TsumegoSolve.stats",
            String.format("%,d", solution.nodes()),
            String.format("%.1f", seconds)));
    return lines;
  }

  private String koLine(int threats) {
    if (threats == 0) {
      return format("TsumegoSolve.ko.even");
    }
    if (threats > 0) {
      // RANGE + 1 stands for "more than RANGE".
      String n = threats > TsumegoOutcome.RANGE ? threats + "+" : String.valueOf(threats);
      return format("TsumegoSolve.ko.attackerNeeds", n);
    }
    // -RANGE stands for "RANGE or more".
    String n = -threats >= TsumegoOutcome.RANGE ? -threats + "+" : String.valueOf(-threats);
    return format("TsumegoSolve.ko.defenderNeeds", n);
  }

  /** Board coordinate as Lizzie writes it: letters without I, rows counted from the bottom. */
  public static String coordinate(int x, int y, int boardHeight) {
    String row = String.valueOf(boardHeight - y);
    // Past Z Lizzie numbers the columns too.
    return x < LETTERS.length() ? LETTERS.charAt(x) + row : (x + 1) + "-" + row;
  }

  private static String points(List<int[]> moves, int boardHeight) {
    StringBuilder b = new StringBuilder();
    for (int[] m : moves) {
      if (b.length() > 0) {
        b.append(", ");
      }
      b.append(coordinate(m[0], m[1], boardHeight));
    }
    return b.toString();
  }

  private String line(List<int[]> moves, int boardHeight) {
    StringBuilder b = new StringBuilder();
    for (int[] m : moves) {
      if (b.length() > 0) {
        b.append(' ');
      }
      if (m == null) {
        b.append(format("TsumegoSolve.pass"));
      } else {
        b.append(coordinate(m[0], m[1], boardHeight));
        if (m.length > 2 && m[2] == 1) {
          b.append('*');
        }
      }
    }
    return b.toString();
  }
}
