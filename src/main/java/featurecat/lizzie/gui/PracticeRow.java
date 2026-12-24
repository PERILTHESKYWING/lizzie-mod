package featurecat.lizzie.gui;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.geom.Line2D;
import java.awt.geom.RoundRectangle2D;
import java.util.List;
import javax.swing.JButton;

/** A drill in the list: a corner of a board that shows what it is about, its name, and how far. */
final class PracticeRow extends JButton {
  private static final Color WOOD = new Color(0xD3, 0xA6, 0x5E);
  private static final Color INK = new Color(0x3A, 0x2A, 0x14);

  /** The height of a line below the name; there is room for two. */
  private static final int LINE = 22;

  private final Drill drill;

  PracticeRow(Drill drill, Runnable open) {
    this.drill = drill;
    setFocusable(false);
    setContentAreaFilled(false);
    setBorderPainted(false);
    setOpaque(false);
    setRolloverEnabled(true);
    setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
    getAccessibleContext().setAccessibleName(drill.title());
    getAccessibleContext().setAccessibleDescription(drill.reached());
    addActionListener(event -> open.run());
  }

  @Override
  public Dimension getPreferredSize() {
    return new Dimension(300, 80);
  }

  @Override
  protected void paintComponent(Graphics graphics) {
    Graphics2D g = (Graphics2D) graphics.create();
    try {
      StudyUi.smooth(g);
      if (getModel().isRollover()) {
        g.setColor(StudyUi.RAISED);
        g.fillRoundRect(0, 0, getWidth(), getHeight(), StudyUi.ARC, StudyUi.ARC);
      }
      paintSign(g, drill.sign(), 8, (getHeight() - 56) / 2.0, 56);
      int left = 80;
      int room = getWidth() - left - 10;
      String title = drill.title();
      String reached = drill.reached();
      g.setFont(StudyUi.font(reached, false, StudyUi.BODY));
      FontMetrics metrics = g.getFontMetrics();
      List<String> lines = reached.isEmpty() ? List.of() : StudyUi.fitTwo(metrics, reached, room);
      float middle = getHeight() / 2f - lines.size() * LINE / 2f;
      g.setColor(StudyUi.MUTED);
      float at = middle + LINE + 3;
      for (String line : lines) {
        g.drawString(line, left, StudyUi.baseline(metrics, at));
        at += LINE;
      }
      g.setFont(StudyUi.font(title, true, StudyUi.LARGE));
      metrics = g.getFontMetrics();
      g.setColor(StudyUi.TEXT);
      g.drawString(StudyUi.fit(metrics, title, room), left, StudyUi.baseline(metrics, middle));
    } finally {
      g.dispose();
    }
  }

  /**
   * A corner of a board as a sign.
   *
   * @param stones three rows of three: X black, O white, x and o the same only thought of, . empty
   */
  static void paintSign(Graphics2D g, String stones, double x, double y, double size) {
    Graphics2D s = (Graphics2D) g.create();
    s.clip(new RoundRectangle2D.Double(x, y, size, size, 10, 10));
    s.setColor(WOOD);
    s.fill(new RoundRectangle2D.Double(x, y, size, size, 10, 10));
    double gap = size / 3.3;
    double from = (size - 2 * gap) / 2;
    s.setColor(INK);
    s.setStroke(new BasicStroke(1.2f));
    for (int i = 0; i < 3; i++) {
      double at = from + i * gap;
      s.draw(new Line2D.Double(x, y + at, x + size, y + at));
      s.draw(new Line2D.Double(x + at, y, x + at, y + size));
    }
    String cells = stones.replace("/", "");
    for (int i = 0; i < 9 && i < cells.length(); i++) {
      char c = cells.charAt(i);
      if (c == '.') continue;
      double cx = x + from + (i % 3) * gap;
      double cy = y + from + (i / 3) * gap;
      double r = gap * 0.47;
      boolean black = Character.toUpperCase(c) == 'X';
      Color stone = black ? StudyStoneButton.BLACK_STONE : StudyStoneButton.WHITE_STONE;
      s.setColor(Character.isLowerCase(c) ? StudyUi.alpha(stone, 0.42) : stone);
      s.fill(new java.awt.geom.Ellipse2D.Double(cx - r, cy - r, 2 * r, 2 * r));
    }
    s.dispose();
  }
}
