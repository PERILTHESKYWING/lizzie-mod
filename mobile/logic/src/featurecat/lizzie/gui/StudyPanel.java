package featurecat.lizzie.gui;

import java.awt.BorderLayout;
import java.awt.Component;
import java.util.Optional;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;

/**
 * The phone's stand-in for the column beside the board: the panel below it, which the page scrolls.
 * The title and the cross are the page's.
 */
final class StudyPanel extends JPanel {
  static final int WIDTH = 340;

  private final StudyDesk desk;
  private StudyTool tool;
  private int room;

  StudyPanel(StudyDesk desk) {
    super(new BorderLayout());
    this.desk = desk;
    setOpaque(false);
    setVisible(false);
  }

  void open(StudyTool next) {
    if (tool == next && isVisible()) return;
    leave();
    tool = next;
    add(next.view(), BorderLayout.CENTER);
    setVisible(true);
    next.opened();
    revalidate();
    repaint();
    desk.game().relayout();
  }

  static void retitle(StudyTool tool) {
    if (SwingUtilities.getAncestorOfClass(StudyPanel.class, tool.view()) instanceof StudyPanel at) {
      at.desk.game().relayout();
    }
  }

  void close() {
    if (!isVisible()) return;
    leave();
    setVisible(false);
    desk.game().relayout();
  }

  private void leave() {
    if (tool == null) return;
    StudyTool left = tool;
    tool = null;
    left.closed();
    remove(left.view());
    desk.drawing().clear();
    desk.game().setMarks(null);
  }

  StudyTool tool() {
    return tool;
  }

  void look() {
    if (tool != null) tool.boardChanged();
  }

  boolean boardClicked(int x, int y) {
    if (tool == null || !isVisible()) return false;
    Optional<int[]> point = desk.game().boardPoint(x, y);
    return point.isPresent() && tool.boardClicked(point.get()[0], point.get()[1]);
  }

  static void refresh(Component part) {
    part.revalidate();
    part.repaint();
  }

  /** As wide as the page gives it, and at least {@code room} high. */
  void fit(int width, int room) {
    this.room = room;
    setBounds(0, 0, width, Math.max(room, getHeight()));
    revalidate();
  }

  /** It is as high as what it holds; the page scrolls. */
  @Override
  public void doLayout() {
    setBounds(0, 0, getWidth(), Math.max(room, getPreferredSize().height));
    super.doLayout();
  }
}
