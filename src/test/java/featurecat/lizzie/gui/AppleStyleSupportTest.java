package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

import featurecat.lizzie.Config;
import featurecat.lizzie.ConfigTestHelper;
import featurecat.lizzie.Lizzie;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GraphicsEnvironment;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.UIDefaults;
import javax.swing.UIManager;
import javax.swing.plaf.ButtonUI;
import javax.swing.plaf.basic.BasicButtonUI;
import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AppleStyleSupportTest {
  private static final List<String> TOUCHED =
      List.of(
          "OptionPane.background",
          "OptionPane.messageForeground",
          "ComboBox.background",
          "ComboBox.selectionBackground",
          "ComboBox.selectionForeground");

  @TempDir Path tempDir;
  private Config previous;
  private UIDefaults defaults;

  @BeforeEach
  void setUp() {
    previous = Lizzie.config;
    defaults = (UIDefaults) UIManager.getDefaults().clone();
  }

  @AfterEach
  void tearDown() {
    Lizzie.config = previous;
    AppleStyleSupport.applyUiDefaults();
    for (String key : TOUCHED) UIManager.put(key, defaults.get(key));
  }

  private Config config(boolean dark) {
    Config config = ConfigTestHelper.createForTests(tempDir);
    config.uiConfig = new JSONObject();
    config.isAppleStyle = dark;
    Lizzie.config = config;
    return config;
  }

  @Test
  void globalThemeRefreshPreservesPurposeBuiltButtonUi() {
    JButton button = new JButton("Remote compute");
    ButtonUI customUi = new BasicButtonUI();
    button.setUI(customUi);
    AppleStyleSupport.preserveCustomButtonStyle(button);

    AppleStyleSupport.installButtonStyle(button);

    assertSame(customUi, button.getUI());
  }

  @Test
  void questionBoxesAndChosenValuesReadInTheDarkStyles() {
    for (boolean celestial : new boolean[] {false, true}) {
      config(true).xianjingStyle = celestial;
      AppleStyleSupport.applyUiDefaults();
      assertReads("OptionPane.messageForeground", "OptionPane.background");
      assertReads("ComboBox.selectionForeground", "ComboBox.selectionBackground");
    }
    config(false);
    AppleStyleSupport.applyUiDefaults();
    assertReads("OptionPane.messageForeground", "OptionPane.background");
    Color own = UIManager.getLookAndFeelDefaults().getColor("ComboBox.selectionBackground");
    assertEquals(own, UIManager.getColor("ComboBox.selectionBackground"), "light: the system's");
  }

  private static void assertReads(String text, String ground) {
    double a = light(UIManager.getColor(text));
    double b = light(UIManager.getColor(ground));
    assertTrue(Math.abs(a - b) > 120, text + " " + a + " on " + ground + " " + b);
  }

  private static double light(Color c) {
    return 0.2126 * c.getRed() + 0.7152 * c.getGreen() + 0.0722 * c.getBlue();
  }

  @Test
  void theMainButtonIsJadeOnlyInTheCelestialLook() {
    Color own = new Color(15, 118, 110);
    Config config = config(true);
    assertSame(own, AppleStyleSupport.workspacePrimary(own));
    config.xianjingStyle = true;
    assertEquals(XianjingStyle.JADE, AppleStyleSupport.workspacePrimary(own));
  }

  @Test
  void settingsSavedWithTheOldLightCelestialLookComeUpDark() throws Exception {
    Files.createDirectories(tempDir.resolve("save"));
    Files.writeString(
        tempDir.resolve("config.txt"),
        new JSONObject()
            .put(
                "ui",
                new JSONObject().put(XianjingStyle.CONFIG_KEY, true).put("is-apple-style", false))
            .toString());
    Config config = ConfigTestHelper.createBootstrapped(tempDir);
    assertTrue(config.xianjingStyle);
    assertTrue(config.isAppleStyle, "the look is built on the dark chrome");

    Files.writeString(tempDir.resolve("config.txt"), "{\"ui\":{\"is-apple-style\":false}}");
    assertFalse(ConfigTestHelper.createBootstrapped(tempDir).isAppleStyle);
  }

  @Test
  void aButtonOfADialogHasRoomAroundItsText() {
    assumeFalse(GraphicsEnvironment.isHeadless());
    JDialog dialog = new JDialog();
    try {
      JButton button = new JButton("Confirm");
      AppleStyleSupport.installButtonStyle(button);
      int outside = button.getPreferredSize().height;
      dialog.getContentPane().setLayout(new FlowLayout());
      dialog.getContentPane().add(button);
      int text = button.getFontMetrics(button.getFont()).getHeight();
      assertTrue(outside < text + 5, "toolbars size their own buttons");
      assertTrue(button.getPreferredSize().height >= text + 8);

      button.setPreferredSize(new Dimension(80, 17));
      assertEquals(17, button.getPreferredSize().height, "a size set by hand is kept");
    } finally {
      dialog.dispose();
    }
  }
}
