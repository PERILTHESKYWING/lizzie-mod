package featurecat.lizzie.gui;

import java.awt.Color;
import java.awt.Cursor;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.Shape;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.util.List;

/**
 * A move of the game in a study list: its number, a word about it and the points at stake. The word
 * is written from left to right when it is found; the row opened shows a sentence below.
 */
final class StudyMoveRow extends StudyPart implements StudyColumn.ByWidth {
  private static final int LINE = 42;
  private static final int NUMBER = 40;

  private final String number;
  private String points;
  private String word;
  private Color color = StudyUi.TEXT;
  private String detail = "";
  private double written;
  private boolean open;
  private boolean hover;
  private final StudyMotion motion = new StudyMotion();

  StudyMoveRow(int number, String points, Runnable clicked) {
    this(String.valueOf(number), points, clicked);
  }

  StudyMoveRow(String number, String points, Runnable clicked) {
    this.number = number;
    this.points = points;
    setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
    MouseAdapter mouse =
        new MouseAdapter() {
          @Override
          public void mousePressed(MouseEvent event) {
            if (event.getButton() == MouseEvent.BUTTON1) clicked.run();
          }

          @Override
          public void mouseEntered(MouseEvent event) {
            hover = true;
            repaint();
          }

          @Override
          public void mouseExited(MouseEvent event) {
            hover = false;
            repaint();
          }
        };
    addMouseListener(mouse);
  }

  /** Gives the row its word; {@link #write} shows it. */
  void setWord(String word, Color color) {
    this.word = word;
    this.color = color;
    describe(number + " " + word + " " + points);
  }

  String word() {
    return word;
  }

  void setPoints(String value) {
    points = value;
    repaint();
  }

  /** Writes the word, or puts it there at once. */
  void write(boolean animated) {
    if (!animated) {
      motion.stop();
      written = 1;
      repaint();
      return;
    }
    motion.play(
        220,
        t -> {
          written = StudyMotion.settle(t);
          repaint();
        });
  }

  boolean isWritten() {
    return written > 0;
  }

  /** Takes the word away again, for a new comparison. */
  void wipe() {
    motion.stop();
    word = null;
    written = 0;
    detail = "";
    setToolTipText(null);
    StudyPanel.refresh(this);
  }

  void setOpen(boolean value) {
    if (open == value) return;
    open = value;
    StudyPanel.refresh(this);
  }

  boolean isOpen() {
    return open;
  }

  void setDetail(String value) {
    if (value.equals(detail)) return;
    detail = value;
    StudyPanel.refresh(this);
  }

  String detail() {
    return detail;
  }

  private FontMetrics detailMetrics() {
    return getFontMetrics(StudyUi.font(detail, false, StudyUi.BODY));
  }

  private static int detailWidth(int width) {
    return width - NUMBER - 24;
  }

  private static final int DETAIL_LINE = 23;

  @Override
  public int heightFor(int width) {
    if (!open || detail.isEmpty()) return LINE;
    int lines = StudyUi.wrap(detailMetrics(), detail, detailWidth(width)).size();
    return LINE + lines * DETAIL_LINE + 12;
  }

  @Override
  public Dimension getPreferredSize() {
    int width = getWidth() > 0 ? getWidth() : 300;
    return new Dimension(width, heightFor(width));
  }

  @Override
  protected void paintComponent(Graphics graphics) {
    Graphics2D g = (Graphics2D) graphics.create();
    try {
      StudyUi.smooth(g);
      if (open || hover) {
        g.setColor(StudyUi.RAISED);
        g.fillRoundRect(0, 0, getWidth(), getHeight(), StudyUi.ARC, StudyUi.ARC);
      }
      float middle = LINE / 2f;
      g.setFont(StudyUi.font(number, false, StudyUi.BODY));
      FontMetrics metrics = g.getFontMetrics();
      g.setColor(StudyUi.MUTED);
      g.drawString(
          number, NUMBER - 4f - metrics.stringWidth(number), StudyUi.baseline(metrics, middle));
      g.setFont(StudyUi.font(points, false, StudyUi.LARGE));
      metrics = g.getFontMetrics();
      float right = getWidth() - 12f - metrics.stringWidth(points);
      g.setColor(StudyUi.TEXT);
      g.drawString(points, right, StudyUi.baseline(metrics, middle));
      paintWord(g, NUMBER + 12, middle, (int) right - NUMBER - 20);
      if (open && !detail.isEmpty()) paintDetail(g);
    } finally {
      g.dispose();
    }
  }

  private void paintWord(Graphics2D g, int left, float middle, int width) {
    if (word == null || written <= 0) {
      g.setColor(StudyUi.LINE);
      g.fillRect(left, Math.round(middle) - 1, 26, 2);
      return;
    }
    g.setFont(StudyUi.font(word, true, StudyUi.LARGE));
    FontMetrics metrics = g.getFontMetrics();
    String shown = StudyUi.fit(metrics, word, width);
    Shape clip = g.getClip();
    if (written < 1) {
      g.clipRect(left - 2, 0, (int) Math.ceil((metrics.stringWidth(shown) + 4) * written), LINE);
    }
    g.setColor(color);
    g.drawString(shown, left, StudyUi.baseline(metrics, middle));
    g.setClip(clip);
  }

  private void paintDetail(Graphics2D g) {
    g.setFont(StudyUi.font(detail, false, StudyUi.BODY));
    FontMetrics metrics = g.getFontMetrics();
    List<String> lines = StudyUi.wrap(metrics, detail, detailWidth(getWidth()));
    g.setColor(StudyUi.TEXT);
    float middle = LINE + DETAIL_LINE / 2f - 2;
    for (String line : lines) {
      g.drawString(line, NUMBER + 12, StudyUi.baseline(metrics, middle));
      middle += DETAIL_LINE;
    }
  }
}
