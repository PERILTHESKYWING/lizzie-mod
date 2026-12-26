package featurecat.lizzie.gui;

import featurecat.lizzie.progress.Feat;
import featurecat.lizzie.progress.Ledger;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.geom.Rectangle2D;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** The achievements, three in a row; one that is tapped opens below its row. */
final class PhoneFeatsPage extends ProgressFeatsPage {
  private static final int SCENE = 176;
  private static final int EACH_ROW = 3;
  private static final int SIDE = 16;

  private final Map<Feat, Rectangle2D> places = new EnumMap<>(Feat.class);

  PhoneFeatsPage(Host host) {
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
  void reveal(Feat feat) {
    Rectangle2D at = places.get(feat);
    if (at == null) return;
    int y = (int) at.getY() - 60;
    scrollRectToVisible(new Rectangle(0, y, getWidth(), (int) at.getHeight() + 120));
  }

  @Override
  double lay(Graphics2D g, int width) {
    double w = width - 2.0 * PAD;
    top(g, width);
    double y = SCENE + GAP;
    for (List<Feat.Group> section : SECTIONS) {
      List<Feat> feats = in(section);
      int rows = (feats.size() + EACH_ROW - 1) / EACH_ROW;
      int open = chosen == null ? -1 : feats.indexOf(chosen);
      double said = open < 0 ? 0 : about(Graphics2D.blind(0, 0, 1, 1), chosen, PAD + SIDE, 0, w);
      double tall = 52 + rows * ROW + said;
      ProgressStyle.card(g, PAD, y, w, tall, ProgressStyle.CARD);
      ProgressStyle.text(
          g,
          texts.get("feats." + section.get(0).name().toLowerCase(Locale.ROOT)),
          true,
          ProgressStyle.HEAD,
          ProgressStyle.TEXT,
          PAD + SIDE,
          y + 38);
      double each = (w - 12) / EACH_ROW;
      double at = y + 54;
      for (int i = 0; i < feats.size(); i++) {
        if (i > 0 && i % EACH_ROW == 0) {
          at += ROW;
          if (open >= 0 && open / EACH_ROW == i / EACH_ROW - 1) at += said;
        }
        place(g, feats.get(i), PAD + 6 + i % EACH_ROW * each, at, each);
      }
      if (open >= 0) {
        double row = y + 54 + (open / EACH_ROW + 1) * ROW;
        about(g, chosen, PAD + SIDE, row, w);
      }
      y += tall + GAP;
    }
    return y;
  }

  private void place(Graphics2D g, Feat f, double x, double y, double w) {
    Rectangle2D spot = new Rectangle2D.Double(x, y, w, ROW);
    places.put(f, spot);
    pin(g, f, f == chosen, spot);
    zone(
        x,
        y,
        w,
        ROW - 6,
        () -> {
          chosen = f == chosen ? null : f;
          changed();
        });
  }

  /** What an achievement is about and how far it is; returns how tall that is. */
  private double about(Graphics2D g, Feat f, double x, double y, double wide) {
    double w = wide - 2 * SIDE;
    boolean secret = secret(f);
    double at = y + 22;
    at =
        ProgressStyle.lines(
            g,
            secret ? texts.get("feat.secret.how") : how(texts, f),
            false,
            ProgressStyle.BODY,
            ProgressStyle.TEXT,
            x,
            at,
            w);
    if (!secret) {
      track(g, data.ledger().tally(f), x, at + 10, w);
      at += 86;
    }
    return at - y;
  }

  /** What there is so far, on a card before the painting, and the newest badge on its edge. */
  private void top(Graphics2D g, int width) {
    ProgressStyle.cover(g, ProgressStyle.picture("cranes"), 0, 0, width, SCENE, 0.2, 0.15);
    Ledger ledger = data.ledger();
    Ledger.News latest = ledger.latest();
    double pin = 132;
    double wide = width - 2.0 * PAD - pin / 2 - 6;
    ProgressStyle.card(g, PAD, (SCENE - 118) / 2.0, wide, 116, ProgressStyle.CARD);
    Feat f = latest != null ? latest.feat() : ledger.closest(1).get(0).feat();
    ProgressPins.badge(g, f, latest != null, width - PAD - pin, (SCENE - pin) / 2, pin);
    sum(g, texts.count(ledger.badges()), 50, "earned", 84);
    sum(g, texts.count(ledger.stars()), 34, "stars", 124);
  }

  private void sum(Graphics2D g, String count, int size, String of, double y) {
    double x = PAD + SIDE;
    x += ProgressStyle.text(g, count, true, size, ProgressStyle.TEXT, x, y) + 9;
    ProgressStyle.text(g, of, true, ProgressStyle.HEAD, ProgressStyle.TEXT, x, y);
  }
}
