package featurecat.lizzie.gui;

import featurecat.lizzie.progress.Averages;
import featurecat.lizzie.progress.Averages.Bar;
import featurecat.lizzie.progress.Averages.Group;
import featurecat.lizzie.progress.Averages.Split;
import featurecat.lizzie.progress.MyGame;
import featurecat.lizzie.progress.Progress;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Shape;
import java.awt.geom.Line2D;
import java.awt.geom.Point2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.util.List;

/**
 * Averages, four questions on four cards. Each card ends with what its figures really say, and says
 * so when the difference is no more than luck.
 */
final class ProgressAveragesPage extends ProgressPage {
  /** The painting, and where the cards begin under it. */
  private static final int PAINTING = 104;

  private static final int HEAD = PAINTING + 18;
  private static final int CARD = 316;

  /** Room for the sign before a card's question. */
  private static final int SIGN = 40;

  /** Room for the names of the groups, and the least length of a scale beside them. */
  private static final int NAMES = 118;

  private static final int SCALE = 150;

  /** Standard errors apart that make a difference real. */
  private static final double REAL = 1.8;

  /** How sure a level is: a paler green behind its stone. */
  private static final Color SURE = new Color(0x9F, 0xD2, 0xB4);

  private int range = 2;

  ProgressAveragesPage(Host host) {
    super(host);
  }

  @Override
  void show(Progress progress) {
    super.show(progress);
    if (games().size() < 10) range = ProgressLevelPage.RANGES.length - 1;
  }

  @Override
  void enter() {
    if (data != null) play(700);
  }

  private List<MyGame> games() {
    int days = ProgressLevelPage.RANGES[range];
    return Averages.since(data.games(), days == 0 ? null : data.today().minusDays(days));
  }

  @Override
  int heightFor(int width) {
    return HEAD + 2 * CARD + 18 + 20;
  }

  @Override
  void paint(Graphics2D g, int width, int height) {
    int pad = ProgressStyle.PAD;
    List<MyGame> games = games();
    ProgressStyle.cover(g, ProgressStyle.picture("lake"), 0, 0, width, PAINTING, 0.2, 0.5);
    ProgressStyle.text(
        g, texts.format("averages.of", games.size()), true, 34, ProgressStyle.TEXT, pad, 54);
    double x = width - pad;
    for (int i = ProgressLevelPage.RANGES.length - 1; i >= 0; i--) {
      String name = texts.get("range." + ProgressLevelPage.RANGES[i]);
      double w = ProgressStyle.width(g, name, true, ProgressStyle.BODY);
      x -= w;
      boolean chosen = i == range;
      ProgressStyle.text(
          g,
          name,
          true,
          ProgressStyle.BODY,
          chosen || over(x - 10, 24, w + 20, 40) ? ProgressStyle.TEXT : ProgressStyle.MUTED,
          x,
          50);
      if (chosen) {
        g.setColor(ProgressStyle.JADE);
        g.fill(new RoundRectangle2D.Double(x, 58, w, 4, 4, 4));
      }
      int index = i;
      zone(
          x - 10,
          24,
          w + 20,
          40,
          () -> {
            range = index;
            play(500);
          });
      x -= 26;
    }
    double gap = 18;
    double w = (width - 2.0 * pad - gap) / 2;
    double t = StudyMotion.settle(moved);
    List<Bar> colours = Averages.of(Split.COLOUR, games);
    List<Bar> opponents = Averages.of(Split.OPPONENT, games);
    double[] scale = scale(colours, opponents);
    levels(g, Split.COLOUR, colours, scale, pad, HEAD, w, t);
    stages(g, games, pad + w + gap, HEAD, w, t);
    levels(g, Split.OPPONENT, opponents, scale, pad, HEAD + CARD + gap, w, t);
    leads(g, games, pad + w + gap, HEAD + CARD + gap, w, t);
  }

  private void head(Graphics2D g, Split split, double x, double y, double w) {
    ProgressStyle.card(g, x, y, w, CARD - 4, ProgressStyle.CARD);
    ProgressArt.question(g, split, x + 34, y + 31);
    ProgressStyle.fitted(
        g,
        question(split),
        true,
        ProgressStyle.HEAD - 2,
        ProgressStyle.TEXT,
        x + 22 + SIGN,
        y + 38,
        w - 44 - SIGN);
  }

  private void foot(Graphics2D g, String words, double x, double y, double w) {
    ProgressStyle.lines(
        g, words, false, ProgressStyle.BODY, ProgressStyle.TEXT, x + 22, y + CARD - 54, w - 44);
  }

  /** The levels at both ends of the lines, the same for every group, or null without any. */
  static double[] scale(List<Bar> some, List<Bar> others) {
    double low = Double.POSITIVE_INFINITY;
    double high = Double.NEGATIVE_INFINITY;
    for (List<Bar> bars : List.of(some, others)) {
      for (Bar b : bars) {
        if (!b.enough()) continue;
        low = Math.min(low, b.value() - b.error());
        high = Math.max(high, b.value() + b.error());
      }
    }
    if (low > high) return null;
    double half = Math.max(1.0, (high - low) / 2 + 0.2);
    return new double[] {(low + high) / 2 - half, (low + high) / 2 + half};
  }

  /** Levels as stones on a line, with how far each can be off. */
  private void levels(
      Graphics2D g,
      Split split,
      List<Bar> bars,
      double[] scale,
      double x,
      double y,
      double w,
      double t) {
    head(g, split, x, y, w);
    if (scale == null || bars.stream().noneMatch(Bar::enough)) {
      foot(g, texts.get("averages.few"), x, y, w);
      return;
    }
    double to = x + w - 22 - 84;
    double from = from(g, x, to, List.of(Split.COLOUR, Split.OPPONENT));
    double at = y + 86;
    double step = bars.size() == 2 ? 50 : 42;
    Point2D.Double mark =
        legend(g, List.of(Split.COLOUR, Split.OPPONENT), "averages.doubt", x, y, w, from);
    g.setColor(SURE);
    g.setStroke(new BasicStroke(5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
    g.draw(new Line2D.Double(mark.x, mark.y - 5, mark.x + 22, mark.y - 5));
    // the heights of the ranks, named under the lines
    double deep = at + step * (bars.size() - 1) + 18;
    int lowest = (int) Math.ceil(scale[0]);
    double pitch = (to - from) / (scale[1] - scale[0]);
    double wide = ProgressStyle.width(g, texts.level(lowest), false, ProgressStyle.SMALL) + 12;
    // on a narrow card the only two names lean away from each other
    double lean = (int) Math.floor(scale[1]) == lowest + 1 ? Math.max(0, wide - pitch) / 2 : 0;
    double free = Double.NEGATIVE_INFINITY;
    for (int d = lowest; d <= scale[1]; d++) {
      double tick = from + (d - scale[0]) / (scale[1] - scale[0]) * (to - from);
      g.setColor(ProgressStyle.LINE);
      g.setStroke(new BasicStroke(1.5f));
      g.draw(new Line2D.Double(tick, at - 14, tick, deep));
      String name = texts.level(d);
      double half = ProgressStyle.width(g, name, false, ProgressStyle.SMALL) / 2;
      double middle = tick + (d == lowest ? -lean : lean);
      // a name that would run into the last one is left out
      if (middle - half < Math.max(from - 20, free) || middle + half > to + 40) continue;
      ProgressStyle.centred(
          g, name, false, ProgressStyle.SMALL, ProgressStyle.MUTED, middle, deep + 18);
      free = middle + half + 8;
    }
    for (Bar b : bars) {
      label(g, b, x, at);
      g.setColor(ProgressStyle.LINE);
      g.setStroke(new BasicStroke(1.5f));
      g.draw(new Line2D.Double(from, at, to, at));
      if (b.enough()) {
        double rank = (to - from) / (scale[1] - scale[0]);
        double cx = (from + to) / 2 + (b.value() - (scale[0] + scale[1]) / 2) * rank * t;
        double e = b.error() * rank;
        g.setColor(SURE);
        g.setStroke(new BasicStroke(5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
        g.draw(new Line2D.Double(cx - e, at, cx + e, at));
        ProgressStyle.stone(g, cx, at, 11, b.group() == Group.BLACK);
        ProgressStyle.right(
            g,
            texts.level(b.value()),
            true,
            ProgressStyle.BODY,
            ProgressStyle.TEXT,
            x + w - 22,
            at + 7);
      }
      at += step;
    }
    foot(g, split == Split.COLOUR ? colourWords(bars) : opponentWords(bars), x, y, w);
  }

  private String colourWords(List<Bar> bars) {
    Bar b = bars.get(0);
    Bar w = bars.get(1);
    if (!b.enough() || !w.enough()) return texts.get("averages.few");
    if (Math.abs(b.apart(w)) < REAL) return texts.get("colour.same");
    return texts.format(
        b.value() > w.value() ? "colour.black" : "colour.white",
        ProgressTexts.one(Math.abs(b.value() - w.value())));
  }

  private String opponentWords(List<Bar> bars) {
    Bar weak = bars.get(0);
    Bar strong = bars.get(2);
    if (!weak.enough() || !strong.enough()) return texts.get("averages.few");
    if (Math.abs(weak.apart(strong)) < REAL) return texts.get("opponent.same");
    return texts.format(
        strong.value() > weak.value() ? "opponent.up" : "opponent.down",
        ProgressTexts.one(Math.abs(strong.value() - weak.value())));
  }

  /**
   * Where the scales begin: after the room for the names, or, on a narrow card, right after the
   * longest one.
   */
  private double from(Graphics2D g, double x, double to, List<Split> column) {
    double names = NAMES;
    if (to - x - 22 - names < SCALE) {
      double longest = 0;
      for (Split split : column) {
        for (Bar b : Averages.of(split, List.of())) {
          String name = texts.of(b.group().key());
          longest = Math.max(longest, ProgressStyle.width(g, name, true, ProgressStyle.BODY));
        }
      }
      names = Math.min(names, longest + 20);
    }
    return x + 22 + names;
  }

  private void label(Graphics2D g, Bar b, double x, double at) {
    ProgressStyle.fitted(
        g,
        texts.of(b.group().key()),
        true,
        ProgressStyle.BODY,
        b.enough() ? ProgressStyle.TEXT : ProgressStyle.MUTED,
        x + 22,
        at + 6,
        NAMES - 8);
  }

  /** Points lost per move, against what others of the same level lose. */
  private void stages(Graphics2D g, List<MyGame> games, double x, double y, double w, double t) {
    head(g, Split.STAGE, x, y, w);
    List<Bar> bars = Averages.of(Split.STAGE, games);
    double most = 0;
    for (Bar b : bars) {
      if (b.enough()) most = Math.max(most, b.value());
      Bar p = data.peers().get(b.group());
      if (p != null) most = Math.max(most, p.value());
    }
    if (most <= 0) {
      foot(g, texts.get("averages.noStory"), x, y, w);
      return;
    }
    bars(g, bars, x, y, w, t, most * 1.08, false);
    Bar worst = null;
    double gap = 0;
    boolean all = true;
    for (Bar b : bars) {
      Bar p = data.peers().get(b.group());
      if (p == null || !b.enough()) {
        all = false;
        continue;
      }
      double d = b.apart(p);
      if (Math.abs(d) > Math.abs(gap)) {
        gap = d;
        worst = b;
      }
    }
    String words;
    if (worst == null) {
      words = texts.get("stage.noPeers");
    } else if (Math.abs(gap) < REAL) {
      // nothing is said about a stage that has no one to compare with
      words = texts.get(all ? "stage.same" : "stage.noPeers");
    } else {
      words =
          texts.format(
              gap > 0 ? "stage.worse" : "stage.better", texts.of(worst.group().key() + ".in"));
    }
    foot(g, words, x, y, w);
  }

  private void leads(Graphics2D g, List<MyGame> games, double x, double y, double w, double t) {
    head(g, Split.LEAD, x, y, w);
    List<Bar> bars = Averages.of(Split.LEAD, games);
    if (bars.stream().noneMatch(Bar::enough)) {
      foot(g, texts.get("averages.noStory"), x, y, w);
      return;
    }
    bars(g, bars, x, y, w, t, 1, true);
    foot(g, leadWords(bars), x, y, w);
  }

  private String leadWords(List<Bar> bars) {
    Bar held = bars.get(0);
    double leads = apart(held);
    double saves = apart(bars.get(1));
    if (Math.max(Math.abs(leads), Math.abs(saves)) >= REAL) {
      if (Math.abs(leads) >= Math.abs(saves)) {
        return texts.get(leads > 0 ? "lead.better" : "lead.worse");
      }
      return texts.get(saves > 0 ? "lead.saves" : "lead.savesLess");
    }
    if (!held.enough()) return texts.get("averages.few");
    int slipped = (int) Math.round(held.games() * (1 - held.value()));
    return texts.format("lead.plain", held.games(), slipped);
  }

  /**
   * How sure it is that the player differs from their peers, 0 when there is nothing to compare.
   */
  private double apart(Bar b) {
    Bar p = data.peers().get(b.group());
    double apart = p == null || !b.enough() ? 0 : b.apart(p);
    return Double.isFinite(apart) ? apart : 0;
  }

  /** What players of the same level do: a mark across the bar. */
  private static void peers(Graphics2D g, double x, double y, double h) {
    g.setColor(ProgressStyle.CARD);
    g.fill(new RoundRectangle2D.Double(x - 3.5, y, 7, h, 4, 4));
    g.setColor(ProgressStyle.TEXT);
    g.fill(new RoundRectangle2D.Double(x - 1.5, y, 3, h, 2, 2));
  }

  /** The stretch around that mark in which a bar may end by luck: the bar is darker there. */
  private static void luck(Graphics2D g, RoundRectangle2D bar, double a, double z) {
    Shape clip = g.getClip();
    g.clip(bar);
    g.setColor(StudyUi.alpha(ProgressStyle.TEXT, 0.15));
    g.fill(new Rectangle2D.Double(a, bar.getY(), z - a, bar.getHeight()));
    g.setClip(clip);
  }

  private void bars(
      Graphics2D g,
      List<Bar> bars,
      double x,
      double y,
      double w,
      double t,
      double full,
      boolean percent) {
    double to = x + w - 22 - 58;
    double from = from(g, x, to, List.of(Split.STAGE, Split.LEAD));
    double at = y + 86;
    boolean marked = false;
    for (Bar b : bars) {
      label(g, b, x, at);
      double length = to - from;
      double share = b.enough() ? Math.min(1, b.value() / full) * t : 0;
      ProgressArt.bar(
          g, from, at - 8, length, 16, share, percent ? ProgressStyle.JADE : ProgressStyle.BLUE);
      if (b.enough()) {
        ProgressStyle.right(
            g,
            percent ? Math.round(100 * b.value()) + "%" : ProgressTexts.one(b.value()),
            true,
            ProgressStyle.BODY + 2,
            ProgressStyle.TEXT,
            x + w - 22,
            at + 7);
      }
      Bar p = data.peers().get(b.group());
      if (p != null) {
        // a bar that ends inside this range differs by no more than luck
        double luck = b.enough() ? REAL * Math.hypot(b.error(), p.error()) : 0;
        if (!Double.isFinite(luck)) luck = 0;
        double a = from + length * Math.max(0, Math.min(1, (p.value() - luck) / full));
        double z = from + length * Math.min(1, (p.value() + luck) / full);
        luck(g, new RoundRectangle2D.Double(from, at - 8, length, 16, 16, 16), a, z);
        peers(g, from + length * Math.min(1, p.value() / full), at - 13, 26);
        marked = true;
      }
      at += bars.size() == 2 ? 56 : 46;
    }
    if (!marked) return;
    Point2D.Double mark =
        legend(g, List.of(Split.STAGE, Split.LEAD), "averages.peers", x, y, w, from);
    RoundRectangle2D sample = new RoundRectangle2D.Double(mark.x, mark.y - 10, 22, 10, 10, 10);
    g.setColor(ProgressStyle.TRACK);
    g.fill(sample);
    luck(g, sample, mark.x, mark.x + 22);
    peers(g, mark.x + 11, mark.y - 15, 20);
  }

  /**
   * What a mark on a card means: beside the questions of its column, or under the bars where they
   * begin when there is no room.
   *
   * @return where the mark itself goes, 22 wide, on the line of the words
   */
  private Point2D.Double legend(
      Graphics2D g, List<Split> column, String key, double x, double y, double w, double from) {
    String words = texts.get(key);
    double tw = ProgressStyle.width(g, words, false, ProgressStyle.SMALL);
    double question = 0;
    for (Split split : column) {
      question =
          Math.max(question, ProgressStyle.width(g, question(split), true, ProgressStyle.HEAD - 2));
    }
    boolean beside = tw + 56 < w - 44 - SIGN - question;
    double lx = beside ? x + w - 22 - tw : from + 32;
    double ly = beside ? y + 38 : y + 230;
    ProgressStyle.fitted(
        g, words, false, ProgressStyle.SMALL, ProgressStyle.MUTED, lx, ly, x + w - 14 - lx);
    return new Point2D.Double(lx - 32, ly);
  }

  private String question(Split split) {
    return texts.get("split." + split.name().toLowerCase(java.util.Locale.ROOT));
  }
}
