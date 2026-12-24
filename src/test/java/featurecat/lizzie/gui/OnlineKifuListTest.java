package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.awt.Color;
import java.awt.Component;
import java.util.Locale;
import java.util.ResourceBundle;
import javax.swing.JTable;
import org.junit.jupiter.api.Test;

class OnlineKifuListTest {
  private static String result(String language, int winner, int point, int rule) {
    ResourceBundle bundle =
        ResourceBundle.getBundle("l10n.DisplayStrings", Locale.forLanguageTag(language));
    return OnlineKifuList.result(
        winner,
        point,
        rule,
        language.startsWith("zh"),
        key -> bundle.getString("FoxKifuDownload." + key));
  }

  @Test
  void resultsReadAsWords() {
    assertEquals("White+Resign", result("en-US", 2, -1, 0));
    assertEquals("Black+Time", result("en-US", 1, -2, 0));
    assertEquals("Black+0.5 points", result("en-US", 1, 50, 0));
    assertEquals("White+7 stones", result("en-US", 2, 700, 1));
    assertEquals("黑胜0.5目", result("zh-CN", 1, 50, 0));
    assertEquals("Other", result("en-US", 0, 0, 0));
  }

  @Test
  void aWinWithoutAMarginIsJustAWin() {
    assertEquals("White wins", result("en-US", 2, 0, 1));
    assertEquals("Black wins", result("en-US", 1, -3, -1));
    assertEquals("白胜", result("zh-CN", 2, 0, 1));
  }

  @Test
  void onlyTheResultIsColoured() {
    JTable table =
        new JTable(
            new Object[][] {
              {"1", "t", "a", "9d", "b", "9d", "B+R", "80", "", "true", "id"},
              {"2", "t", "a", "9d", "b", "9d", "W+R", "80", "", "false", "id"}
            },
            "0 1 2 3 4 5 6 7 8 9 10".split(" "));
    OnlineKifuList.RowRenderer renderer = new OnlineKifuList.RowRenderer();
    assertEquals(OnlineKifuList.RowRenderer.WON, colour(renderer, table, 0, 6));
    assertEquals(OnlineKifuList.RowRenderer.NOT_WON, colour(renderer, table, 1, 6));
    assertEquals(table.getForeground(), colour(renderer, table, 0, 2));
    assertNotEquals(Color.RED, colour(renderer, table, 0, 0));
  }

  private static Color colour(
      OnlineKifuList.RowRenderer renderer, JTable table, int row, int column) {
    Component cell =
        renderer.getTableCellRendererComponent(
            table, table.getValueAt(row, column), false, false, row, column);
    return cell.getForeground();
  }
}
