package featurecat.lizzie.gui;

import featurecat.lizzie.study.StudyRank;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.geom.Line2D;
import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.util.function.Consumer;
import javax.swing.JButton;
import javax.swing.JPanel;

/** The player's rank between a minus and a plus: the one thing the study tools must be told. */
final class StudyRankPicker extends JPanel {
  private final Consumer<StudyRank> changed;
  private final Step down = new Step(-1);
  private final Step up = new Step(1);
  private StudyRank rank;

  StudyRankPicker(StudyRank rank, Consumer<StudyRank> changed) {
    super(new BorderLayout());
    this.changed = changed;
    setOpaque(false);
    setToolTipText(StudyTexts.get("Study.yourRank"));
    StudyText you = StudyText.muted(StudyTexts.get("Study.you"));
    add(StudyRow.natural(2, you.oneLine(), down), BorderLayout.WEST);
    add(new Label(), BorderLayout.CENTER);
    add(up, BorderLayout.EAST);
    show(rank);
  }

  void show(StudyRank value) {
    rank = value;
    down.setEnabled(!rank.isWeakest());
    up.setEnabled(!rank.isStrongest());
    repaint();
  }

  StudyRank rank() {
    return rank;
  }

  void step(int by) {
    StudyRank next = rank.plus(by);
    if (next.equals(rank)) return;
    show(next);
    changed.accept(next);
  }

  private final class Label extends StudyPart {
    @Override
    public Dimension getPreferredSize() {
      return new Dimension(62, 44);
    }

    @Override
    protected void paintComponent(Graphics graphics) {
      Graphics2D g = (Graphics2D) graphics.create();
      try {
        StudyUi.smooth(g);
        String text = rank.label();
        g.setFont(StudyUi.font(text, true, 28));
        FontMetrics metrics = g.getFontMetrics();
        g.setColor(StudyUi.TEXT);
        g.drawString(
            text,
            (getWidth() - metrics.stringWidth(text)) / 2f,
            StudyUi.baseline(metrics, getHeight() / 2f));
      } finally {
        g.dispose();
      }
    }
  }

  private final class Step extends JButton {
    private final int by;

    Step(int by) {
      this.by = by;
      setFocusable(false);
      setContentAreaFilled(false);
      setBorderPainted(false);
      setOpaque(false);
      setRolloverEnabled(true);
      setCursor(java.awt.Cursor.getPredefinedCursor(java.awt.Cursor.HAND_CURSOR));
      getAccessibleContext()
          .setAccessibleName(StudyTexts.get(by < 0 ? "Study.rankDown" : "Study.rankUp"));
      addActionListener(event -> step(by));
    }

    @Override
    public Dimension getPreferredSize() {
      return new Dimension(44, 44);
    }

    @Override
    protected void paintComponent(Graphics graphics) {
      Graphics2D g = (Graphics2D) graphics.create();
      try {
        StudyUi.smooth(g);
        if (isEnabled() && getModel().isRollover()) {
          g.setColor(StudyUi.RAISED);
          g.fillRoundRect(0, 0, getWidth(), getHeight(), StudyUi.ARC, StudyUi.ARC);
        }
        g.setColor(isEnabled() ? StudyUi.MUTED : StudyUi.LINE);
        g.setStroke(new BasicStroke(2.6f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER));
        double x = getWidth() / 2.0;
        double y = getHeight() / 2.0;
        g.draw(new Line2D.Double(x - 7, y, x + 7, y));
        if (by > 0) g.draw(new Line2D.Double(x, y - 7, x, y + 7));
      } finally {
        g.dispose();
      }
    }
  }
}
