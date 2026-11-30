package featurecat.lizzie.gui;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.geom.RoundRectangle2D;
import javax.swing.JComponent;
import javax.swing.JList;
import javax.swing.ListCellRenderer;

/**
 * A live game as a card: status pill and event on top, the two players below, and on the right the
 * move count, viewers and a black/white winrate bar.
 */
final class LiveMatchRenderer extends JComponent implements ListCellRenderer<LiveMatch> {
  static final int ROW_HEIGHT = 66;

  static final Color SURFACE = ExplorerTheme.SURFACE;
  static final Color DIVIDER = new Color(255, 255, 255, 18);
  static final Color SELECTED = new Color(0x1F, 0x5C, 0x50);
  static final Color TEXT = ExplorerTheme.TEXT;
  static final Color MUTED = ExplorerTheme.MUTED;
  static final Color LIVE = new Color(0xE5, 0x48, 0x4D);
  static final Color UPCOMING = new Color(0x3B, 0x82, 0xF6);
  static final Color FINISHED = new Color(0x6B, 0x70, 0x78);
  static final Color ACCENT = new Color(0x2D, 0xB3, 0x96);

  /** Pill texts: live, upcoming, finished. */
  private final String[] statusText;

  private final String movesPattern;
  private final String viewsPattern;
  private LiveMatch match;
  private boolean selected;

  LiveMatchRenderer(String[] statusText, String movesPattern, String viewsPattern) {
    this.statusText = statusText;
    this.movesPattern = movesPattern;
    this.viewsPattern = viewsPattern;
    setOpaque(true);
  }

  @Override
  public Component getListCellRendererComponent(
      JList<? extends LiveMatch> list,
      LiveMatch value,
      int index,
      boolean isSelected,
      boolean cellHasFocus) {
    match = value;
    selected = isSelected;
    setFont(list.getFont());
    return this;
  }

  @Override
  public Dimension getPreferredSize() {
    return new Dimension(560, ROW_HEIGHT);
  }

  @Override
  protected void paintComponent(Graphics g0) {
    Graphics2D g = (Graphics2D) g0.create();
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
    g.setRenderingHint(
        RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
    int w = getWidth();
    int h = getHeight();
    g.setColor(selected ? SELECTED : SURFACE);
    g.fillRect(0, 0, w, h);
    g.setColor(DIVIDER);
    g.fillRect(12, h - 1, w - 24, 1);
    if (match == null) {
      g.dispose();
      return;
    }
    if (match.pinned()) {
      g.setColor(ACCENT);
      g.fillRect(0, 10, 3, h - 20);
    }
    Font base = getFont();
    Font titleFont = base.deriveFont(Font.BOLD, base.getSize2D() + 1f);
    Font small = base.deriveFont(Font.PLAIN, base.getSize2D() - 1f);
    int left = 14;
    int right = w - 14;

    // Right column: counts on top, winrate bar below.
    int barWidth = 128;
    int columnLeft = right - barWidth;
    g.setFont(small);
    String counts = java.text.MessageFormat.format(movesPattern, match.moves());
    if (match.views() > 0) {
      counts +=
          "  \u00B7  "
              + java.text.MessageFormat.format(viewsPattern, LiveMatch.compact(match.views()));
    }
    FontMetrics sm = g.getFontMetrics();
    g.setColor(MUTED);
    g.drawString(counts, right - sm.stringWidth(counts), 25);
    if (match.hasWinrate()) paintWinrate(g, columnLeft, 38, barWidth, 14, match.blackWinrate());

    // Top line: status pill and event.
    int x = left;
    x = paintPill(g, small, x, 12, pillColor(match.status()), pillText(match)) + 10;
    g.setFont(titleFont);
    g.setColor(TEXT);
    String title = fit(g.getFontMetrics(), match.title(), columnLeft - 16 - x);
    g.drawString(title, x, 27);

    // Bottom line: the players, then the result when there is one.
    g.setFont(base);
    FontMetrics fm = g.getFontMetrics();
    int y = 51;
    int maxX = (match.hasWinrate() ? columnLeft : right) - 16;
    x = left;
    x = paintPlayer(g, fm, x, y, true, match.black(), match.blackCountry(), maxX);
    g.setColor(MUTED);
    g.drawString("vs", x + 8, y);
    x += 8 + fm.stringWidth("vs") + 8;
    x = paintPlayer(g, fm, x, y, false, match.white(), match.whiteCountry(), maxX);
    if (match.status() == LiveMatch.Status.FINISHED && !match.result().isEmpty()) {
      g.setFont(small);
      g.setColor(MUTED);
      String result = fit(g.getFontMetrics(), "  " + match.result(), maxX - x);
      g.drawString(result, x, y);
    }
    g.dispose();
  }

  private int paintPlayer(
      Graphics2D g,
      FontMetrics fm,
      int x,
      int baseline,
      boolean black,
      String name,
      String country,
      int maxX) {
    int d = fm.getAscent() - 3;
    int top = baseline - d;
    Ellipse2D stone = new Ellipse2D.Double(x, top, d, d);
    // Shaded like a stone, so the black one reads on the dark card too.
    g.setPaint(
        new java.awt.RadialGradientPaint(
            (float) (x + d * 0.35),
            (float) (top + d * 0.3),
            d * 0.8f,
            new float[] {0f, 1f},
            black
                ? new Color[] {new Color(0x6A, 0x6A, 0x6A), new Color(0x0C, 0x0C, 0x0C)}
                : new Color[] {Color.WHITE, new Color(0xC8, 0xC8, 0xC8)}));
    g.fill(stone);
    g.setStroke(new BasicStroke(1f));
    g.setColor(black ? new Color(0x9A, 0x9A, 0x9A, 140) : new Color(0x70, 0x70, 0x70, 140));
    g.draw(stone);
    x += d + 6;
    String label = country.isEmpty() ? name : name + " · " + country;
    label = fit(fm, label, Math.max(40, (maxX - x) / (black ? 2 : 1)));
    g.setColor(TEXT);
    g.drawString(label, x, baseline);
    return x + fm.stringWidth(label);
  }

  /** Black's share of a bar, white's the rest, with black's percentage on it. */
  static void paintWinrate(Graphics2D g, int x, int y, int w, int h, double blackPercent) {
    RoundRectangle2D track = new RoundRectangle2D.Double(x, y, w, h, h, h);
    g.setColor(new Color(0xEE, 0xEE, 0xEE));
    g.fill(track);
    int bw = (int) Math.round(w * Math.max(0, Math.min(100, blackPercent)) / 100.0);
    java.awt.Shape clip = g.getClip();
    g.clip(track);
    g.setColor(new Color(0x1C, 0x1C, 0x1C));
    g.fillRect(x, y, bw, h);
    g.setClip(clip);
    g.setColor(new Color(0x80, 0x80, 0x80));
    g.draw(track);
    Font f = g.getFont().deriveFont(Font.BOLD, Math.max(9f, h - 3f));
    g.setFont(f);
    String text = String.format(java.util.Locale.ROOT, "%.1f%%", blackPercent);
    FontMetrics fm = g.getFontMetrics();
    int tx = blackPercent >= 50 ? x + 6 : x + w - 6 - fm.stringWidth(text);
    g.setColor(blackPercent >= 50 ? Color.WHITE : new Color(0x1C, 0x1C, 0x1C));
    g.drawString(text, tx, y + (h + fm.getAscent() - fm.getDescent()) / 2);
  }

  private int paintPill(Graphics2D g, Font font, int x, int y, Color color, String text) {
    g.setFont(font.deriveFont(Font.BOLD));
    FontMetrics fm = g.getFontMetrics();
    boolean live = match.status() == LiveMatch.Status.LIVE;
    int dot = live ? 8 : 0;
    int w = fm.stringWidth(text) + 16 + dot;
    int h = 19;
    g.setColor(color);
    g.fill(new RoundRectangle2D.Double(x, y, w, h, h, h));
    int tx = x + 8;
    if (live) {
      g.setColor(Color.WHITE);
      g.fill(new Ellipse2D.Double(tx, y + h / 2.0 - 2.5, 5, 5));
      tx += dot;
    }
    g.setColor(Color.WHITE);
    g.drawString(text, tx, y + (h + fm.getAscent() - fm.getDescent()) / 2);
    return x + w;
  }

  static Color pillColor(LiveMatch.Status status) {
    return switch (status) {
      case LIVE -> LIVE;
      case UPCOMING -> UPCOMING;
      default -> FINISHED;
    };
  }

  String pillText(LiveMatch m) {
    return switch (m.status()) {
      case LIVE -> statusText[0];
      case UPCOMING -> m.when().isEmpty() ? statusText[1] : statusText[1] + " " + m.when();
      case FINISHED -> statusText[2];
      default -> "?";
    };
  }

  /** {@code s}, cut short with an ellipsis to fit {@code width}. */
  static String fit(FontMetrics fm, String s, int width) {
    if (fm.stringWidth(s) <= width) return s;
    String dots = "…";
    int end = s.length();
    while (end > 0 && fm.stringWidth(s.substring(0, end) + dots) > width) end--;
    return end <= 0 ? dots : s.substring(0, end) + dots;
  }
}
