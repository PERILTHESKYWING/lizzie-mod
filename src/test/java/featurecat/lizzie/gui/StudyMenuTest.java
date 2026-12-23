package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.search.FunctionCatalog;
import java.util.Locale;
import java.util.ResourceBundle;
import javax.swing.JMenuItem;
import org.junit.jupiter.api.Test;

class StudyMenuTest {
  private final ResourceBundle bundle =
      ResourceBundle.getBundle("l10n.DisplayStrings", Locale.ROOT);

  @Test
  void everyItemHasWordsAndIsFoundByFunctionSearch() {
    for (JMenuItem item : StudyMenu.items(bundle, () -> null)) {
      String id = (String) item.getClientProperty(AutoAnalyzeMenu.ACTION_PROPERTY);
      FunctionCatalog.Entry entry = FunctionCatalog.entry(id);
      assertNotNull(entry, id);
      assertEquals("Study.menu", entry.pathKeys().get(0));
      assertTrue(item.getText().startsWith(bundle.getString(entry.titleKey())), id);
      assertTrue(bundle.containsKey("FunctionSearch.description." + id), id);
      assertTrue(bundle.containsKey("FunctionSearch.aliases." + id), id);
    }
  }
}
