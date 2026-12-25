package featurecat.lizzie.gui;

import featurecat.lizzie.progress.Averages;
import featurecat.lizzie.progress.Averages.Bar;
import featurecat.lizzie.progress.Averages.Split;
import featurecat.lizzie.progress.MyGame;
import featurecat.lizzie.progress.Progress;
import java.awt.Graphics2D;
import java.awt.geom.Point2D;
import java.util.List;
import java.util.function.Consumer;

/** The four cards with the averages, one below the other, each as high as it has to say. */
final class PhoneAverages extends ProgressAverages {
  private static final int APART = 14;

  /** From the top of a card to its last bar. */
  private static final int THREE = 178;

  private static final int TWO = 142;

  /** Below the last stone: the names of the ranks. */
  private static final int RANKS = 44;

  private double card;
  private double foot;

  PhoneAverages(ProgressTexts texts, Progress data) {
    super(texts, data);
  }

  /** Draws the cards and returns where the last one ends. */
  double lay(Graphics2D g, List<MyGame> games, double x, double y, double w, double t) {
    List<Bar> colours = Averages.of(Split.COLOUR, games);
    List<Bar> opponents = Averages.of(Split.OPPONENT, games);
    double[] scale = scale(colours, opponents);
    double at = y;
    at = card(g, at, THREE + 34, on -> stages(on, games, x, top, w, t));
    at = card(g, at, TWO + 34, on -> leads(on, games, x, top, w, t));
    at = card(g, at, 136 + RANKS, on -> levels(on, Split.COLOUR, colours, scale, x, top, w, t));
    at = card(g, at, 170 + RANKS, on -> levels(on, Split.OPPONENT, opponents, scale, x, top, w, t));
    return at - APART;
  }

  private double top;

  /** Once to see how far the words at the foot come down, then on a card of that height. */
  private double card(Graphics2D g, double y, double foot, Consumer<Graphics2D> paint) {
    top = y;
    this.foot = foot + 32;
    paint.accept(Graphics2D.blind(0, 0, 1, 1));
    paint.accept(g);
    return y + card + APART;
  }

  @Override
  void head(Graphics2D g, Split split, double x, double y, double w) {
    ProgressStyle.card(g, x, y, w, card, ProgressStyle.CARD);
    ProgressArt.question(g, split, x + 34, y + 31);
    double at = x + 22 + SIGN;
    int size = ProgressStyle.HEAD - 2;
    ProgressStyle.fitted(
        g, question(split), true, size, ProgressStyle.TEXT, at, y + 38, w - 40 - SIGN);
  }

  @Override
  void foot(Graphics2D g, String words, double x, double y, double w) {
    double end =
        ProgressStyle.lines(
            g, words, false, ProgressStyle.BODY, ProgressStyle.TEXT, x + 22, y + foot, w - 40);
    card = end - y - 6;
  }

  /** Under the bars, where they begin; what the green stroke means goes beside the question. */
  @Override
  Point2D.Double legend(
      Graphics2D g, List<Split> column, String key, double x, double y, double w, double from) {
    int size = ProgressStyle.SMALL;
    String words = texts.get(key);
    boolean beside = column.contains(Split.COLOUR);
    double lx = beside ? x + w - 22 - ProgressStyle.width(g, words, false, size) : from + 32;
    double ly = beside ? y + 38 : y + foot - 32;
    ProgressStyle.fitted(
        g, words, false, size, ProgressStyle.MUTED, lx, ly, x + w - 14 - lx);
    return new Point2D.Double(lx - 32, ly);
  }
}
