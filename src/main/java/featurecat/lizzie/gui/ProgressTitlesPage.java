package featurecat.lizzie.gui;

import featurecat.lizzie.progress.Progress;
import featurecat.lizzie.progress.Records;
import featurecat.lizzie.progress.Title;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.geom.Line2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * The titles: how far the player's points have brought them, the twenty animals of Go's own words
 * with the shape each is named after, and the player's own best days, weeks and months. Nobody else
 * is on this page.
 */
final class ProgressTitlesPage extends ProgressPage {
  static final int HERO = 168;
  private static final int CREST = 134;
  private static final int GAP = 14;
  private static final int IN_ROW = 10;
  private static final int ROW = 106;
  private static final int WAY = 2 * ROW + 16;
  private static final int LOWER = 330;
  private static final int BOARD = 226;

  /** A page narrower than this has the shape above the best days, not beside them. */
  private static final int BESIDE = 860;

  private static final int LINE = 35;
  private static final int SMALL = ProgressStyle.SMALL;

  /** Lines of the table that fit on its card. */
  static final int LINES = 7;

  private static final int CLIMB_MILLIS = 1100;

  /** The time between two moves of a shape, and of the old game. */
  private static final int MOVE_MILLIS = 520;

  private static final int GAME_MILLIS = 70;

  private final StudyMotion stones = new StudyMotion();
  private Title looked;
  private Title from;
  private double played = 99;
  private Records.Span span = Records.Span.WEEK;
  private long before;
  private boolean landed;

  ProgressTitlesPage(Host host) {
    super(host);
  }

  @Override
  void show(Progress progress) {
    before =
        data == null
            ? (long) host.seen().number("points", progress.ledger().points())
            : data.ledger().points();
    super.show(progress);
    if (looked == null) looked = title();
    if (!isShowing() || before == data.ledger().points()) return;
    // figures come every few seconds while games are graded: only a new title lays its shape
    Title was = looked;
    count();
    if (looked != was) lay(false);
  }

  private Title title() {
    return data.ledger().title();
  }

  @Override
  void enter() {
    if (data == null) return;
    count();
    lay(false);
  }

  /** Counts on to the points of today, and climbs to a title that is new. */
  private void count() {
    int was = (int) host.seen().number("title", title().ordinal());
    from = was < title().ordinal() ? Title.values()[Math.max(0, was)] : null;
    if (from != null) looked = title();
    host.seen().put("title", title().ordinal());
    host.seen().put("points", data.ledger().points());
    landed = false;
    play(from == null ? 900 : CLIMB_MILLIS + 900);
  }

  @Override
  void leave() {
    super.leave();
    stones.stop();
    played = 999;
    before = data == null ? 0 : data.ledger().points();
  }

  /** Lays the moves of the shape that is looked at, one after another. */
  private void lay(boolean heard) {
    int moves = ProgressShapes.moves(looked);
    if (moves == 0) {
      played = 0;
      stones.stop();
      repaint();
      return;
    }
    int each = moves > 20 ? GAME_MILLIS : MOVE_MILLIS;
    int pause = moves > 20 ? 0 : 1;
    double[] down = {0};
    stones.play(
        (moves + pause) * each,
        t -> {
          played = Math.max(0, t * (moves + pause) - pause);
          if (Math.ceil(played - 0.3) > down[0]) {
            down[0]++;
            if (heard && moves <= 20) host.knock();
          }
          repaint(0, HERO + WAY, getWidth(), LOWER + 3 * GAP);
        });
  }

  @Override
  void moving(double t) {
    if (!landed && from != null && climb() >= 0.9) {
      landed = true;
      host.knock();
    }
  }

  private double climb() {
    if (from == null || moved >= 1) return 1;
    return StudyMotion.part(moved * (CLIMB_MILLIS + 900), 0, CLIMB_MILLIS);
  }

  void look(Title title) {
    looked = title;
    repaint();
    lay(true);
  }

  @Override
  int heightFor(int width) {
    return HERO + GAP + WAY + GAP + LOWER + (width < BESIDE ? GAP + LOWER : 0) + 14;
  }

  @Override
  void paint(Graphics2D g, int width, int height) {
    double pad = ProgressStyle.PAD;
    double wide = width - 2 * pad;
    hero(g, width);
    way(g, pad, HERO + GAP, wide);
    double y = HERO + GAP + WAY + GAP;
    if (width < BESIDE) {
      shape(g, pad, y, wide);
      records(g, pad, y + LOWER + GAP, wide);
      return;
    }
    double left = Math.round((wide - 18) * 0.56);
    shape(g, pad, y, left);
    records(g, pad + left + 18, y, wide - left - 18);
  }

  private void hero(Graphics2D g, int width) {
    double pad = ProgressStyle.PAD;
    // on a narrow page the hill keeps its distance from the words
    ProgressStyle.cover(
        g, ProgressStyle.picture("path"), 0, 0, Math.max(width, BESIDE), HERO, 1, 0.5);
    boolean old = from != null && climb() < 0.9;
    Title shown = old ? from : title();
    ProgressPins.crest(g, shown, true, pad, 16, CREST);
    double x = pad + CREST + 22;
    double room = width - pad - x;
    ProgressStyle.fitted(g, texts.of(shown.key()), true, 40, ProgressStyle.TEXT, x, 60, room);
    double t = StudyMotion.settle(StudyMotion.part(moved, 0.2, 1));
    long points = Math.round(before + (data.ledger().points() - before) * t);
    Title next = title().next();
    String sum = texts.format("points.sum", texts.count(points));
    ProgressStyle.text(g, sum, true, 22, ProgressStyle.TEXT, x, 97);
    double bar = Math.min(460, room * 0.72);
    g.setColor(ProgressStyle.CARD);
    g.fill(new RoundRectangle2D.Double(x - 3, 113, bar + 6, 22, 22, 22));
    ProgressArt.bar(
        g, x, 116, bar, 16, old ? 1 : title().share(points) * t, new Color(0xE6, 0xA5, 0x2A));
    if (next == null) return;
    double after = ProgressStyle.width(g, sum, true, 22) + 18;
    ProgressStyle.fitted(
        g,
        texts.format(
            "title.toNext",
            texts.count(next.points - data.ledger().points()),
            texts.of(next.key())),
        false,
        ProgressStyle.BODY,
        ProgressStyle.TEXT,
        x + after,
        97,
        room - after);
  }

  /** All the titles in two rows, those still to be reached without their colours. */
  private void way(Graphics2D g, double left, double top, double w) {
    ProgressStyle.card(g, left, top, w, WAY, ProgressStyle.CARD);
    int now = title().ordinal();
    double each = (w - 20) / IN_ROW;
    double climb = climb();
    double stands = from == null ? now : from.ordinal() + (now - from.ordinal()) * hop(climb);
    double middle = 42;
    g.setStroke(new BasicStroke(3f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
    for (int row = 0; row < 2; row++) {
      double y = top + 10 + row * ROW + middle;
      double first = left + 10 + each / 2;
      double last = first + (IN_ROW - 1) * each;
      g.setColor(ProgressStyle.TRACK);
      g.draw(new Line2D.Double(first, y, last, y));
      double done = Math.min(IN_ROW - 1, stands - row * IN_ROW);
      if (done <= 0) continue;
      g.setColor(ProgressStyle.GOLD);
      g.draw(new Line2D.Double(first, y, first + done * each, y));
    }
    double usual = Math.min(64, each - 8);
    double large = Math.min(76, each + 2);
    for (Title t : Title.values()) {
      int i = t.ordinal();
      double cx = left + 10 + each * (i % IN_ROW + 0.5);
      double y = top + 10 + i / IN_ROW * ROW;
      boolean here = i == now && climb >= 1;
      boolean over = over(cx - each / 2, y, each, ROW - 4);
      if (t == looked) {
        g.setColor(ProgressStyle.RAISED);
        g.fill(new RoundRectangle2D.Double(cx - each / 2 + 1, y - 2, each - 2, ROW - 2, 18, 18));
      }
      double size = here ? large : usual;
      double up = over && t != looked ? 3 : 0;
      ProgressPins.crest(g, t, i < now || here, cx - size / 2, y + middle - size / 2 - up, size);
      String name = texts.of(t.key());
      double room = nameRoom(g, i, each);
      Color c = i <= now || t == looked || over ? ProgressStyle.TEXT : ProgressStyle.MUTED;
      double tw = ProgressStyle.width(g, name, i == now, ProgressStyle.SMALL);
      double nx = cx - Math.min(tw, room) / 2;
      ProgressStyle.fitted(g, name, i == now, ProgressStyle.SMALL, c, nx, y + 97, room);
      zone(cx - each / 2, y, each, ROW - 4, () -> look(t));
    }
    if (climb >= 1) return;
    double t = climb < 0.9 ? climb / 0.9 : 1;
    double size = large * (1 + 0.18 * Math.sin(Math.PI * t));
    double fx = left + 10 + each * (from.ordinal() % IN_ROW + 0.5);
    double tx = left + 10 + each * (now % IN_ROW + 0.5);
    double fy = top + 10 + from.ordinal() / IN_ROW * ROW + middle;
    double ty = top + 10 + now / IN_ROW * ROW + middle;
    double go = hop(climb);
    ProgressPins.crest(
        g,
        title(),
        fx + (tx - fx) * go - size / 2,
        fy + (ty - fy) * go - Math.sin(Math.PI * t) * 46 - size / 2,
        size,
        large);
  }

  /** A long name may use what its shorter neighbours leave free. */
  private double nameRoom(Graphics2D g, int i, double each) {
    double room = each + 12;
    for (int beside : new int[] {i - 1, i + 1}) {
      if (beside < 0 || beside / IN_ROW != i / IN_ROW || beside >= Title.values().length) continue;
      double w = ProgressStyle.width(g, name(beside), beside == title().ordinal(), SMALL);
      room = Math.min(room, Math.max(each - 6, 2 * (each - w / 2 - 6)));
    }
    return room;
  }

  private String name(int title) {
    return texts.of(Title.values()[title].key());
  }

  /** The way of a crest from one place to the next, begun and ended gently. */
  private static double hop(double climb) {
    double t = climb < 0.9 ? climb / 0.9 : 1;
    return t * t * (3 - 2 * t);
  }

  /** The shape a title is named after, and what players say about it. */
  private void shape(Graphics2D g, double x, double y, double w) {
    ProgressStyle.card(g, x, y, w, LOWER, ProgressStyle.CARD);
    int down = (int) Math.ceil(played);
    double last = played >= down ? 1 : StudyMotion.settle(1 - (down - played));
    ProgressShapes.paint(g, looked, x + 20, y + 20, BOARD, down, Math.min(1, last * 1.6));
    zone(new Rectangle2D.Double(x + 20, y + 20, BOARD, BOARD), () -> look(looked), null);
    double tx = x + 20 + BOARD + 24;
    double room = w - BOARD - 64;
    double at =
        ProgressStyle.lines(
            g,
            texts.of(looked.key() + ".term"),
            true,
            ProgressStyle.HEAD,
            ProgressStyle.TEXT,
            tx,
            y + 44,
            room);
    ProgressStyle.lines(
        g,
        texts.of(looked.key() + ".story"),
        false,
        ProgressStyle.BODY,
        ProgressStyle.TEXT,
        tx,
        at + 4,
        room);
    LocalDate day = data.ledger().reached(looked.points);
    String points = texts.format("points.sum", texts.count(looked.points));
    double base = y + LOWER - 28;
    if (looked.points > 0) {
      ProgressStyle.text(g, points, true, ProgressStyle.BODY, ProgressStyle.TEXT, x + 20, base);
    }
    String when =
        looked == Title.FROG
            ? texts.format("title.start", texts.dayAndYear(data.ledger().since()))
            : day == null ? "" : texts.format("title.reached", texts.dayAndYear(day));
    if (when.isEmpty()) return;
    double pw =
        looked.points > 0 ? ProgressStyle.width(g, points, true, ProgressStyle.BODY) + 18 : 0;
    ProgressStyle.fitted(
        g, when, false, ProgressStyle.BODY, ProgressStyle.MUTED, x + 20 + pw, base, w - 40 - pw);
  }

  /** The player's own best days, weeks and months. */
  private void records(Graphics2D g, double x, double y, double w) {
    ProgressStyle.card(g, x, y, w, LOWER, ProgressStyle.CARD);
    zone(new Rectangle2D.Double(x, y, w, LOWER), null, texts.get("points.work"));
    List<String> names = new ArrayList<>();
    for (Records.Span s : Records.Span.values()) {
      names.add(texts.get("records." + s.name().toLowerCase(java.util.Locale.ROOT)));
    }
    double tabs = tabsWidth(g, names);
    ProgressStyle.fitted(
        g,
        texts.get("records"),
        true,
        ProgressStyle.HEAD - 2,
        ProgressStyle.TEXT,
        x + 20,
        y + 40,
        w - 60 - tabs);
    tabs(
        g,
        names,
        span.ordinal(),
        x + w - 20,
        y + 40,
        i -> {
          span = Records.Span.values()[i];
          repaint();
        });
    List<Records.Line> all = Records.of(data.ledger(), span, data.today());
    double at = y + 66;
    for (Records.Line l : shown(all)) {
      if (l.now()) {
        g.setColor(ProgressStyle.RAISED);
        g.fill(new RoundRectangle2D.Double(x + 10, at, w - 20, LINE, 16, 16));
      }
      double mid = at + LINE / 2.0;
      if (l.points() > 0) ProgressArt.place(g, l.place(), x + 34, mid, 13);
      String points = texts.count(l.points());
      double pw = ProgressStyle.width(g, points, true, ProgressStyle.BODY);
      ProgressStyle.right(
          g, points, true, ProgressStyle.BODY, ProgressStyle.TEXT, x + w - 22, mid + 6);
      ProgressStyle.fitted(
          g,
          name(texts, span, l, data.today()),
          l.now(),
          ProgressStyle.BODY,
          ProgressStyle.TEXT,
          x + 60,
          mid + 6,
          w - 60 - 22 - pw - 14);
      at += LINE;
    }
  }

  /** The best ones, and the one that is going on in any case. */
  static List<Records.Line> shown(List<Records.Line> all) {
    if (all.size() <= LINES) return all;
    List<Records.Line> shown = new ArrayList<>(all.subList(0, LINES));
    if (shown.stream().noneMatch(Records.Line::now)) {
      all.stream().filter(Records.Line::now).findFirst().ifPresent(l -> shown.set(LINES - 1, l));
    }
    return shown;
  }

  static String name(ProgressTexts texts, Records.Span span, Records.Line l, LocalDate today) {
    boolean thisYear = l.from().getYear() == today.getYear();
    return switch (span) {
      case DAY ->
          l.now()
              ? texts.get("today")
              : thisYear ? texts.day(l.from()) : texts.dayAndYear(l.from());
      case WEEK -> l.now() ? texts.get("week.this") : texts.format("week.of", texts.day(l.from()));
      case MONTH -> texts.month(java.time.YearMonth.from(l.from()));
    };
  }

  Title looked() {
    return looked;
  }
}
