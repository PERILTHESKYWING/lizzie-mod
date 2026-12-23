package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.Lizzie;
import featurecat.lizzie.rules.BoardHistoryList;
import java.awt.Component;
import java.awt.Container;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.ResourceBundle;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import java.util.stream.Stream;
import javax.swing.JLabel;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Texts are in the language chosen in the app; the JVM's own locale is always English there. */
class ChosenLanguageTest {
  @Test
  void theOpeningExplorerSpeaksTheChosenLanguage(@TempDir Path dir) throws Exception {
    ResourceBundle before = Lizzie.resourceBundle;
    ResourceBundle chinese =
        ResourceBundle.getBundle("l10n.DisplayStrings", Locale.SIMPLIFIED_CHINESE);
    Lizzie.resourceBundle = chinese;
    try {
      // The panel asks for the board once its library is open: only then is the folder at rest.
      CountDownLatch opened = new CountDownLatch(1);
      Supplier<BoardHistoryList> board =
          () -> {
            opened.countDown();
            return null;
          };
      SwingUtilities.invokeAndWait(
          () -> {
            OpeningExplorerPanel panel = new OpeningExplorerPanel(dir, board, () -> {}, () -> {});
            panel.setVisible(true);
            String title = chinese.getString("OpeningExplorer.title");
            assertTrue(labels(panel).contains(title), title + " in " + labels(panel));
          });
      assertTrue(opened.await(10, TimeUnit.SECONDS));
    } finally {
      Lizzie.resourceBundle = before;
    }
  }

  @Test
  void noWindowLoadsTheStringsByTheJvmLocale() throws Exception {
    Path gui = Path.of("src/main/java/featurecat/lizzie/gui");
    List<String> own = new ArrayList<>();
    try (Stream<Path> files = Files.walk(gui)) {
      for (Path file : files.filter(f -> f.toString().endsWith(".java")).toList()) {
        // the header's text is asked for before the language is known
        if (file.endsWith("TopHeaderPanel.java")) continue;
        for (String line : Files.readAllLines(file)) {
          int comment = line.indexOf("//");
          String code = comment < 0 ? line : line.substring(0, comment);
          if (code.contains("getBundle(\"l10n.DisplayStrings\")"))
            own.add(file.getFileName().toString());
        }
      }
    }
    assertEquals(List.of(), own, "use Lizzie.resourceBundle");
  }

  private static List<String> labels(Container root) {
    List<String> texts = new ArrayList<>();
    for (Component c : root.getComponents()) {
      if (c instanceof JLabel label) texts.add(label.getText());
      if (c instanceof Container inner) texts.addAll(labels(inner));
    }
    return texts;
  }
}
