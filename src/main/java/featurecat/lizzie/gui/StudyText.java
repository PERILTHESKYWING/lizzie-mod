package featurecat.lizzie.gui;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.util.List;

/** Text of a study view, wrapped to the width it gets; its height follows from that width. */
final class StudyText extends StudyPart implements StudyColumn.ByWidth {
  private String text;
  private final int size;
  private final boolean strong;
  private Color color;
  private double shown = 1;
  private boolean oneLine;
  private int within;

  StudyText(String text, int size, boolean strong, Color color) {
    this.text = text;
    this.size = size;
    this.strong = strong;
    this.color = color;
    describe(text);
  }

  static StudyText title(String text) {
    return new StudyText(text, StudyUi.TITLE, true, StudyUi.TEXT);
  }

  static StudyText body(String text) {
    return new StudyText(text, StudyUi.BODY, false, StudyUi.TEXT);
  }

  static StudyText muted(String text) {
    return new StudyText(text, StudyUi.BODY, false, StudyUi.MUTED);
  }

  /** Makes it only as wide as its words, for a row. */
  StudyText oneLine() {
    oneLine = true;
    return this;
  }

  /** Keeps it on one line that is no wider than this, in smaller letters where it must be. */
  StudyText within(int width) {
    within = width;
    return this;
  }

  private int letters() {
    int fitting = size;
    while (within > 0
        && fitting > StudyUi.BODY
        && getFontMetrics(StudyUi.font(text, strong, fitting)).stringWidth(text) > within) {
      fitting--;
    }
    return fitting;
  }

  void setText(String value) {
    setText(value, color);
  }

  void setText(String value, Color color) {
    if (value.equals(text) && color.equals(this.color)) return;
    text = value;
    this.color = color;
    describe(text);
    revalidate();
    repaint();
  }

  String text() {
    return text;
  }

  /** How far the text has come in, from 0 (not there) to 1. */
  void setShown(double value) {
    shown = value;
    repaint();
  }

  FontMetrics metrics() {
    return getFontMetrics(StudyUi.font(text, strong, letters()));
  }

  private int lineHeight() {
    return Math.round(size * (size >= StudyUi.TITLE ? 1.12f : 1.36f));
  }

  @Override
  public int heightFor(int width) {
    if (text.isEmpty()) return 0;
    return StudyUi.wrap(metrics(), text, width).size() * lineHeight();
  }

  @Override
  public Dimension getPreferredSize() {
    if (oneLine) return new Dimension(metrics().stringWidth(text) + 2, lineHeight());
    int width = getWidth() > 0 ? getWidth() : 300;
    return new Dimension(width, heightFor(width));
  }

  @Override
  protected void paintComponent(Graphics graphics) {
    if (shown <= 0) return;
    Graphics2D g = (Graphics2D) graphics.create();
    try {
      StudyUi.smooth(g);
      g.setFont(StudyUi.font(text, strong, letters()));
      FontMetrics metrics = metrics(); // the ones the height was made for
      g.setColor(shown >= 1 ? color : StudyUi.alpha(color, shown));
      List<String> lines = StudyUi.wrap(metrics, text, getWidth());
      float middle = lineHeight() / 2f;
      for (String line : lines) {
        g.drawString(line, 0, StudyUi.baseline(metrics, middle));
        middle += lineHeight();
      }
    } finally {
      g.dispose();
    }
  }
}
