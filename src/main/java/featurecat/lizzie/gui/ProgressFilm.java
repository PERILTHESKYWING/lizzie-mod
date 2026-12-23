package featurecat.lizzie.gui;

import featurecat.lizzie.progress.Month;
import featurecat.lizzie.progress.MyGame;
import featurecat.lizzie.progress.Seal;
import featurecat.lizzie.rating.SkillTrack;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Cursor;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.geom.Line2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.function.LongSupplier;
import javax.swing.JComponent;

/**
 * The film of a month, about a quarter of a minute: the mountains, every game as a stone, the best
 * game played again, the level's way up or down, and the seals. A click or any key ends it.
 */
final class ProgressFilm extends JComponent {
  private static final int BAR = 52;
  private static final int CUT = 320;

  /** One scene: how long it runs and what it shows at a moment of it. */
  private record Scene(int millis, Shot shot) {}

  private interface Shot {
    void paint(Graphics2D g, int w, int h, double ms);
  }

  private final ProgressTexts texts;
  private final Month month;
  private final ProgressBoard best;
  private final ProgressRidge ridge;
  private final Runnable knock;
  private final Runnable end;
  private final List<Scene> scenes = new ArrayList<>();
  private final List<Integer> knocks = new ArrayList<>();
  private final StudyMotion motion;
  private final int total;
  private double at;
  private int knocked;
  private boolean over;

  ProgressFilm(
      ProgressTexts texts,
      Month month,
      SkillTrack track,
      ProgressBoard best,
      Runnable knock,
      Runnable end,
      LongSupplier clock) {
    this.texts = texts;
    this.month = month;
    this.best = best;
    this.knock = knock;
    this.end = end;
    motion = new StudyMotion(clock);
    ridge = new ProgressRidge(track, month.month().atDay(1), month.month().atEndOfMonth());
    scenes.add(new Scene(3000, this::title));
    int games = month.games().size();
    int each = each();
    int start = length();
    for (int i = 0; i < games; i++) knocks.add(start + 500 + i * each);
    scenes.add(new Scene(500 + games * each + 1700, this::record));
    if (best != null && best.moves() > 0) scenes.add(new Scene(5200, this::replay));
    scenes.add(new Scene(4200, this::way));
    if (!month.seals().isEmpty()) {
      start = length();
      for (int i = 0; i < month.seals().size(); i++) knocks.add(start + 700 + i * 520);
      scenes.add(new Scene(700 + month.seals().size() * 520 + 1700, this::seals));
    }
    total = length();
    setCursor(Cursor.getPredefinedCursor(Cursor.HAND_CURSOR));
    addMouseListener(
        new MouseAdapter() {
          @Override
          public void mousePressed(MouseEvent e) {
            finish();
          }
        });
  }

  private int length() {
    int sum = 0;
    for (Scene s : scenes) sum += s.millis;
    return sum;
  }

  /** Time between two stones: many games go faster. */
  private int each() {
    return Math.max(45, Math.min(230, 3600 / Math.max(1, month.games().size())));
  }

  int total() {
    return total;
  }

  void start() {
    knocked = 0;
    motion.play(total, t -> at(t * total), this::finish);
  }

  /** Moves the film to a moment. */
  void at(double ms) {
    at = ms;
    int due = 0;
    for (int k : knocks) if (k <= ms) due++;
    if (due > knocked) {
      knocked = due;
      knock.run();
    }
    repaint();
  }

  void finish() {
    if (over) return;
    over = true;
    motion.stop();
    end.run();
  }

  @Override
  protected void paintComponent(Graphics graphics) {
    Graphics2D g = (Graphics2D) graphics.create();
    try {
      StudyUi.smooth(g);
      int w = getWidth();
      int h = getHeight();
      double from = 0;
      for (Scene s : scenes) {
        if (at < from + s.millis || s == scenes.get(scenes.size() - 1)) {
          double ms = Math.min(s.millis, at - from);
          s.shot.paint(g, w, h, ms);
          double dark =
              Math.max(1 - ms / CUT, (ms - (s.millis - CUT)) / CUT);
          if (dark > 0) {
            g.setColor(new Color(8, 7, 6, (int) (255 * Math.min(1, dark))));
            g.fillRect(0, 0, w, h);
          }
          break;
        }
        from += s.millis;
      }
      g.setColor(new Color(8, 7, 6));
      g.fillRect(0, 0, w, BAR);
      g.fillRect(0, h - BAR, w, BAR);
      ProgressStyle.right(
          g,
          texts.get("film.skip"),
          true,
          ProgressStyle.SMALL,
          ProgressStyle.MUTED,
          w - 26,
          BAR / 2.0 + 6);
    } finally {
      g.dispose();
    }
  }

  private static double ease(double ms, double from, double to) {
    double t = StudyMotion.part(ms, from, to);
    return t * t * (3 - 2 * t);
  }

  /** Words over a scene, coming up out of the dark. */
  private void caption(Graphics2D g, int w, int h, String big, String small, double shown) {
    if (shown <= 0) return;
    double y = h - BAR - (small.isEmpty() ? 40 : 68);
    ProgressStyle.centred(
        g, big, true, 44, StudyUi.alpha(ProgressStyle.TEXT, shown), w / 2.0, y + 8 * (1 - shown));
    if (!small.isEmpty()) {
      ProgressStyle.centred(
          g,
          small,
          false,
          24,
          StudyUi.alpha(ProgressStyle.TEXT, shown * 0.86),
          w / 2.0,
          y + 36 + 8 * (1 - shown));
    }
  }

  private void title(Graphics2D g, int w, int h, double ms) {
    double t = ms / 3000;
    // the camera drifts along the valley
    double zoom = 1.12 + 0.05 * t;
    ProgressStyle.cover(
        g,
        ProgressStyle.picture("peaks"),
        -(zoom - 1) * w * (0.2 + 0.6 * t),
        -(zoom - 1) * h * 0.4,
        w * zoom,
        h * zoom,
        0.5,
        0.7);
    double a = ease(ms, 500, 1300);
    ProgressStyle.centred(
        g,
        texts.monthName(month.month()),
        true,
        Math.min(120, w / 8),
        StudyUi.alpha(ProgressStyle.TEXT, a),
        w / 2.0,
        h * 0.36);
    ProgressStyle.centred(
        g,
        Integer.toString(month.month().getYear()),
        false,
        34,
        StudyUi.alpha(ProgressStyle.TEXT, a * 0.8),
        w / 2.0,
        h * 0.36 + 52);
  }

  /** Every game of the month as a stone on a line of the board: white won, black lost. */
  private void record(Graphics2D g, int w, int h, double ms) {
    BufferedImage wood = ProgressStyle.picture("plates");
    int strip = Math.max(8, wood.getWidth() / 5);
    ProgressStyle.cover(
        g,
        wood.getSubimage(Math.min(strip, wood.getWidth() - strip) + 3, 0, strip - 6,
            wood.getHeight() / 3),
        0,
        0,
        w,
        h,
        0.5,
        0.5);
    g.setColor(new Color(0x40, 0x22, 0x08, 120));
    g.fillRect(0, 0, w, h);
    int n = month.games().size();
    int perLine = Math.min(n, n <= 10 ? 10 : (int) Math.ceil(Math.sqrt(n * 3.2)));
    int lines = (n + perLine - 1) / perLine;
    double room = h - 2.0 * BAR - 130;
    double cell = Math.min((w - 120.0) / (perLine + 1), room / Math.max(1.6, lines + 0.4));
    double left = (w - cell * (perLine - 1)) / 2;
    double top = BAR + 20 + (room - cell * (lines - 1)) / 2;
    g.setColor(new Color(0x24, 0x15, 0x08));
    g.setStroke(new BasicStroke((float) Math.max(1.2, cell * 0.035)));
    for (double y = top - cell * 6; y < h + cell; y += cell) {
      g.draw(new Line2D.Double(0, y, w, y));
    }
    for (double x = left - cell * Math.ceil(left / cell); x < w + cell; x += cell) {
      g.draw(new Line2D.Double(x, 0, x, h));
    }
    int each = each();
    int won = 0;
    int down = 0;
    for (int i = 0; i < n; i++) {
      double t = StudyMotion.part(ms, 500 + i * each - 120, 500 + i * each);
      if (t <= 0) break;
      MyGame m = month.games().get(i);
      if (t >= 1) {
        down++;
        if (m.won()) won++;
      }
      double lift = (1 - t * t) * cell * 0.7;
      ProgressStyle.stone(
          g,
          left + i % perLine * cell - lift * 0.3,
          top + i / perLine * cell - lift,
          cell * 0.47 * (1 + 0.12 * (1 - t)),
          m.outcome() < 0);
    }
    g.setColor(new Color(8, 7, 6, 150));
    g.fill(new Rectangle2D.Double(0, h - BAR - 104, w, 104));
    if (down > 0) {
      caption(
          g,
          w,
          h - 2,
          texts.format("month.games", down, won),
          "",
          1);
    }
  }

  private void replay(Graphics2D g, int w, int h, double ms) {
    ProgressStyle.cover(g, ProgressStyle.picture("wall"), 0, 0, w, h, 0.5, 0.5);
    double t = StudyMotion.part(ms, 400, 3900);
    // fast through the opening, slower toward the end
    double played = 1 - Math.pow(1 - t, 1.7);
    int move = (int) Math.round(played * best.moves());
    double side = h - 2.0 * BAR - 36;
    double wide = Math.min(side, w * 0.52);
    double x = w * 0.07;
    double y = (h - wide) / 2;
    best.paint(g, x, y, wide, move);
    MyGame m = month.best();
    double tx = x + wide + 40;
    double room = w - tx - 30;
    double a = ease(ms, 700, 1300);
    double base = h / 2.0 - 40;
    ProgressStyle.fitted(
        g,
        texts.get("film.best"),
        false,
        24,
        StudyUi.alpha(ProgressStyle.TEXT, a * 0.86),
        tx,
        base,
        room);
    ProgressStyle.fitted(
        g,
        texts.level(m.shown()),
        true,
        54,
        StudyUi.alpha(ProgressStyle.TEXT, a),
        tx,
        base + 62,
        room);
    ProgressStyle.fitted(
        g,
        texts.format("against", m.opponent(), texts.day(m.day())),
        false,
        22,
        StudyUi.alpha(ProgressStyle.TEXT, a * 0.86),
        tx,
        base + 104,
        room);
    ProgressStyle.fitted(
        g,
        ProgressLevelPage.verdict(texts, m),
        true,
        22,
        StudyUi.alpha(
            m.won() ? ProgressStyle.UP : m.outcome() < 0 ? ProgressStyle.DOWN : ProgressStyle.MUTED,
            ease(ms, 3700, 4100)),
        tx,
        base + 138,
        room);
  }

  private void way(Graphics2D g, int w, int h, double ms) {
    ProgressStyle.cover(g, ProgressStyle.picture("ridges"), 0, 0, w, h, 0.4, 1);
    double t = ease(ms, 300, 2500);
    ridge.paint(
        g, texts, new Rectangle2D.Double(0, 0, w, h - BAR), h * 0.40, h * 0.74, t, null);
    double a = ease(ms, 2300, 2900);
    String line = ProgressMonthPage.sentence(texts, month);
    double y = BAR + 70;
    ProgressStyle.centred(
        g, line, true, 34, StudyUi.alpha(ProgressStyle.TEXT, a), w / 2.0, y + 8 * (1 - a));
  }

  private void seals(Graphics2D g, int w, int h, double ms) {
    ProgressStyle.cover(g, ProgressStyle.picture("paper"), 0, 0, w, h, 0.5, 0.5);
    List<Seal> all = month.seals();
    int per = Math.min(all.size(), 6);
    int lines = (all.size() + per - 1) / per;
    double size = Math.min(140, Math.min((w - 160.0) / per - 24, (h - 2.0 * BAR - 150) / lines - 20));
    double gap = size * 0.24;
    double left = (w - per * size - (per - 1) * gap) / 2;
    double top = (h - 60 - lines * size - (lines - 1) * gap) / 2;
    String name = "";
    for (int i = 0; i < all.size(); i++) {
      double t = (ms - (700 + i * 520)) / 160;
      if (t < 0) break;
      name = ProgressSealsPage.name(texts, all.get(i));
      double shake = t < 1 ? Math.sin(t * 20) * 3 * (1 - t) : 0;
      ProgressStyle.seal(
          g,
          all.get(i).characters,
          left + i % per * (size + gap) + shake,
          top + i / per * (size + gap),
          size,
          1);
    }
    ProgressStyle.centred(g, name, true, 34, ProgressStyle.BRUSH, w / 2.0, h - BAR - 34);
  }
}
