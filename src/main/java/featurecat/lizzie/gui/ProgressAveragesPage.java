package featurecat.lizzie.gui;

import featurecat.lizzie.progress.Averages;
import featurecat.lizzie.progress.Averages.Bar;
import featurecat.lizzie.progress.Averages.Group;
import featurecat.lizzie.progress.Averages.Split;
import featurecat.lizzie.progress.MyGame;
import featurecat.lizzie.progress.Progress;
import java.awt.BasicStroke;
import java.awt.Graphics2D;
import java.awt.geom.Line2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.util.List;

/**
 * Averages, four questions on four cards. Each card ends with what its figures really say, and says
 * so when the difference is no more than luck.
 */
final class ProgressAveragesPage extends ProgressPage {
  private static final int HEAD = 82;
  private static final int CARD = 292;

  /** Room for the names of the groups. */
  private static final int NAMES = 118;

  /** Standard errors apart that make a difference real. */
  private static final double REAL = 1.8;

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
    return HEAD + 2 * CARD + 18 + 34;
  }

  @Override
  void paint(Graphics2D g, int width, int height) {
    int pad = ProgressStyle.PAD;
    List<MyGame> games = games();
    ProgressStyle.text(
        g,
        texts.format("averages.of", games.size()),
        true,
        ProgressStyle.HEAD,
        ProgressStyle.TEXT,
        pad,
        46);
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
          chosen || over(x - 10, 18, w + 20, 40) ? ProgressStyle.TEXT : ProgressStyle.MUTED,
          x,
          44);
      if (chosen) {
        g.setColor(ProgressStyle.TEXT);
        g.fill(new Rectangle2D.Double(x, 52, w, 2.5));
      }
      int index = i;
      zone(
          x - 10,
          18,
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
    ProgressStyle.fitted(
        g,
        texts.get("split." + split.name().toLowerCase(java.util.Locale.ROOT)),
        true,
        ProgressStyle.HEAD - 2,
        ProgressStyle.TEXT,
        x + 22,
        y + 38,
        w - 44);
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
      Graphics2D g, Split split, List<Bar> bars, double[] scale, double x, double y, double w,
      double t) {
    head(g, split, x, y, w);
    if (scale == null || bars.stream().noneMatch(Bar::enough)) {
      foot(g, texts.get("averages.few"), x, y, w);
      return;
    }
    String doubt = texts.get("averages.doubt");
    double tw = ProgressStyle.width(g, doubt, false, ProgressStyle.SMALL);
    ProgressStyle.right(
        g, doubt, false, ProgressStyle.SMALL, ProgressStyle.MUTED, x + w - 22, y + 38);
    g.setColor(StudyUi.alpha(ProgressStyle.WOOD, 0.65));
    g.setStroke(new BasicStroke(5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
    g.draw(new Line2D.Double(x + w - 22 - tw - 34, y + 33, x + w - 22 - tw - 12, y + 33));
    double from = x + 22 + NAMES;
    double to = x + w - 22 - 84;
    double at = y + 80;
    double step = bars.size() == 2 ? 50 : 42;
    // the heights of the ranks, named under the lines
    double deep = at + step * (bars.size() - 1) + 18;
    for (int d = (int) Math.ceil(scale[0]); d <= scale[1]; d++) {
      double tick = from + (d - scale[0]) / (scale[1] - scale[0]) * (to - from);
      g.setColor(ProgressStyle.LINE);
      g.setStroke(new BasicStroke(1.5f));
      g.draw(new Line2D.Double(tick, at - 14, tick, deep));
      String name = texts.level(d);
      double half = ProgressStyle.width(g, name, false, ProgressStyle.SMALL) / 2;
      if (tick - half < from - 20 || tick + half > to + 40) continue;
      ProgressStyle.centred(
          g, name, false, ProgressStyle.SMALL, ProgressStyle.MUTED, tick, deep + 18);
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
        g.setColor(StudyUi.alpha(ProgressStyle.WOOD, 0.65));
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
    Bar held = bars.get(0);
    if (bars.stream().noneMatch(Bar::enough)) {
      foot(g, texts.get("averages.noStory"), x, y, w);
      return;
    }
    bars(g, bars, x, y, w, t, 1, true);
    Bar peers = data.peers().get(Group.HELD);
    String words;
    if (!held.enough()) {
      words = texts.get("averages.few");
    } else if (peers == null || Math.abs(held.apart(peers)) < REAL) {
      words =
          texts.format(
              "lead.plain", held.games(), (int) Math.round(held.games() * (1 - held.value())));
    } else {
      words = texts.get(held.value() > peers.value() ? "lead.better" : "lead.worse");
    }
    foot(g, words, x, y, w);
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
    double from = x + 22 + NAMES;
    double to = x + w - 22 - 58;
    double at = y + 80;
    boolean marked = false;
    for (Bar b : bars) {
      label(g, b, x, at);
      double length = to - from;
      g.setColor(ProgressStyle.LIP);
      g.fill(new RoundRectangle2D.Double(from, at - 8, length, 16, 8, 8));
      if (b.enough()) {
        g.setColor(ProgressStyle.WOOD);
        g.fill(
            new RoundRectangle2D.Double(
                from, at - 8, Math.max(6, length * Math.min(1, b.value() / full) * t), 16, 8, 8));
        ProgressStyle.right(
            g,
            percent
                ? Math.round(100 * b.value()) + "%"
                : ProgressTexts.one(b.value()),
            true,
            ProgressStyle.BODY + 2,
            ProgressStyle.TEXT,
            x + w - 22,
            at + 7);
      }
      Bar p = data.peers().get(b.group());
      if (p != null) {
        double px = from + length * Math.min(1, p.value() / full);
        g.setColor(ProgressStyle.TEXT);
        g.fill(new RoundRectangle2D.Double(px - 1.5, at - 14, 3, 28, 3, 3));
        marked = true;
      }
      at += bars.size() == 2 ? 56 : 46;
    }
    if (marked) {
      double ly = y + 38;
      String words = texts.get("averages.peers");
      double tw = ProgressStyle.width(g, words, false, ProgressStyle.SMALL);
      double room =
          w - 44 - ProgressStyle.width(g, texts.get("split.stage"), true, ProgressStyle.HEAD - 2);
      if (tw + 40 < room) {
        g.setColor(ProgressStyle.TEXT);
        g.fill(new RoundRectangle2D.Double(x + w - 22 - tw - 12, ly - 15, 3, 19, 3, 3));
        ProgressStyle.right(
            g, words, false, ProgressStyle.SMALL, ProgressStyle.MUTED, x + w - 22, ly);
      }
    }
  }
}
