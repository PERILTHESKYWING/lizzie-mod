package featurecat.lizzie.gui;

import featurecat.lizzie.rating.PlayerRatings;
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
import java.text.MessageFormat;
import java.util.Locale;
import java.util.function.Function;
import javax.swing.JComponent;
import javax.swing.JList;
import javax.swing.ListCellRenderer;

/**
 * The player list of the strength window: name and level on top, games and margin below, and a slim
 * bar from 15 kyu to AI with the player's usual range and their level on it.
 */
final class PlayerStrengthRows extends JComponent
    implements ListCellRenderer<PlayerRatings.Player> {
  static final int HEIGHT = 58;
  static final Color ACCENT = CandidateTableStyle.SELECTED_TEXT;
  static final Color SELECTED = new Color(0x2F, 0x6B, 0x5E);

  /** The bar's ends on the rank scale: 15 kyu and AI. */
  static final double LOWEST = -13;

  static final double HIGHEST = 12;

  private final Function<String, String> text;
  private PlayerRatings.Player player;
  private boolean selected;
  private boolean odd;

  PlayerStrengthRows(Function<String, String> text) {
    this.text = text;
    setPreferredSize(new Dimension(280, HEIGHT));
  }

  /** "6.2d", "3.4k", "10.3 Pro", "AI": the level in a few characters. */
  static String shortRank(double v, Function<String, String> text) {
    if (!Double.isFinite(v)) return "–";
    if (v >= 12) return text.apply("rating.aiShort");
    if (v >= 11) return MessageFormat.format(text.apply("rating.topProShort"), one(v));
    if (v >= 10) return MessageFormat.format(text.apply("rating.proShort"), one(v));
    if (v >= 1) return MessageFormat.format(text.apply("rating.danShort"), one(v));
    // Go has no 0 dan: just below 1 dan is 1 kyu.
    return MessageFormat.format(text.apply("rating.kyuShort"), one(Math.max(1, 2 - v)));
  }

  static String one(double v) {
    return String.format(Locale.ROOT, "%.1f", v);
  }

  /** Where a level sits on the bar, 0 at 15 kyu and 1 at AI. */
  static double position(double v) {
    return Math.max(0, Math.min(1, (v - LOWEST) / (HIGHEST - LOWEST)));
  }

  @Override
  public Component getListCellRendererComponent(
      JList<? extends PlayerRatings.Player> list,
      PlayerRatings.Player value,
      int index,
      boolean isSelected,
      boolean cellHasFocus) {
    player = value;
    selected = isSelected;
    odd = index % 2 == 1;
    return this;
  }

  @Override
  protected void paintComponent(Graphics graphics) {
    Graphics2D g = (Graphics2D) graphics.create();
    try {
      g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      g.setRenderingHint(
          RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
      int w = getWidth();
      g.setColor(selected ? SELECTED : odd ? ExplorerTheme.SURFACE_ALT : ExplorerTheme.SURFACE);
      g.fillRect(0, 0, w, getHeight());
      if (player == null) return;
      Font base = getFont() == null ? new Font(Font.DIALOG, Font.PLAIN, 12) : getFont();
      Font levelFont = base.deriveFont(Font.BOLD, 16f);
      g.setFont(levelFont);
      String level = shortRank(player.strength(), text);
      int levelWidth = g.getFontMetrics().stringWidth(level);
      g.setColor(selected ? Color.WHITE : ACCENT);
      g.drawString(level, w - 12 - levelWidth, 22);
      g.setFont(base.deriveFont(Font.BOLD, 14f));
      g.setColor(ExplorerTheme.TEXT);
      g.drawString(clip(player.name(), g.getFontMetrics(), w - 36 - levelWidth), 12, 21);

      g.setFont(base.deriveFont(Font.PLAIN, 12.5f));
      g.setColor(selected ? new Color(0xDD, 0xF1, 0xEC) : ExplorerTheme.MUTED);
      String detail = MessageFormat.format(text.apply("rating.games"), player.games().size());
      if (player.names().size() > 1) {
        detail +=
            " · " + MessageFormat.format(text.apply("rating.moreNames"), player.names().size());
      }
      if (!player.declared().isEmpty()) {
        detail +=
            " · " + MessageFormat.format(text.apply("rating.declaredShort"), player.declared());
      }
      String margin =
          Double.isFinite(player.margin()) ? "± " + one(player.margin()) : text.apply("rating.few");
      int marginWidth = g.getFontMetrics().stringWidth(margin);
      g.drawString(margin, w - 12 - marginWidth, 39);
      g.drawString(clip(detail, g.getFontMetrics(), w - 36 - marginWidth), 12, 39);

      paintBar(g, 12, 47, w - 24);
    } finally {
      g.dispose();
    }
  }

  private void paintBar(Graphics2D g, int x, int y, int width) {
    g.setColor(selected ? new Color(255, 255, 255, 50) : ExplorerTheme.TRACK);
    g.fill(new RoundRectangle2D.Double(x, y, width, 4, 4, 4));
    if (Double.isFinite(player.low()) && Double.isFinite(player.high())) {
      double a = x + width * position(player.low());
      double b = x + width * position(player.high());
      g.setColor(selected ? new Color(255, 255, 255, 140) : new Color(0x8A, 0x93, 0x9E));
      g.fill(new RoundRectangle2D.Double(a, y, Math.max(4, b - a), 4, 4, 4));
    }
    if (Double.isFinite(player.strength())) {
      double c = x + width * position(player.strength());
      g.setColor(selected ? Color.WHITE : ACCENT);
      g.fill(new Ellipse2D.Double(c - 4, y - 2, 8, 8));
      g.setStroke(new BasicStroke(1.5f));
      g.setColor(selected ? SELECTED : ExplorerTheme.SURFACE);
      g.draw(new Ellipse2D.Double(c - 4, y - 2, 8, 8));
    }
  }

  static String clip(String s, FontMetrics fm, int width) {
    if (fm.stringWidth(s) <= width) return s;
    String dots = "…";
    int end = s.length();
    while (end > 0 && fm.stringWidth(s.substring(0, end) + dots) > width) end--;
    return s.substring(0, end) + dots;
  }
}
