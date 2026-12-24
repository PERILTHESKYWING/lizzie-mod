package featurecat.lizzie.gui;

import java.awt.Color;
import java.awt.Component;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;
import java.util.function.Function;
import javax.swing.JTable;
import javax.swing.table.DefaultTableCellRenderer;

/** What the Fox and the Tencent game lists share: the result's text and how a row is coloured. */
final class OnlineKifuList {
  private OnlineKifuList() {}

  /**
   * "White+Resign", "Black+0.5 points", "White wins".
   *
   * @param winner 1 Black, 2 White, anything else no result
   * @param point hundredths of a point, or -1 resignation, -2 time, other negatives and 0 no margin
   * @param rule 1 counts in stones, 0 in points
   * @param text the list's own strings ("black", "winByRes", ...)
   */
  static String result(
      int winner, int point, int rule, boolean chinese, Function<String, String> text) {
    if (winner != 1 && winner != 2) return text.apply("other");
    String side = text.apply(winner == 1 ? "black" : "white");
    if (point == -1) return side + text.apply("winByRes");
    if (point == -2) return side + text.apply("winByTime");
    if (point <= 0) return side + text.apply("win");
    String margin =
        new DecimalFormat("0.##", DecimalFormatSymbols.getInstance(Locale.ROOT))
            .format(point / 100.0);
    String unit = rule == 1 ? text.apply("stones") : rule == 0 ? text.apply("points") : "";
    return side + (chinese ? text.apply("win") : "+") + margin + unit;
  }

  /** Plain rows; only the result says by its colour that the player searched for won. */
  static final class RowRenderer extends DefaultTableCellRenderer {
    static final Color WON = new Color(15, 118, 110);
    static final Color NOT_WON = new Color(120, 120, 120);
    private static final int RESULT = 6;
    private static final int WON_COLUMN = 9;

    @Override
    public Component getTableCellRendererComponent(
        JTable table, Object value, boolean isSelected, boolean hasFocus, int row, int column) {
      setForeground(null); // or the last colour set here stays for every cell after it
      super.getTableCellRendererComponent(table, value, isSelected, false, row, column);
      setHorizontalAlignment(CENTER);
      if (isSelected || table.convertColumnIndexToModel(column) != RESULT) return this;
      setForeground("true".equals(table.getValueAt(row, WON_COLUMN).toString()) ? WON : NOT_WON);
      return this;
    }
  }
}
