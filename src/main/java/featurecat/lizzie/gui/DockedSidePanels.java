package featurecat.lizzie.gui;

import java.awt.Rectangle;
import javax.swing.JComponent;

/**
 * The panels that can take the column right of the board: the AI Coach, Grill Me and the Opening
 * Explorer. At most one is shown there, the first visible one in the order given; the others get no
 * space.
 */
final class DockedSidePanels {
  private DockedSidePanels() {}

  /** The first visible panel, or null. */
  static JComponent shown(JComponent... panels) {
    for (JComponent panel : panels) {
      if (panel != null && panel.isVisible()) {
        return panel;
      }
    }
    return null;
  }

  /** The column width {@code panel} needs, 0 for none. */
  static int width(JComponent panel) {
    if (panel == null) {
      return 0;
    }
    if (panel instanceof CoachPanel) {
      return CoachPanel.WIDTH;
    }
    if (panel instanceof GrillMePanel) {
      return GrillMePanel.WIDTH;
    }
    if (panel instanceof OpeningExplorerPanel) {
      return OpeningExplorerPanel.WIDTH;
    }
    return panel.getPreferredSize().width;
  }

  /** Gives {@code slot} to {@code shown} and no space to the other panels. */
  static void place(Rectangle slot, JComponent shown, JComponent... panels) {
    for (JComponent panel : panels) {
      if (panel != null) {
        panel.setBounds(panel == shown ? slot : new Rectangle());
      }
    }
  }
}
