package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.Config;
import java.lang.reflect.Field;
import java.util.Locale;
import java.util.ResourceBundle;
import javax.swing.JCheckBoxMenuItem;
import javax.swing.JMenu;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;
import sun.misc.Unsafe;

class VisualEffectsMenuItemsTest {
  @Test
  void eachSwitchTogglesSavesAndRefreshes() throws Exception {
    Config config = allocate(Config.class);
    config.uiConfig = new JSONObject();
    config.showCandidateGlow = true;
    config.showMistakeDots = true;
    config.smoothAnimations = true;
    JMenu suggestions = new JMenu();
    JMenu graph = new JMenu();
    int[] refreshes = {0};
    ResourceBundle bundle = ResourceBundle.getBundle("l10n.DisplayStrings", Locale.ENGLISH);

    VisualEffectsMenuItems.addTo(suggestions, graph, config, bundle, () -> refreshes[0]++);

    assertEquals(1, suggestions.getItemCount());
    assertEquals(2, graph.getItemCount());
    JCheckBoxMenuItem glow = (JCheckBoxMenuItem) suggestions.getItem(0);
    JCheckBoxMenuItem dots = (JCheckBoxMenuItem) graph.getItem(0);
    JCheckBoxMenuItem motion = (JCheckBoxMenuItem) graph.getItem(1);
    assertEquals(bundle.getString("Menu.showCandidateGlow"), glow.getText());
    assertTrue(glow.getState() && dots.getState() && motion.getState());

    glow.doClick();
    dots.doClick();
    motion.doClick();

    assertFalse(config.showCandidateGlow);
    assertFalse(config.showMistakeDots);
    assertFalse(config.smoothAnimations);
    assertFalse(config.uiConfig.getBoolean("show-candidate-glow"));
    assertFalse(config.uiConfig.getBoolean("show-mistake-dots"));
    assertFalse(config.uiConfig.getBoolean("smooth-animations"));
    assertFalse(glow.getState());
    assertEquals(3, refreshes[0]);
  }

  private static <T> T allocate(Class<T> type) throws Exception {
    Field field = Unsafe.class.getDeclaredField("theUnsafe");
    field.setAccessible(true);
    return type.cast(((Unsafe) field.get(null)).allocateInstance(type));
  }
}
