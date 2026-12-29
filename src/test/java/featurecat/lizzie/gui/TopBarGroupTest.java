package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.AppLocale;
import featurecat.lizzie.Lizzie;
import java.nio.file.Path;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.ResourceBundle;
import java.util.Set;
import javax.swing.JButton;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The menu's Custom items and the toolbar's own ⚙ choice, in one language and after another. */
class TopBarGroupTest {
  @TempDir Path tmp;

  private Path file() {
    return tmp.resolve("top-toolbar.json");
  }

  @Test
  void anItemSwitchedOnInTheMenuShowsAlthoughTheToolbarsChoiceHadHiddenIt() {
    TopHeaderPanel bar = new TopHeaderPanel(file(), TopHeaderPanel.defaultShown());
    JButton tsumego = new JButton(TopHeaderPanel.label("Menu.tsumeGoBtn"));
    bar.add(tsumego);
    bar.customization().apply(bar.content());
    assertFalse(tsumego.isVisible(), "not one of the everyday buttons");

    // its setting is on from the start, but nothing of it is to be seen
    assertFalse(TopBarGroup.TSUMEGO.shown(bar, true));
    assertTrue(TopBarGroup.TSUMEGO.toggled(bar, true), "the first click switches it on");
    bar.customization().apply(bar.content());
    assertTrue(tsumego.isVisible());
    assertTrue(TopBarGroup.TSUMEGO.shown(bar, true));
    assertFalse(TopBarGroup.TSUMEGO.toggled(bar, true), "the second one off again");
    assertTrue(TopBarGroup.TSUMEGO.toggled(bar, false));
  }

  @Test
  void aGroupThatIsPartlyShownKeepsTheUsersChoice() {
    TopHeaderPanel bar = new TopHeaderPanel(file(), TopHeaderPanel.defaultShown());
    assertTrue(TopBarGroup.BASIC.shown(bar, true));
    assertFalse(TopBarGroup.BASIC.toggled(bar, true));
    assertTrue(TopBarGroup.BASIC.toggled(bar, false));
    assertTrue(bar.customization().isHidden(TopHeaderPanel.label("Menu.tencentKifuButton")));
  }

  @Test
  void whileTheToolbarIsMergedWithTheMenuOnlyTheSettingCounts() {
    TopHeaderPanel bar = new TopHeaderPanel(file(), TopHeaderPanel.defaultShown());
    bar.setVisible(false);
    assertTrue(TopBarGroup.SAVE.shown(bar, true));
    assertFalse(TopBarGroup.SAVE.toggled(bar, true));
    assertTrue(TopBarGroup.SAVE.set(null, true));
  }

  @Test
  void theChoiceOfButtonsOutlivesAChangeOfLanguage() {
    ResourceBundle before = Lizzie.resourceBundle;
    try {
      List<String> keys = List.of("Menu.foxKifuButton", "Menu.btnSave.toolTipText", "TopBar.theme");
      Lizzie.resourceBundle = AppLocale.ENGLISH.loadBundle();
      new TopBarCustomization(file(), TopHeaderPanel.defaultShown()).setShown(labels(keys));

      for (AppLocale other : AppLocale.values()) {
        Lizzie.resourceBundle = other.loadBundle();
        TopBarCustomization choice = new TopBarCustomization(file(), TopHeaderPanel.defaultShown());
        for (String key : keys) {
          assertFalse(choice.isHidden(TopHeaderPanel.label(key)), other + " " + key);
        }
        assertTrue(choice.isHidden(TopHeaderPanel.label("GrillMe.button")), other.toString());
        choice.setShown(labels(keys)); // saved again, now in this language
      }
    } finally {
      Lizzie.resourceBundle = before;
    }
  }

  @Test
  void theButtonsShownFromTheStartAreReadInEveryLanguage() {
    ResourceBundle english = AppLocale.ENGLISH.loadBundle();
    for (List<String> keys :
        List.of(TopHeaderPanel.DEFAULT_SHOWN_KEYS, TopHeaderPanel.LATER_DEFAULT_KEYS)) {
      Set<String> wanted = new LinkedHashSet<>();
      for (String key : keys) wanted.add(TopBarCustomization.clean(english.getString(key)));
      for (AppLocale locale : AppLocale.values()) {
        Set<String> kept = new LinkedHashSet<>();
        for (String key : keys)
          kept.add(TopBarCustomization.clean(locale.loadBundle().getString(key)));
        assertEquals(wanted, TopBarLabels.in(english, kept), locale.toString());
      }
    }
  }

  @Test
  void aNameTwoButtonsShareIsAboutBoth() {
    ResourceBundle japanese = AppLocale.JAPANESE.loadBundle();
    ResourceBundle english = AppLocale.ENGLISH.loadBundle();
    Set<String> kept = new LinkedHashSet<>();
    Set<String> wanted = new LinkedHashSet<>();
    for (String key : List.of("Menu.chkPlayOut", "Menu.visits", "TopBar.theme")) {
      kept.add(TopBarCustomization.clean(japanese.getString(key)));
      wanted.add(TopBarCustomization.clean(english.getString(key)));
    }
    assertEquals(2, kept.size());
    assertEquals(wanted, TopBarLabels.in(english, kept));
  }

  @Test
  void namesNoLanguageKnowsStay() {
    Set<String> labels = Set.of("Something of my own");
    assertEquals(labels, TopBarLabels.in(AppLocale.ENGLISH.loadBundle(), labels));
  }

  private static Set<String> labels(List<String> keys) {
    Set<String> labels = new LinkedHashSet<>();
    for (String key : keys) labels.add(TopHeaderPanel.label(key));
    return labels;
  }
}
