package featurecat.lizzie.gui;

import featurecat.lizzie.progress.Ledger;
import featurecat.lizzie.progress.Month;
import featurecat.lizzie.progress.MyGame;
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
 * The film of a month, about a quarter of a minute: the hills in their season, every game as a
 * stone, the best game played again, the level's way up or down, and the badges. A click or any key
 * ends it.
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

  /** The games with a winner, in the order they were played. */
  private final List<MyGame> decided = new ArrayList<>();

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
    ridge =
        new ProgressRidge(track, month.month().atDay(1), month.month().atEndOfMonth())
            .pines(ProgressRidge.won(month.games()));
    scenes.add(new Scene(3000, this::title));
    for (MyGame m : month.games()) if (m.outcome() != 0) decided.add(m);
    int games = decided.size();
    int each = each();
    int start = length();
    for (int i = 0; i < games; i++) knocks.add(start + 500 + i * each);
    if (games > 0) scenes.add(new Scene(500 + games * each + 1700, this::record));
    if (best != null && best.moves() > 0) scenes.add(new Scene(5200, this::replay));
    scenes.add(new Scene(4200, this::way));
    if (!month.earned().isEmpty()) {
      start = length();
      for (int i = 0; i < month.earned().size(); i++) knocks.add(start + 700 + i * 520);
      scenes.add(new Scene(700 + month.earned().size() * 520 + 1700, this::badges));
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
    return Math.max(45, Math.min(230, 3600 / Math.max(1, decided.size())));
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
          double dark = Math.max(1 - ms / CUT, (ms - (s.millis - CUT)) / CUT);
          if (dark > 0) {
            // from one scene to the next through white mist
            g.setColor(new Color(0xFB, 0xF7, 0xEA, (int) (255 * Math.min(1, dark))));
            g.fillRect(0, 0, w, h);
          }
          break;
        }
        from += s.millis;
      }
      g.setColor(ProgressStyle.SIDE);
      g.fillRect(0, 0, w, BAR);
      g.fillRect(0, h - BAR, w, BAR);
      ProgressStyle.right(
          g,
          texts.get("film.skip"),
          true,
          ProgressStyle.SMALL,
          ProgressStyle.SIDE_MUTED,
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

  private void title(Graphics2D g, int w, int h, double ms) {
    double t = ms / 3000;
    // the camera drifts along the valley
    double zoom = 1.12 + 0.05 * t;
    ProgressStyle.cover(
        g,
        ProgressStyle.picture(ProgressMonthPage.season(month.month().getMonthValue())),
        -(zoom - 1) * w * (0.2 + 0.6 * t),
        -(zoom - 1) * h * 0.4,
        w * zoom,
        h * zoom,
        0.5,
        0.6);
    double a = ease(ms, 500, 1300);
    ProgressStyle.centred(
        g,
        texts.monthName(month.month()),
        true,
        Math.min(120, w / 8),
        StudyUi.alpha(ProgressStyle.TEXT, a),
        w / 2.0,
        h * 0.29);
    ProgressStyle.centred(
        g,
        Integer.toString(month.month().getYear()),
        false,
        34,
        StudyUi.alpha(ProgressStyle.TEXT, a),
        w / 2.0,
        h * 0.29 + 52);
  }

  /**
   * Every game of the month as a stone of the colour the player had, one after the other: those won
   * on the upper lines, those lost on the lower ones.
   */
  private void record(Graphics2D g, int w, int h, double ms) {
    BufferedImage wood = ProgressStyle.picture("plates");
    int strip = Math.max(8, wood.getWidth() / 5);
    ProgressStyle.cover(
        g,
        wood.getSubimage(
            Math.min(strip, wood.getWidth() - strip) + 3, 0, strip - 6, wood.getHeight() / 3),
        0,
        0,
        w,
        h,
        0.5,
        0.5);
    g.setColor(new Color(0xE8, 0xB8, 0x66, 90));
    g.fillRect(0, 0, w, h);
    Rows rows = Rows.of(month.won(), month.lost(), w * 0.62, h - 2.0 * BAR - 60);
    double cell = rows.cell;
    double left = w * 0.31 + cell / 2;
    double top = (h - cell * (rows.lines() - 1)) / 2;
    g.setColor(new Color(0x24, 0x15, 0x08));
    g.setStroke(new BasicStroke((float) Math.max(1.2, cell * 0.035)));
    // the board begins with the stones; what is counted stands beside it on bare wood
    for (double y = top - cell * Math.ceil(top / cell); y < h + cell; y += cell) {
      g.draw(new Line2D.Double(left, y, w, y));
    }
    for (double x = left; x < w + cell; x += cell) g.draw(new Line2D.Double(x, 0, x, h));
    int each = each();
    int[] placed = new int[2];
    int[] down = new int[2];
    for (int i = 0; i < decided.size(); i++) {
      double t = StudyMotion.part(ms, 500 + i * each - 120, 500 + i * each);
      if (t <= 0) break;
      MyGame m = decided.get(i);
      int side = m.won() ? 0 : 1;
      int at = placed[side]++;
      if (t >= 1) down[side]++;
      double lift = (1 - t * t) * cell * 0.7;
      ProgressStyle.stone(
          g,
          left + at % rows.perLine * cell - lift * 0.3,
          top + (at / rows.perLine + (side == 0 ? 0 : rows.below())) * cell - lift,
          cell * 0.47 * (1 + 0.12 * (1 - t)),
          m.black());
    }
    double size = Math.min(54, w / 18.0);
    for (int side = 0; side < 2; side++) {
      if (down[side] == 0) continue;
      int first = side == 0 ? 0 : rows.below();
      int last = side == 0 ? rows.won - 1 : rows.lines() - 1;
      ProgressStyle.right(
          g,
          texts.format(side == 0 ? "won" : "lost", down[side]),
          true,
          (int) size,
          ProgressStyle.BRUSH,
          left - cell * 0.9,
          top + (first + last) / 2.0 * cell + size * 0.36);
    }
  }

  /**
   * How the stones of a month lie: the most room for each.
   *
   * @param won lines of won games, {@code lost} those of lost ones
   */
  record Rows(int perLine, int won, int lost, double cell) {
    static Rows of(int won, int lost, double width, double height) {
      Rows best = null;
      for (int per = 6; per <= 40; per++) {
        int up = (won + per - 1) / per;
        int down = (lost + per - 1) / per;
        int lines = up + down + (up > 0 && down > 0 ? 1 : 0);
        double cell = Math.min(92, Math.min(width / per, height / Math.max(1, lines)));
        if (best == null || cell > best.cell) best = new Rows(per, up, down, cell);
      }
      return best;
    }

    /** The first line of the lost games, one line under the won ones. */
    int below() {
      return won == 0 ? 0 : won + 1;
    }

    int lines() {
      return below() + lost;
    }
  }

  private void replay(Graphics2D g, int w, int h, double ms) {
    ProgressStyle.cover(g, ProgressStyle.picture("plaster"), 0, 0, w, h, 1, 0);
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
        g, texts.get("film.best"), false, 24, StudyUi.alpha(ProgressStyle.TEXT, a), tx, base, room);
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
        StudyUi.alpha(ProgressStyle.TEXT, a),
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
    ProgressStyle.cover(g, ProgressStyle.picture("hills"), 0, 0, w, h, 0.5, 0.4);
    double t = ease(ms, 300, 2500);
    ridge.paint(g, texts, new Rectangle2D.Double(0, 0, w, h - BAR), h * 0.40, h * 0.74, t, null);
    double a = ease(ms, 2300, 2900);
    String line = ProgressMonthPage.sentence(texts, month);
    double y = BAR + 70;
    ProgressStyle.centred(
        g, line, true, 34, StudyUi.alpha(ProgressStyle.TEXT, a), w / 2.0, y + 8 * (1 - a));
  }

  private void badges(Graphics2D g, int w, int h, double ms) {
    ProgressStyle.cover(g, ProgressStyle.picture("plaster"), 0, 0, w, h, 1, 0.2);
    List<Ledger.News> all = month.earned();
    int per = Math.min(all.size(), 6);
    int lines = (all.size() + per - 1) / per;
    double size =
        Math.min(190, Math.min((w - 160.0) / per / 1.3, ((h - 2.0 * BAR - 60) / lines - 26) / 1.3));
    double gap = size * 0.3;
    double left = (w - per * size - (per - 1) * gap) / 2;
    double line = size + gap + 26;
    double top = (h - lines * line + gap) / 2;
    for (int i = 0; i < all.size(); i++) {
      double t = (ms - (700 + i * 520)) / 160;
      if (t < 0) break;
      double grown = size * (t < 1 ? 1 + 0.9 * (1 - t * t) : 1);
      double off = (grown - size) / 2;
      ProgressPins.badge(
          g,
          all.get(i).feat(),
          left + i % per * (size + gap) - off,
          top + i / per * line - off,
          grown,
          size,
          Math.min(1, t * 3));
      ProgressStyle.centred(
          g,
          ProgressFeatsPage.name(texts, all.get(i).feat()),
          true,
          22,
          ProgressStyle.BRUSH,
          left + i % per * (size + gap) + size / 2,
          top + i / per * line + size + 32);
    }
  }
}
