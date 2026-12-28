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

  /** The height of a second line, for a word that needs one. */
  private static final int MORE = 25;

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
    boolean same = java.util.Objects.equals(word, this.word);
    this.word = word;
    this.color = color;
    tell();
    if (!same) StudyPanel.refresh(this);
  }

  String number() {
    return number;
  }

  String word() {
    return word;
  }

  void setPoints(String value) {
    points = value;
    tell();
    repaint();
  }

  private void tell() {
    describe((number + " " + (word == null ? "" : word + " ") + points).strip());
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

  /** From the moment the writing begins, when nothing of the word can be seen yet. */
  boolean isWritten() {
    return written > 0 || motion.isRunning();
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

  /** Where the word begins: after the number, or where the column's text does without one. */
  private int left() {
    return number.isEmpty() ? 8 : NUMBER + 12;
  }

  private FontMetrics detailMetrics() {
    return getFontMetrics(StudyUi.font(detail, false, StudyUi.BODY));
  }

  private int detailWidth(int width) {
    return width - left() - 12;
  }

  private static final int DETAIL_LINE = 23;

  /** The lines of the word in a row of this width: one, or two when it is long. */
  private List<String> lines(int width) {
    if (word == null) return List.of();
    FontMetrics metrics = getFontMetrics(StudyUi.font(word, true, StudyUi.LARGE));
    int points =
        getFontMetrics(StudyUi.font(this.points, false, StudyUi.LARGE)).stringWidth(this.points);
    int room = width - left() - 20 - points;
    return StudyUi.fitTwo(metrics, word, room);
  }

  private int lineHeight(int width) {
    return lines(width).size() < 2 ? LINE : LINE + MORE;
  }

  @Override
  public int heightFor(int width) {
    int line = lineHeight(width);
    if (!open || detail.isEmpty()) return line;
    int lines = StudyUi.wrap(detailMetrics(), detail, detailWidth(width)).size();
    return line + lines * DETAIL_LINE + 12;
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
      paintWord(g, left(), middle);
      if (open && !detail.isEmpty()) paintDetail(g);
    } finally {
      g.dispose();
    }
  }

  private void paintWord(Graphics2D g, int left, float middle) {
    if (word == null || written <= 0) {
      g.setColor(StudyUi.LINE);
      g.fillRect(left, Math.round(middle) - 1, 26, 2);
      return;
    }
    g.setFont(StudyUi.font(word, true, StudyUi.LARGE));
    FontMetrics metrics = g.getFontMetrics();
    Shape clip = g.getClip();
    List<String> lines = lines(getWidth());
    int widest = lines.stream().mapToInt(metrics::stringWidth).max().orElse(0);
    if (written < 1) {
      g.clipRect(left - 2, 0, (int) Math.ceil((widest + 4) * written), getHeight());
    }
    g.setColor(color);
    for (String line : lines) {
      g.drawString(line, left, StudyUi.baseline(metrics, middle));
      middle += MORE;
    }
    g.setClip(clip);
  }

  private void paintDetail(Graphics2D g) {
    g.setFont(StudyUi.font(detail, false, StudyUi.BODY));
    FontMetrics metrics = detailMetrics();
    List<String> lines = StudyUi.wrap(metrics, detail, detailWidth(getWidth()));
    g.setColor(StudyUi.TEXT);
    float middle = lineHeight(getWidth()) + DETAIL_LINE / 2f - 2;
    for (String line : lines) {
      g.drawString(line, left(), StudyUi.baseline(metrics, middle));
      middle += DETAIL_LINE;
    }
  }
}
