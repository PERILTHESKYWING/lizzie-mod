package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;

import java.util.List;
import java.util.Locale;
import java.util.ResourceBundle;
import java.util.concurrent.atomic.AtomicInteger;
import javax.swing.JButton;
import javax.swing.JMenuItem;
import javax.swing.JPopupMenu;
import org.junit.jupiter.api.Test;

class AutoAnalyzeMenuTest {

  @Test
  void wholeGameDeepAnalysisIsTheFirstRecommendedAction() {
    ResourceBundle resources =
        ResourceBundle.getBundle("l10n.DisplayStrings", Locale.SIMPLIFIED_CHINESE);
    AtomicInteger activations = new AtomicInteger();

    JPopupMenu popup = AutoAnalyzeMenu.create(resources, activations::incrementAndGet);

    assertEquals(9, popup.getComponentCount());
    JMenuItem first = assertInstanceOf(JMenuItem.class, popup.getComponent(0));
    assertEquals("整盘精析（推荐）", first.getText());
    assertEquals("shift ctrl pressed B", first.getAccelerator().toString());
    assertEquals(
        AutoAnalyzeMenu.WHOLE_GAME_ACTION,
        first.getClientProperty(AutoAnalyzeMenu.ACTION_PROPERTY));
    first.doClick();
    assertEquals(1, activations.get());
    JMenuItem continueAnalysis = menuItem(popup, 1);
    assertEquals("补全分析 (Alt+B)", continueAnalysis.getText());
    assertEquals(
        AutoAnalyzeMenu.CONTINUE_ACTION,
        continueAnalysis.getClientProperty(AutoAnalyzeMenu.ACTION_PROPERTY));
    assertEquals(resources.getString("Menu.autoAnalyze"), menuItem(popup, 2).getText());
    assertInstanceOf(JPopupMenu.Separator.class, popup.getComponent(3));
    assertEquals(resources.getString("Menu.batchAnalyze"), menuItem(popup, 4).getText());
  }

  @Test
  void supportedLocalesCoverTheSplitAnalysisEntries() {
    List<Locale> locales =
        List.of(
            Locale.SIMPLIFIED_CHINESE,
            Locale.TRADITIONAL_CHINESE,
            Locale.US,
            Locale.JAPAN,
            Locale.KOREA,
            Locale.forLanguageTag("th-TH"));

    for (Locale locale : locales) {
      ResourceBundle resources = ResourceBundle.getBundle("l10n.DisplayStrings", locale);
      assertFalse(resources.getString("BottomToolbar.autoAnalyzeTip").isBlank(), locale.toString());
      assertFalse(resources.getString("Menu.wholeGameDeepAnalysis").isBlank(), locale.toString());
      assertNotEquals(
          resources.getString("Menu.continueAnalysis"),
          resources.getString("Menu.wholeGameDeepAnalysis"),
          locale.toString());
      assertFalse(resources.getString("Menu.flashAnalyzeAllGame").isBlank(), locale.toString());
      assertNotEquals(
          resources.getString("Menu.wholeGameDeepAnalysis"),
          resources.getString("Menu.flashAnalyzeAllGame"),
          locale.toString());
      assertFalse(resources.getString("Menu.flashAnalyzePartGame").isBlank(), locale.toString());
      assertFalse(resources.getString("Menu.flashAnalyzeAllBranches").isBlank(), locale.toString());
      assertFalse(resources.getString("Menu.flashAnalyzeSettings").isBlank(), locale.toString());
      assertFalse(
          resources.getString("WholeGameAnalysis.resultsShown").isBlank(), locale.toString());
    }
  }

  @Test
  void bottomToolbarPopupIsAnchoredDirectlyAboveItsInvoker() {
    CapturingPopup popup = new CapturingPopup();
    popup.setPreferredSize(new java.awt.Dimension(180, 140));
    JButton invoker = new JButton();

    AutoAnalyzeMenu.showAbove(popup, invoker);

    assertEquals(invoker, popup.invoker);
    assertEquals(0, popup.x);
    assertEquals(-140, popup.y);
  }

  private static JMenuItem menuItem(JPopupMenu popup, int index) {
    return assertInstanceOf(JMenuItem.class, popup.getComponent(index));
  }

  private static final class CapturingPopup extends JPopupMenu {
    private java.awt.Component invoker;
    private int x;
    private int y;

    @Override
    public void show(java.awt.Component invoker, int x, int y) {
      this.invoker = invoker;
      this.x = x;
      this.y = y;
    }
  }
}
