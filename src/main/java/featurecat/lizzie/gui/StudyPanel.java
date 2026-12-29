package featurecat.lizzie.gui;

import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.geom.Line2D;
import java.util.Optional;
import javax.swing.BorderFactory;
import javax.swing.JButton;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;

/**
 * The column right of the board for tools that study the game on it, one at a time. It only opens
 * when the player picks a tool, and closing it leaves the window as it was.
 */
final class StudyPanel extends JPanel {
  static final int WIDTH = 340;

  private final StudyDesk desk;
  private final StudyText title = StudyText.title("").within(WIDTH - StudyUi.PAD - 58);
  private final JButton close = new CloseButton();
  private StudyTool tool;

  /** Another mode, such as a Grill Me round, had the board at the last look. */
  private boolean away;

  StudyPanel(StudyDesk desk) {
    super(new BorderLayout());
    this.desk = desk;
    setBackground(StudyUi.SURFACE);
    setVisible(false);
    JPanel head = new JPanel(new BorderLayout(12, 0));
    head.setOpaque(false);
    head.setBorder(BorderFactory.createEmptyBorder(16, StudyUi.PAD, 10, 12));
    head.add(title, BorderLayout.CENTER);
    JPanel corner = new JPanel(new BorderLayout());
    corner.setOpaque(false);
    corner.add(close, BorderLayout.NORTH);
    head.add(corner, BorderLayout.EAST);
    add(head, BorderLayout.NORTH);
    close.addActionListener(event -> close());
  }

  /** Shows {@code next}, in place of the tool on show. */
  void open(StudyTool next) {
    if (desk.game().coachActive()) return;
    if (tool == next && isVisible()) return;
    boolean wasOpen = isVisible();
    leave();
    tool = next;
    title.setText(next.title());
    add(next.view(), BorderLayout.CENTER);
    setVisible(true);
    next.opened();
    revalidate();
    repaint();
    if (!wasOpen) desk.game().relayout();
  }

  /** Asks {@code tool} for its title again, when it shows something else now. */
  static void retitle(StudyTool tool) {
    if (SwingUtilities.getAncestorOfClass(StudyPanel.class, tool.view()) instanceof StudyPanel at
        && at.tool == tool) {
      at.title.setText(tool.title());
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

  /** The window was refreshed: the position or its analysis may be another one. */
  void look() {
    if (tool == null) return;
    boolean taken = desk.boardTaken();
    if (taken && !away) desk.drawing().clear(); // what the tool drew is about its own position
    away = taken;
    if (desk.game().coachActive()) close();
    else tool.boardChanged();
  }

  /** A left click at this place of the main panel; true when the tool on show took it. */
  boolean boardClicked(int screenX, int screenY) {
    if (tool == null || !isVisible()) return false;
    Optional<int[]> point = desk.game().boardPoint(screenX, screenY);
    return point.isPresent() && tool.boardClicked(point.get()[0], point.get()[1]);
  }

  @Override
  public Dimension getPreferredSize() {
    return new Dimension(WIDTH, super.getPreferredSize().height);
  }

  @Override
  protected void paintComponent(Graphics g) {
    super.paintComponent(g);
    g.setColor(StudyUi.LINE);
    g.fillRect(0, 0, 1, getHeight());
  }

  /** Repaints a part of a tool that has no component of its own to do so. */
  static void refresh(Component part) {
    part.revalidate();
    part.repaint();
  }

  /** The cross that closes the panel. */
  static final class CloseButton extends JButton {
    CloseButton() {
      setFocusable(false);
      setContentAreaFilled(false);
      setBorderPainted(false);
      setOpaque(false);
      setRolloverEnabled(true);
      setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
      getAccessibleContext().setAccessibleName(StudyTexts.get("Study.close"));
    }

    @Override
    public Dimension getPreferredSize() {
      return new Dimension(34, 34);
    }

    @Override
    protected void paintComponent(Graphics graphics) {
      Graphics2D g = (Graphics2D) graphics.create();
      try {
        StudyUi.smooth(g);
        g.setColor(getModel().isRollover() ? StudyUi.TEXT : StudyUi.MUTED);
        g.setStroke(new BasicStroke(2.2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        double c = getWidth() / 2.0;
        double d = getHeight() / 2.0;
        g.draw(new Line2D.Double(c - 6, d - 6, c + 6, d + 6));
        g.draw(new Line2D.Double(c - 6, d + 6, c + 6, d - 6));
      } finally {
        g.dispose();
      }
    }
  }
}
