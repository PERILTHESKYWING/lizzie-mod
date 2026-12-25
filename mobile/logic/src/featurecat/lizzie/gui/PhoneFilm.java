package featurecat.lizzie.gui;

import featurecat.lizzie.progress.Ledger;
import featurecat.lizzie.progress.Month;
import featurecat.lizzie.progress.MyGame;
import featurecat.lizzie.rating.SkillTrack;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Line2D;
import java.awt.geom.Rectangle2D;
import java.awt.image.BufferedImage;
import java.util.List;

/** The film of a month on a screen that is higher than wide. */
final class PhoneFilm extends ProgressFilm {
  private static final int SIDE = 20;

  PhoneFilm(
      ProgressTexts texts,
      Month month,
      SkillTrack track,
      ProgressBoard best,
      Runnable knock,
      Runnable end) {
    super(texts, month, track, best, knock, end, () -> System.nanoTime() / 1_000_000);
  }

  /** The won games on the upper half of the board, the lost ones below, each with its count. */
  @Override
  void record(Graphics2D g, int w, int h, double ms) {
    BufferedImage wood = ProgressStyle.picture("plates");
    int strip = Math.max(8, wood.getWidth() / 5);
    BufferedImage one =
        wood.getSubimage(
            Math.min(strip, wood.getWidth() - strip) + 3, 0, strip - 6, wood.getHeight() / 2);
    ProgressStyle.cover(g, one, 0, 0, w, h, 0.5, 0.5);
    g.setColor(new Color(0xE8, 0xB8, 0x66, 90));
    g.fillRect(0, 0, w, h);
    int size = 40;
    Rows rows = Rows.of(month.won(), month.lost(), w - 2.0 * SIDE, h - 2.0 * BAR - 2 * size - 90);
    double cell = Math.min(54, rows.cell());
    double wide = (rows.perLine() - 1) * cell;
    double left = (w - wide) / 2;
    double won = rows.won() * cell;
    double lost = rows.lost() * cell;
    double top = (h - won - lost - 2 * size - 60) / 2;
    int each = each();
    int[] placed = new int[2];
    int[] down = new int[2];
    g.setColor(new Color(0x24, 0x15, 0x08));
    g.setStroke(new BasicStroke((float) Math.max(1.2, cell * 0.035)));
    for (int side = 0; side < 2; side++) {
      double from = side == 0 ? top + size + 14 : top + won + 2 * size + 60;
      int lines = side == 0 ? rows.won() : rows.lost();
      for (int i = 0; i < lines; i++) {
        double y = from + (i + 0.5) * cell;
        g.draw(new Line2D.Double(0, y, w, y));
      }
      if (lines == 0) continue;
      for (int i = 0; i < rows.perLine(); i++) {
        double x = left + i * cell;
        g.draw(new Line2D.Double(x, from, x, from + lines * cell));
      }
    }
    for (int i = 0; i < decided.size(); i++) {
      double t = StudyMotion.part(ms, 500 + i * each - 120, 500 + i * each);
      if (t <= 0) break;
      MyGame m = decided.get(i);
      int side = m.won() ? 0 : 1;
      int at = placed[side]++;
      if (t >= 1) down[side]++;
      double from = side == 0 ? top + size + 14 : top + won + 2 * size + 60;
      double lift = (1 - t * t) * cell * 0.7;
      ProgressStyle.stone(
          g,
          left + at % rows.perLine() * cell - lift * 0.3,
          from + (at / rows.perLine() + 0.5) * cell - lift,
          cell * 0.47 * (1 + 0.12 * (1 - t)),
          m.black());
    }
    for (int side = 0; side < 2; side++) {
      if (down[side] == 0) continue;
      String words = texts.format(side == 0 ? "won" : "lost", down[side]);
      double y = side == 0 ? top + size - 4 : top + won + 2 * size + 42;
      ProgressStyle.centred(g, words, true, size, ProgressStyle.BRUSH, w / 2.0, y);
    }
  }

  @Override
  void replay(Graphics2D g, int w, int h, double ms) {
    ProgressStyle.cover(g, ProgressStyle.picture("plaster"), 0, 0, w, h, 1, 0);
    double t = StudyMotion.part(ms, 400, 3900);
    double played = 1 - Math.pow(1 - t, 1.7);
    double side = Math.min(w - 2.0 * SIDE, h - 2.0 * BAR - 220);
    double y = (h - side - 170) / 2;
    double x = (w - side) / 2;
    best.paint(g, x, y, side, (int) Math.round(played * best.moves()));
    MyGame m = month.best();
    double a = ease(ms, 700, 1300);
    Color ink = StudyUi.alpha(ProgressStyle.TEXT, a);
    double base = y + side + 44;
    double room = w - 2.0 * SIDE;
    ProgressStyle.fitted(g, texts.get("film.best"), false, 22, ink, SIDE, base, room);
    ProgressStyle.fitted(g, texts.level(m.shown()), true, 46, ink, SIDE, base + 50, room);
    String against = texts.format("against", m.opponent(), texts.day(m.day()));
    ProgressStyle.fitted(g, against, false, 20, ink, SIDE, base + 84, room);
    Color end =
        m.won() ? ProgressStyle.UP : m.outcome() < 0 ? ProgressStyle.DOWN : ProgressStyle.MUTED;
    Color last = StudyUi.alpha(end, ease(ms, 3700, 4100));
    ProgressStyle.fitted(
        g, ProgressLevelPage.verdict(texts, m), true, 20, last, SIDE, base + 114, room);
  }

  @Override
  void way(Graphics2D g, int w, int h, double ms) {
    ProgressStyle.cover(g, ProgressStyle.picture("hills"), 0, 0, w, h, 0.5, 0.4);
    double t = ease(ms, 300, 2500);
    Rectangle2D area = new Rectangle2D.Double(0, 0, w, h - BAR);
    ridge.paint(g, texts, area, h * 0.46, h * 0.74, t, null);
    double a = ease(ms, 2300, 2900);
    Color ink = StudyUi.alpha(ProgressStyle.TEXT, a);
    String line = ProgressMonthPage.sentence(texts, month);
    double y = BAR + 56 + 8 * (1 - a);
    ProgressStyle.lines(g, line, true, 28, ink, SIDE, y, w - 2.0 * SIDE);
  }

  @Override
  void badges(Graphics2D g, int w, int h, double ms) {
    ProgressStyle.cover(g, ProgressStyle.picture("plaster"), 0, 0, w, h, 1, 0.2);
    List<Ledger.News> all = month.earned();
    int per = all.size() > 8 ? 3 : Math.min(2, all.size());
    int lines = (all.size() + per - 1) / per;
    double each = (w - 2.0 * SIDE) / per;
    double line = Math.min(each + 34, (h - 2.0 * BAR - 30) / lines);
    double size = Math.min(150, Math.min(each - 14, line - 40));
    double top = (h - lines * line) / 2;
    for (int i = 0; i < all.size(); i++) {
      double t = (ms - (700 + i * 520)) / 160;
      if (t < 0) break;
      double grown = size * (t < 1 ? 1 + 0.9 * (1 - t * t) : 1);
      int row = i / per;
      int here = row == lines - 1 ? all.size() - row * per : per;
      double cx = w / 2.0 + (i % per - (here - 1) / 2.0) * each;
      double cy = top + row * line + size / 2;
      ProgressPins.badge(
          g, all.get(i).feat(), cx - grown / 2, cy - grown / 2, grown, size, Math.min(1, t * 3));
      String name = ProgressFeatsPage.name(texts, all.get(i).feat());
      double nw = Math.min(each - 6, ProgressStyle.width(g, name, true, ProgressStyle.BODY));
      ProgressStyle.fitted(
          g,
          name,
          true,
          ProgressStyle.BODY,
          ProgressStyle.BRUSH,
          cx - nw / 2,
          cy + size / 2 + 24,
          each - 5);
    }
  }
}
