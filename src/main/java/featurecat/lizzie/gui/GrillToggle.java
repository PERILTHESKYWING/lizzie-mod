package featurecat.lizzie.gui;

import java.awt.Cursor;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.util.function.Consumer;
import java.util.function.LongSupplier;
import javax.swing.JButton;
import javax.swing.Timer;

/**
 * One switch of Grill Me's settings: a dark row with a big label and a sliding switch. The whole
 * row is the button; it never takes keyboard focus.
 */
final class GrillToggle extends JButton {
  static final int HEIGHT = 66;
  private static final long SLIDE_MILLIS = 160;

  /** The switch's groove while off. */
  private static final java.awt.Color OFF = new java.awt.Color(84, 101, 91);

  private final LongSupplier clock;
  private final Timer timer;
  private Consumer<Boolean> onChange = value -> {};
  private boolean on;
  private long changedAt = -1;

  GrillToggle(LongSupplier clock) {
    this.clock = clock;
    timer = new Timer(16, event -> step());
    setFocusable(false);
    setContentAreaFilled(false);
    setBorderPainted(false);
    setFocusPainted(false);
    setOpaque(false);
    setRolloverEnabled(true);
    setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
    addActionListener(event -> set(!on, true));
  }

  void onChange(Consumer<Boolean> listener) {
    onChange = listener;
  }

  boolean isOn() {
    return on;
  }

  /** Sets the switch; {@code byPlayer} slides it and reports the change. */
  void set(boolean value, boolean byPlayer) {
    if (value == on) {
      return;
    }
    on = value;
    getAccessibleContext().setAccessibleDescription(on ? "on" : "off");
    if (byPlayer) {
      changedAt = clock.getAsLong();
      timer.start();
      onChange.accept(value);
    }
    repaint();
  }

  private void step() {
    if (clock.getAsLong() - changedAt >= SLIDE_MILLIS) {
      timer.stop();
      changedAt = -1;
    }
    repaint();
  }

  /** Where the knob is, from 0 (off) to 1 (on). */
  double knob() {
    double t =
        changedAt < 0
            ? 1
            : GrillMeStyle.easeOut((clock.getAsLong() - changedAt) / (double) SLIDE_MILLIS);
    return on ? t : 1 - t;
  }

  @Override
  protected void paintComponent(Graphics graphics) {
    Graphics2D g = (Graphics2D) graphics.create();
    try {
      GrillMeStyle.smooth(g);
      boolean hover = getModel().isRollover();
      int w = getWidth();
      int h = getHeight();
      GrillMeStyle.paintCard(g, 0, 0, w, h, hover ? GrillMeStyle.CARD_HOVER : GrillMeStyle.CARD);
      String label = getText() == null ? "" : getText();
      int switchWidth = 58;
      int switchHeight = 32;
      int room = w - 20 - switchWidth - 32;
      int size = 21;
      Font font = GrillMeStyle.font(label, Font.BOLD, size);
      while (size > 16 && g.getFontMetrics(font).stringWidth(label) > room) {
        font = GrillMeStyle.font(label, Font.BOLD, --size);
      }
      g.setFont(font);
      FontMetrics metrics = g.getFontMetrics();
      int cy = h / 2;
      g.setColor(GrillMeStyle.TEXT);
      g.drawString(
          GrillChoiceCard.fit(label, metrics, room),
          20,
          cy + (metrics.getAscent() - metrics.getDescent()) / 2);
      int sx = w - 20 - switchWidth;
      int sy = cy - switchHeight / 2;
      double t = knob();
      g.setColor(mix(OFF, GrillMeStyle.JADE_HOVER, t));
      g.fillRoundRect(sx, sy, switchWidth, switchHeight, switchHeight, switchHeight);
      int knob = switchHeight - 8;
      int kx = (int) Math.round(sx + 4 + (switchWidth - 8 - knob) * t);
      g.setColor(mix(GrillMeStyle.MUTED, GrillMeStyle.TEXT, t));
      g.fillOval(kx, sy + 4, knob, knob);
    } finally {
      g.dispose();
    }
  }

  private static java.awt.Color mix(java.awt.Color a, java.awt.Color b, double t) {
    double u = Math.max(0, Math.min(1, t));
    return new java.awt.Color(
        (int) Math.round(a.getRed() + (b.getRed() - a.getRed()) * u),
        (int) Math.round(a.getGreen() + (b.getGreen() - a.getGreen()) * u),
        (int) Math.round(a.getBlue() + (b.getBlue() - a.getBlue()) * u));
  }
}
