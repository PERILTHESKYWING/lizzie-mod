package featurecat.lizzie.gui;

import featurecat.lizzie.rating.PlayerRatings;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.text.MessageFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Function;
import javax.swing.JComponent;
import javax.swing.ToolTipManager;

/**
 * One player's level game by game, oldest left: a dot per game (filled for a win, hollow for a
 * loss), the average of the last ten games as a line, and the player's strength as a dashed line.
 * Hovering a dot names the game; clicking it picks the game in the list below.
 */
final class PlayerStrengthChart extends JComponent {
  static final int WINDOW = 10;
  private static final int LEFT = 64;
  private static final int RIGHT = 14;
  private static final int TOP = 30;
  private static final int BOTTOM = 38;

  private final Function<String, String> text;
  private List<PlayerRatings.Performance> games = List.of();
  private double strength = Double.NaN;
  private int hover = -1;
  private int picked = -1;
  private Consumer<PlayerRatings.Performance> onPick = p -> {};

  PlayerStrengthChart(Function<String, String> text) {
    this.text = text;
    setPreferredSize(new Dimension(520, 210));
    setOpaque(true);
    setBackground(ExplorerTheme.SURFACE);
    ToolTipManager.sharedInstance().registerComponent(this);
    MouseAdapter mouse =
        new MouseAdapter() {
          @Override
          public void mouseMoved(MouseEvent e) {
            int at = gameAt(e.getX(), e.getY());
            if (at != hover) {
              hover = at;
              repaint();
            }
          }

          @Override
          public void mouseExited(MouseEvent e) {
            hover = -1;
            repaint();
          }

          @Override
          public void mouseClicked(MouseEvent e) {
            int at = gameAt(e.getX(), e.getY());
            if (at >= 0) {
              picked = at;
              repaint();
              onPick.accept(games.get(at));
            }
          }
        };
    addMouseListener(mouse);
    addMouseMotionListener(mouse);
  }

  void onPick(Consumer<PlayerRatings.Performance> pick) {
    onPick = pick;
  }

  /** Shows a player's games, oldest first. */
  void show(PlayerRatings.Player player) {
    games = player == null ? List.of() : player.games();
    strength = player == null ? Double.NaN : player.strength();
    hover = -1;
    picked = -1;
    repaint();
  }

  /** Marks the game picked in the list. */
  void pick(PlayerRatings.Performance p) {
    picked = games.indexOf(p);
    repaint();
  }

  /** The mean of each game's last {@link #WINDOW} levels (fewer at the start). */
  static List<Double> movingAverage(List<Double> levels) {
    List<Double> out = new ArrayList<>();
    double sum = 0;
    for (int i = 0; i < levels.size(); i++) {
      sum += levels.get(i);
      if (i >= WINDOW) sum -= levels.get(i - WINDOW);
      out.add(sum / Math.min(i + 1, WINDOW));
    }
    return out;
  }

  /** The rank range shown: the games' levels with a little room, at least three ranks tall. */
  double[] range() {
    double lo = Double.POSITIVE_INFINITY;
    double hi = Double.NEGATIVE_INFINITY;
    for (PlayerRatings.Performance p : games) {
      lo = Math.min(lo, p.rank());
      hi = Math.max(hi, p.rank());
    }
    if (games.isEmpty()) return new double[] {0, 9};
    lo = Math.floor(lo - 0.3);
    hi = Math.ceil(hi + 0.3);
    while (hi - lo < 3) {
      hi++;
      lo--;
    }
    return new double[] {Math.max(PlayerStrengthRows.LOWEST - 1, lo), Math.min(12.5, hi)};
  }

  private double x(int i) {
    int width = getWidth() - LEFT - RIGHT;
    return games.size() == 1 ? LEFT + width / 2.0 : LEFT + width * i / (games.size() - 1.0);
  }

  private double y(double level, double[] range) {
    int height = getHeight() - TOP - BOTTOM;
    return TOP + height * (range[1] - level) / (range[1] - range[0]);
  }

  int gameAt(int mx, int my) {
    double[] range = range();
    int best = -1;
    double bestDistance = 9 * 9;
    for (int i = 0; i < games.size(); i++) {
      double dx = x(i) - mx;
      double dy = y(games.get(i).rank(), range) - my;
      double d = dx * dx + dy * dy;
      if (d < bestDistance) {
        bestDistance = d;
        best = i;
      }
    }
    return best;
  }

  @Override
  public String getToolTipText(MouseEvent e) {
    int at = gameAt(e.getX(), e.getY());
    if (at < 0) return null;
    PlayerRatings.Performance p = games.get(at);
    return MessageFormat.format(
        text.apply("rating.chartTip"),
        p.game().date().isEmpty() ? "?" : p.game().date(),
        p.opponent(),
        PlayerStrengthRows.shortRank(p.rank(), text),
        PlayerStrengthWindow.resultText(p.outcome(), text));
  }

  @Override
  protected void paintComponent(Graphics graphics) {
    Graphics2D g = (Graphics2D) graphics.create();
    try {
      g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
      g.setRenderingHint(
          RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
      g.setColor(getBackground());
      g.fillRect(0, 0, getWidth(), getHeight());
      Font base = getFont() == null ? new Font(Font.DIALOG, Font.PLAIN, 12) : getFont();
      g.setFont(base.deriveFont(Font.BOLD, 13.5f));
      g.setColor(ExplorerTheme.TEXT);
      g.drawString(text.apply("rating.chartTitle"), LEFT, 19);
      paintLegend(g, base);
      if (games.isEmpty()) return;
      double[] range = range();
      paintGrid(g, base, range);
      List<Double> levels = new ArrayList<>();
      for (PlayerRatings.Performance p : games) levels.add(p.rank());
      if (Double.isFinite(strength)) {
        g.setColor(new Color(0x6F, 0xD3, 0xC0, 120));
        g.setStroke(
            new BasicStroke(
                1f, BasicStroke.CAP_BUTT, BasicStroke.JOIN_MITER, 10f, new float[] {5f, 4f}, 0f));
        double sy = y(strength, range);
        g.draw(new Line2D.Double(LEFT, sy, getWidth() - RIGHT, sy));
      }
      if (games.size() >= 3) {
        Path2D line = new Path2D.Double();
        List<Double> average = movingAverage(levels);
        for (int i = 0; i < average.size(); i++) {
          if (i == 0) line.moveTo(x(i), y(average.get(i), range));
          else line.lineTo(x(i), y(average.get(i), range));
        }
        g.setColor(ExplorerTheme.TEXT);
        g.setStroke(new BasicStroke(2f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(line);
      }
      double r = games.size() > 120 ? 2.5 : 3.5;
      g.setStroke(new BasicStroke(1.5f));
      for (int i = 0; i < games.size(); i++) {
        PlayerRatings.Performance p = games.get(i);
        double cx = x(i);
        double cy = y(p.rank(), range);
        double radius = i == hover || i == picked ? r + 2 : r;
        Ellipse2D dot = new Ellipse2D.Double(cx - radius, cy - radius, radius * 2, radius * 2);
        Color color = p.outcome() == 0 ? ExplorerTheme.MUTED : PlayerStrengthRows.ACCENT;
        if (p.outcome() > 0) {
          g.setColor(color);
          g.fill(dot);
        } else {
          g.setColor(ExplorerTheme.SURFACE);
          g.fill(dot);
          g.setColor(p.outcome() < 0 ? new Color(0xFF, 0x8A, 0x80) : color);
          g.draw(dot);
        }
        if (i == picked) {
          g.setColor(Color.WHITE);
          g.draw(
              new Ellipse2D.Double(
                  cx - radius - 2, cy - radius - 2, radius * 2 + 4, radius * 2 + 4));
        }
      }
    } finally {
      g.dispose();
    }
  }

  private void paintGrid(Graphics2D g, Font base, double[] range) {
    g.setFont(base.deriveFont(Font.PLAIN, 12.5f));
    FontMetrics fm = g.getFontMetrics();
    int span = (int) Math.round(range[1] - range[0]);
    int step = span > 12 ? 3 : span > 6 ? 2 : 1;
    for (int level = (int) Math.ceil(range[0]); level <= range[1]; level++) {
      if (Math.floorMod(level, step) != 0) continue;
      double gy = y(level, range);
      g.setColor(ExplorerTheme.BORDER);
      g.setStroke(new BasicStroke(1f));
      g.draw(new Line2D.Double(LEFT, gy, getWidth() - RIGHT, gy));
      String label = gridLabel(level);
      g.setColor(ExplorerTheme.MUTED);
      g.drawString(label, LEFT - 8 - fm.stringWidth(label), (int) gy + fm.getAscent() / 2 - 1);
    }
    g.setColor(ExplorerTheme.MUTED);
    String first = games.get(0).game().date();
    String last = games.get(games.size() - 1).game().date();
    int base0 = getHeight() - 9;
    if (!first.isEmpty()) g.drawString(first, LEFT, base0);
    if (!last.isEmpty() && games.size() > 1) {
      g.drawString(last, getWidth() - RIGHT - fm.stringWidth(last), base0);
    }
  }

  /** Whole ranks on the axis: "5d", "3k", "Pro", "AI". */
  private String gridLabel(int level) {
    if (level >= 12) return text.apply("rating.aiShort");
    if (level == 11) return text.apply("rating.topProAxis");
    if (level == 10) return text.apply("rating.proAxis");
    String s = PlayerStrengthRows.shortRank(level, text);
    return s.replace(".0", "");
  }

  private void paintLegend(Graphics2D g, Font base) {
    g.setFont(base.deriveFont(Font.PLAIN, 12.5f));
    FontMetrics fm = g.getFontMetrics();
    String won = text.apply("rating.won");
    String lost = text.apply("rating.lost");
    String average = text.apply("rating.chartAverage");
    int x = getWidth() - RIGHT - fm.stringWidth(average);
    g.setColor(ExplorerTheme.MUTED);
    g.drawString(average, x, 19);
    g.setColor(ExplorerTheme.TEXT);
    g.setStroke(new BasicStroke(2f));
    g.draw(new Line2D.Double(x - 22, 14, x - 6, 14));
    x -= 34 + fm.stringWidth(lost);
    g.setColor(ExplorerTheme.MUTED);
    g.drawString(lost, x, 19);
    g.setStroke(new BasicStroke(1.5f));
    g.setColor(new Color(0xFF, 0x8A, 0x80));
    g.draw(new Ellipse2D.Double(x - 13, 10, 8, 8));
    x -= 22 + fm.stringWidth(won);
    g.setColor(ExplorerTheme.MUTED);
    g.drawString(won, x, 19);
    g.setColor(PlayerStrengthRows.ACCENT);
    g.fill(new Ellipse2D.Double(x - 13, 10, 8, 8));
  }
}
