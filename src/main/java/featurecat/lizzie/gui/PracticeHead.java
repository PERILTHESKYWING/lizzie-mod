package featurecat.lizzie.gui;

import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.geom.Path2D;
import javax.swing.JButton;
import javax.swing.JPanel;

/** The title over the practice column, with an arrow back to the list of drills. */
final class PracticeHead extends JPanel {
  private final StudyText title = StudyText.title("");
  private final JButton back = new Back();

  PracticeHead(Runnable home) {
    super(new BorderLayout(6, 0));
    setOpaque(false);
    add(back, BorderLayout.WEST);
    add(title, BorderLayout.CENTER);
    back.addActionListener(event -> home.run());
  }

  void show(String words, boolean canGoBack) {
    title.setText(words);
    back.setVisible(canGoBack);
    setBorder(javax.swing.BorderFactory.createEmptyBorder(0, canGoBack ? 0 : 8, 0, 0));
    StudyPanel.refresh(this);
  }

  private static final class Back extends JButton {
    Back() {
      setFocusable(false);
      setContentAreaFilled(false);
      setBorderPainted(false);
      setOpaque(false);
      setRolloverEnabled(true);
      setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
      setToolTipText(StudyTexts.get("Study.practice"));
      getAccessibleContext().setAccessibleName(StudyTexts.get("Study.practice"));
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
        g.setStroke(new BasicStroke(2.6f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        double x = getWidth() / 2.0;
        double y = getHeight() / 2.0;
        Path2D arrow = new Path2D.Double();
        arrow.moveTo(x + 3, y - 7);
        arrow.lineTo(x - 4, y);
        arrow.lineTo(x + 3, y + 7);
        g.draw(arrow);
      } finally {
        g.dispose();
      }
    }
  }
}
