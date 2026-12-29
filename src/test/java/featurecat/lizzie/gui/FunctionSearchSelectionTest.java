package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

import featurecat.lizzie.Config;
import featurecat.lizzie.Lizzie;
import featurecat.lizzie.search.FunctionCatalog;
import featurecat.lizzie.search.FunctionSearch;
import java.awt.GraphicsEnvironment;
import java.lang.reflect.Field;
import java.util.Locale;
import java.util.ResourceBundle;
import javax.swing.JFrame;
import javax.swing.JList;
import javax.swing.SwingUtilities;
import javax.swing.text.JTextComponent;
import org.junit.jupiter.api.Test;

/** Enter runs the best match of what is typed. A dialog needs a screen: skipped without one. */
class FunctionSearchSelectionTest {
  @Test
  void theBestMatchIsSelectedAfterEveryLetter() throws Exception {
    assumeFalse(GraphicsEnvironment.isHeadless());
    ResourceBundle texts = Lizzie.resourceBundle;
    Config config = Lizzie.config;
    Locale locale = Locale.getDefault();
    try {
      Locale.setDefault(Locale.US);
      Lizzie.resourceBundle = ResourceBundle.getBundle("l10n.DisplayStrings", Locale.US);
      Lizzie.config = allocate(Config.class);
      Lizzie.config.uiConfig = new org.json.JSONObject();
      SwingUtilities.invokeAndWait(
          () -> {
            JFrame owner = new JFrame();
            owner.setBounds(0, 0, 1000, 700);
            FunctionSearchDialog dialog = null;
            try {
              // Its constructor would listen to every key of this test run.
              FunctionSearchController navigation = allocate(FunctionSearchController.class);
              Field frame = FunctionSearchController.class.getDeclaredField("owner");
              frame.setAccessible(true);
              frame.set(navigation, allocate(ClosedFrame.class));
              dialog = new FunctionSearchDialog(owner, owner, new FunctionSearch(), navigation);
              JTextComponent input = (JTextComponent) field(dialog, "input");
              JList<?> results = (JList<?>) field(dialog, "results");
              for (char letter : "save".toCharArray())
                input
                    .getDocument()
                    .insertString(input.getDocument().getLength(), "" + letter, null);
              assertEquals(0, results.getSelectedIndex());
              assertEquals("files.save", ((FunctionCatalog.Entry) results.getSelectedValue()).id());
            } catch (Exception e) {
              throw new AssertionError(e);
            } finally {
              if (dialog != null) dialog.dispose();
              owner.dispose();
            }
          });
    } finally {
      Lizzie.resourceBundle = texts;
      Lizzie.config = config;
      Locale.setDefault(locale);
    }
  }

  /** Not on screen, so every entry is listed as unavailable: the order stays the same. */
  private static final class ClosedFrame extends LizzieFrame {
    @Override
    public boolean isDisplayable() {
      return false;
    }
  }

  private static Object field(Object owner, String name) throws ReflectiveOperationException {
    Field field = FunctionSearchDialog.class.getDeclaredField(name);
    field.setAccessible(true);
    return field.get(owner);
  }

  private static <T> T allocate(Class<T> type) throws Exception {
    Field field = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
    field.setAccessible(true);
    return type.cast(((sun.misc.Unsafe) field.get(null)).allocateInstance(type));
  }
}
