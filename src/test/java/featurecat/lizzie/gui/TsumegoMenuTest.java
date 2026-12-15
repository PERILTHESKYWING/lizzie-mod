package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.search.FunctionCatalog;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.ResourceBundle;
import javax.swing.JMenuItem;
import org.junit.jupiter.api.Test;

class TsumegoMenuTest {
  private final ResourceBundle bundle =
      ResourceBundle.getBundle("l10n.DisplayStrings", Locale.ROOT);

  @Test
  void itemsSolveCreateHuntAndCaptureInThatOrder() {
    List<String> calls = new ArrayList<>();
    TsumegoMenu.Actions actions =
        new TsumegoMenu.Actions() {
          @Override
          public void solve() {
            calls.add("solve");
          }

          @Override
          public void create() {
            calls.add("create");
          }

          @Override
          public void hunt() {
            calls.add("hunt");
          }

          @Override
          public void capture() {
            calls.add("capture");
          }
        };
    JMenuItem[] items = TsumegoMenu.items(bundle, actions);
    assertEquals(4, items.length);
    assertEquals(bundle.getString("TsumegoSolve.button") + " (Shift+E)", items[0].getText());
    assertEquals(bundle.getString("TsumegoCreate.button"), items[1].getText());
    assertEquals(bundle.getString("TsumegoHunt.button"), items[2].getText());
    assertEquals(bundle.getString("Menu.captureTsumeGo"), items[3].getText());
    for (JMenuItem item : items) {
      item.doClick(0);
    }
    assertEquals(List.of("solve", "create", "hunt", "capture"), calls);
  }

  @Test
  void functionSearchFindsEveryItemUnderTheTsumegoMenu() {
    JMenuItem[] items = TsumegoMenu.items(bundle, null);
    for (JMenuItem item : items) {
      String id = (String) item.getClientProperty(AutoAnalyzeMenu.ACTION_PROPERTY);
      FunctionCatalog.Entry entry = FunctionCatalog.entry(id);
      assertEquals("Menu.tsumeGoBtn", entry.pathKeys().get(0), id);
      assertTrue(bundle.containsKey("FunctionSearch.description." + id), id);
    }
  }
}
