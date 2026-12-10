package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import featurecat.lizzie.AppLocale;
import featurecat.lizzie.Config;
import featurecat.lizzie.ConfigTestHelper;
import featurecat.lizzie.Lizzie;
import featurecat.lizzie.util.MissingGlyphs;
import java.awt.Font;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Optional;
import javax.swing.SwingUtilities;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

/**
 * Player names typed in the game info dialog ("i") came out as boxes: its fields use the workspace
 * font, which on Windows is Segoe UI for a non-CJK interface, and Java draws a box for every
 * character a font opened by name does not have.
 */
class TypedNameFontTest {
  @TempDir Path tempDir;

  private static MissingGlyphs.Case missing() {
    Optional<MissingGlyphs.Case> found = MissingGlyphs.find();
    assumeTrue(found.isPresent(), "no installed face lacks glyphs that the Dialog font has");
    return found.get();
  }

  @Test
  void gameInfoNameFieldShowsANameItsFaceLacks() throws Exception {
    MissingGlyphs.Case c = missing();
    withUiFont(
        c.family(),
        () -> {
          JFontTextField field = new JFontTextField();
          field.setText(c.text());
          assertEquals(c.family(), field.getFont().getFamily(Locale.ROOT));
          assertEquals(-1, field.getFont().canDisplayUpTo(c.text()), "the name shows as boxes");
        });
  }

  @Test
  void boardNamesShowANameTheUiFaceLacks() {
    MissingGlyphs.Case c = missing();
    Font font = BoardNamePlate.font(c.text(), c.family(), 24);

    assertEquals(-1, font.canDisplayUpTo(c.text()));
    assertEquals(24, font.getSize());
  }

  @Test
  @EnabledOnOs(OS.WINDOWS)
  void englishInterfaceOnWindowsShowsChineseNames() throws Exception {
    Config previous = Lizzie.config;
    String previousDefault = Config.sysDefaultFontName;
    try {
      Config config = ConfigTestHelper.createForTests(tempDir);
      config.useLanguage = AppLocale.ENGLISH.configValue();
      Config.sysDefaultFontName = "Dialog";
      config.uiFontName = Config.sysDefaultFontName;
      config.uiConfig = new JSONObject();
      config.theme = null;
      Lizzie.config = config;
      String name = "柯洁 李昌镐 井山裕太";
      SwingUtilities.invokeAndWait(
          () -> {
            JFontTextField field = new JFontTextField();
            field.setText(name);
            assertEquals("Segoe UI", field.getFont().getFamily(Locale.ROOT));
            assertEquals(-1, field.getFont().canDisplayUpTo(name), "the name shows as boxes");
          });
    } finally {
      Lizzie.config = previous;
      Config.sysDefaultFontName = previousDefault;
    }
  }

  private void withUiFont(String family, Runnable check) throws Exception {
    Config previous = Lizzie.config;
    try {
      Config config = ConfigTestHelper.createForTests(tempDir);
      config.uiFontName = family;
      Lizzie.config = config;
      SwingUtilities.invokeAndWait(check);
    } finally {
      Lizzie.config = previous;
    }
  }
}
