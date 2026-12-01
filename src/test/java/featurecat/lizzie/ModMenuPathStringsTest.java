package featurecat.lizzie;

import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Properties;
import org.junit.jupiter.api.Test;

/** Texts that send the user to a menu item must name it the way that bundle's menu shows it. */
class ModMenuPathStringsTest {
  private static final Path ROOT = Path.of("src/main/resources/l10n");
  private static final List<String> FILES =
      List.of(
          "DisplayStrings.properties",
          "DisplayStrings_en_US.properties",
          "DisplayStrings_zh_CN.properties",
          "DisplayStrings_zh_TW.properties",
          "DisplayStrings_zh_HK.properties",
          "DisplayStrings_ja_JP.properties",
          "DisplayStrings_ko.properties",
          "DisplayStrings_th_TH.properties");

  @Test
  void updateHintsNameTheMenuItemsAsTheMenuShowsThem() throws IOException {
    for (String name : FILES) {
      Properties bundle = new Properties();
      try (Reader reader = Files.newBufferedReader(ROOT.resolve(name), StandardCharsets.UTF_8)) {
        bundle.load(reader);
      }
      String modUpdate =
          bundle.getProperty("Menu.help") + " → " + bundle.getProperty("ModUpdater.menu");
      String modelUpdate =
          bundle.getProperty("Menu.settings") + " → " + bundle.getProperty("ModelUpdate.menu");
      for (String key : List.of("TopBar.updateMod.tip", "ModUpdater.notApplied")) {
        String text = bundle.getProperty(key);
        assertTrue(text.contains(modUpdate), name + " " + key + " names " + modUpdate);
      }
      String text = bundle.getProperty("TopBar.updateModel.tip");
      assertTrue(
          text.contains(modelUpdate),
          name + " TopBar.updateModel.tip names " + modelUpdate + ": " + text);
    }
  }
}
