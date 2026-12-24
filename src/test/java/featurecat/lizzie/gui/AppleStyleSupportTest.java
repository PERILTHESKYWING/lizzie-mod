package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.GraphicsEnvironment;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.plaf.ButtonUI;
import javax.swing.plaf.basic.BasicButtonUI;
import org.junit.jupiter.api.Test;

class AppleStyleSupportTest {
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
