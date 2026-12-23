package featurecat.lizzie.gui;

import java.util.Locale;
import java.util.function.ToIntFunction;
import javax.swing.JLabel;

/** Text of the candidate tables' winrate and score cells for the move actually played. */
final class CandidateTableText {
  private CandidateTableText() {}

  /**
   * "99.2 ↓0.1": the value, then how far the played move is from the best one. The arrow carries
   * the sign, so the cell no longer reads "↓-0.1(99.2)" and is cut to "↓-0.1(99..." in narrow
   * columns. A difference that rounds to 0.0 is left out.
   */
  static String valueWithDifference(double value, double difference) {
    String shown = String.format(Locale.ENGLISH, "%.1f", value);
    String gap = String.format(Locale.ENGLISH, "%.1f", Math.abs(difference));
    return "0.0".equals(gap) ? shown : shown + " " + (difference > 0 ? "↑" : "↓") + gap;
  }

  /**
   * The cell as it is, or in a column too narrow for the difference just its value, never "54…".
   */
  static String fitting(String cell, ToIntFunction<String> width, int available) {
    if (cell == null || width.applyAsInt(cell) <= available) return cell;
    int gap = Math.max(cell.indexOf(" ↓"), cell.indexOf(" ↑"));
    return gap > 0 ? cell.substring(0, gap) : cell;
  }

  /**
   * The first column's "3 G15", or in a column too narrow for it "3 G15" or just "G15": the rows
   * are in rank order anyway, but "3 G…" does not say which move it is about.
   */
  static String fittingMove(String rank, String move, ToIntFunction<String> width, int available) {
    String whole = CandidateTableStyle.rankWithMove(rank, move);
    if (width.applyAsInt(whole) <= available || !whole.contains("  ")) return whole;
    String tight = whole.replace("  ", " ");
    return width.applyAsInt(tight) <= available ? tight : move.trim();
  }

  /** {@link #fittingMove} for a table cell drawn by {@code label}. */
  static void fitMove(JLabel label, String move) {
    ToIntFunction<String> width = label.getFontMetrics(label.getFont())::stringWidth;
    label.setText(fittingMove(label.getText(), move, width, label.getWidth() - 4));
  }

  /** {@link #fitting} for a table cell drawn by {@code label}. */
  static void fit(JLabel label) {
    ToIntFunction<String> width = label.getFontMetrics(label.getFont())::stringWidth;
    label.setText(fitting(label.getText(), width, label.getWidth() - 4));
  }

  /**
   * The difference written by {@link #valueWithDifference}: negative after "↓", positive after "↑",
   * 0 without an arrow. The tables colour the played move's row by it.
   */
  static double differenceIn(String cell) {
    if (cell == null) return 0;
    int down = cell.indexOf('↓');
    int up = cell.indexOf('↑');
    int arrow = Math.max(down, up);
    if (arrow < 0) return 0;
    try {
      double gap = Double.parseDouble(cell.substring(arrow + 1).trim());
      return arrow == down ? -gap : gap;
    } catch (NumberFormatException e) {
      return 0;
    }
  }
}
