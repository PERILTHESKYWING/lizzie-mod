package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.AppLocale;
import featurecat.lizzie.Config;
import featurecat.lizzie.ConfigTestHelper;
import featurecat.lizzie.Lizzie;
import java.nio.file.Path;
import java.util.ResourceBundle;
import javax.swing.SwingUtilities;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** A limit the user switched off is still off after a restart. */
class BottomToolbarRememberedLimitsTest {
  @TempDir Path workDirectory;

  @Test
  void limitsThatWereSwitchedOffStayOff() throws Exception {
    Config config = Lizzie.config;
    ResourceBundle strings = Lizzie.resourceBundle;
    try {
      Lizzie.config = ConfigTestHelper.createForTests(workDirectory);
      Lizzie.resourceBundle = AppLocale.ENGLISH.loadBundle();
      SwingUtilities.invokeAndWait(
          () -> {
            Lizzie.config.persistedUi = new JSONObject().put("toolbar-parameter", saved(-1));
            BottomToolbar toolbar = new BottomToolbar();
            assertFalse(toolbar.chkAnaTime.isSelected());
            assertEquals("", toolbar.txtAnaTime.getText());
            assertTrue(toolbar.chkAnaPlayouts.isSelected());
            assertEquals("500", toolbar.txtAnaPlayouts.getText());
            assertFalse(toolbar.chkAutoPlayTime.isSelected());
            assertFalse(toolbar.chkenginePkTime.isSelected(), "engine game: no time limit");
            assertFalse(toolbar.txtenginePkTime.isEnabled());

            Lizzie.config.persistedUi = new JSONObject().put("toolbar-parameter", saved(1));
            toolbar = new BottomToolbar();
            assertTrue(toolbar.chkAnaTime.isSelected());
            assertTrue(toolbar.chkAutoPlayTime.isSelected());
            assertTrue(toolbar.chkenginePkTime.isSelected());
            assertTrue(toolbar.txtenginePkTime.isEnabled());
          });
    } finally {
      Lizzie.config = config;
      Lizzie.resourceBundle = strings;
    }
  }

  /** What Config writes on exit, with the time limits {@code time} and 500 visits a move. */
  private static JSONArray saved(int time) {
    JSONArray saved = new JSONArray();
    for (int i = 0; i < 51; i++) {
      boolean flag = i == 30 || i == 31 || i == 35 || i == 37 || i == 44 || i >= 47;
      saved.put(flag ? (Object) Boolean.TRUE : (Object) Integer.valueOf(-1));
    }
    saved.put(5, 1).put(6, 500);
    return saved.put(2, time).put(3, time).put(11, time).put(27, time);
  }
}
