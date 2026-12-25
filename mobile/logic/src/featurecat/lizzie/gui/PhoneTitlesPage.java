package featurecat.lizzie.gui;

import featurecat.lizzie.progress.Records;
import featurecat.lizzie.progress.Title;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Shape;
import java.awt.geom.Line2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.time.LocalDate;

/** The twenty titles, five in a row, and the shape each one is named after below them. */
final class PhoneTitlesPage extends ProgressTitlesPage {
  private static final int SCENE = 196;
  private static final int PIN = 112;
  private static final int EACH_ROW = 5;
  private static final int TALL = 98;
  private static final int SIDE = 16;

  /** Where the card with the shape begins. */
  private double below;

  PhoneTitlesPage(Host host) {
    super(host);
  }

  @Override
  int heightFor(int width) {
    return measured(width);
  }

  @Override
  void paint(Graphics2D g, int width, int height) {
    lay(g, width);
  }

  @Override
  void look(Title title) {
    super.look(title);
    changed();
    if (below > 0) scrollRectToVisible(new java.awt.Rectangle(0, (int) below, getWidth(), 420));
  }

  @Override
  double lay(Graphics2D g, int width) {
    double w = width - 2.0 * PAD;
    top(g, width);
    double y = SCENE + GAP;
    y = road(g, PAD, y, w) + GAP;
    below = y;
    y = named(g, PAD, y, w) + GAP;
    int lines = shown(Records.of(data.ledger(), span, data.today())).size();
    double tall = 66 + lines * LINE + 16;
    // the desktop's card is always as high as the one beside it
    ProgressStyle.card(g, PAD, y, w, tall, ProgressStyle.CARD);
    Shape clip = g.getClip();
    g.clip(new Rectangle2D.Double(PAD, y, w, tall - 16));
    records(g, PAD, y, w);
    g.setClip(clip);
    return y + tall + GAP;
  }

  private void top(Graphics2D g, int width) {
    ProgressStyle.cover(g, ProgressStyle.picture("path"), 0, 0, width, SCENE, 0.1, 0.5);
    boolean old = from != null && climb() < 0.9;
    Title shown = old ? from : title();
    ProgressPins.crest(g, shown, true, PAD, 18, PIN);
    double x = PAD + PIN + 16;
    double room = width - PAD - x;
    ProgressStyle.fitted(g, texts.of(shown.key()), true, 36, ProgressStyle.TEXT, x, 60, room);
    double t = StudyMotion.settle(StudyMotion.part(moved, 0.2, 1));
    long points = Math.round(before + (data.ledger().points() - before) * t);
    String sum = texts.format("points.sum", texts.count(points));
    ProgressStyle.fitted(g, sum, true, 20, ProgressStyle.TEXT, x, 92, room);
    g.setColor(ProgressStyle.CARD);
    g.fill(new RoundRectangle2D.Double(x - 3, 106, room + 6, 22, 22, 22));
    double share = old ? 1 : title().share(points) * t;
    ProgressArt.bar(g, x, 109, room, 16, share, new Color(0xE6, 0xA5, 0x2A));
    Title next = title().next();
    if (next == null) return;
    String more = texts.count(next.points - data.ledger().points());
    String words = texts.format("title.toNext", more, texts.of(next.key()));
    double wide = ProgressStyle.width(g, words, false, ProgressStyle.BODY);
    double at = Math.min(x, width - PAD - wide);
    ProgressStyle.text(g, words, false, ProgressStyle.BODY, ProgressStyle.TEXT, at, 160);
  }

  /** The way through the titles, row by row. */
  private double road(Graphics2D g, double left, double top, double w) {
    int rows = (Title.values().length + EACH_ROW - 1) / EACH_ROW;
    double tall = 16 + rows * TALL;
    ProgressStyle.card(g, left, top, w, tall, ProgressStyle.CARD);
    double each = (w - 12) / EACH_ROW;
    double middle = 38;
    double climb = climb();
    int now = title().ordinal();
    double stands = from == null ? now : from.ordinal() + (now - from.ordinal()) * hop(climb);
    g.setStroke(new BasicStroke(3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
    for (int row = 0; row < rows; row++) {
      double y = top + 8 + row * TALL + middle;
      double first = left + 6 + each / 2;
      g.setColor(ProgressStyle.TRACK);
      g.draw(new Line2D.Double(first, y, first + (EACH_ROW - 1) * each, y));
      double done = Math.min(EACH_ROW - 1, stands - row * EACH_ROW);
      if (done <= 0) continue;
      g.setColor(ProgressStyle.GOLD);
      g.draw(new Line2D.Double(first, y, first + done * each, y));
    }
    for (Title t : Title.values()) {
      int i = t.ordinal();
      double cx = left + 6 + each * (i % EACH_ROW + 0.5);
      double y = top + 8 + i / EACH_ROW * TALL;
      boolean here = i == now && climb >= 1;
      if (t == looked) {
        g.setColor(ProgressStyle.RAISED);
        g.fill(new RoundRectangle2D.Double(cx - each / 2 + 1, y, each - 2, TALL - 3, 18, 18));
      }
      double size = here ? 66 : 58;
      ProgressPins.crest(g, t, i < now || here, cx - size / 2, y + middle - size / 2, size);
      Color c = i <= now || t == looked ? ProgressStyle.TEXT : ProgressStyle.MUTED;
      String name = texts.of(t.key());
      double room = each + 8;
      double tw = Math.min(room, ProgressStyle.width(g, name, i == now, ProgressStyle.SMALL));
      ProgressStyle.fitted(
          g, name, i == now, ProgressStyle.SMALL, c, cx - tw / 2, y + 88, room + 1);
      zone(cx - each / 2, y, each, TALL, () -> look(t));
    }
    if (climb < 1) {
      double t = climb < 0.9 ? climb / 0.9 : 1;
      double size = 66 * (1 + 0.18 * Math.sin(Math.PI * t));
      double fx = left + 6 + each * (from.ordinal() % EACH_ROW + 0.5);
      double tx = left + 6 + each * (now % EACH_ROW + 0.5);
      double fy = top + 8 + from.ordinal() / EACH_ROW * TALL + middle;
      double ty = top + 8 + now / EACH_ROW * TALL + middle;
      double go = hop(climb);
      double cy = fy + (ty - fy) * go - Math.sin(Math.PI * t) * 46;
      ProgressPins.crest(g, title(), fx + (tx - fx) * go - size / 2, cy - size / 2, size, 66);
    }
    return top + tall;
  }

  /** The shape a title is named after, and what players say about it. */
  private double named(Graphics2D g, double x, double y, double w) {
    double in = w - 2 * SIDE;
    double side = Math.min(in, 262);
    double at = y + SIDE + side + 36;
    double end = said(Graphics2D.blind(0, 0, 1, 1), x + SIDE, at, in);
    ProgressStyle.card(g, x, y, w, end - y, ProgressStyle.CARD);
    int down = (int) Math.ceil(played);
    double last = played >= down ? 1 : StudyMotion.settle(1 - (down - played));
    double left = x + (w - side) / 2;
    ProgressShapes.paint(g, looked, left, y + SIDE, side, down, Math.min(1, last * 1.6));
    zone(left, y + SIDE, side, side, () -> look(looked));
    said(g, x + SIDE, at, in);
    return end;
  }

  private double said(Graphics2D g, double x, double y, double w) {
    int body = ProgressStyle.BODY;
    double at =
        ProgressStyle.lines(
            g,
            texts.of(looked.key() + ".term"),
            true,
            ProgressStyle.HEAD - 2,
            ProgressStyle.TEXT,
            x,
            y,
            w);
    at =
        ProgressStyle.lines(
            g, texts.of(looked.key() + ".story"), false, body, ProgressStyle.TEXT, x, at, w);
    LocalDate day = data.ledger().reached(looked.points);
    String when =
        looked == Title.FROG
            ? texts.format("title.start", texts.dayAndYear(data.ledger().since()))
            : day == null
                ? texts.format("points.sum", texts.count(looked.points))
                : texts.format("title.reached", texts.dayAndYear(day));
    ProgressStyle.text(g, when, true, body, ProgressStyle.TEXT, x, at + 8);
    return at + 26;
  }
}
