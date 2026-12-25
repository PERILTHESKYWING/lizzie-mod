package featurecat.lizzie.gui;

import featurecat.lizzie.progress.Averages.Bar;
import featurecat.lizzie.progress.Averages.Split;
import featurecat.lizzie.progress.MyGame;
import featurecat.lizzie.progress.Averages;
import featurecat.lizzie.progress.Progress;
import java.awt.Graphics2D;
import java.util.List;

/** The four cards with the averages, one below the other. */
final class PhoneAverages extends ProgressAverages {
  private static final int TALL = 332;

  /** The words at the foot begin here, below the bars and what their marks mean. */
  private static final int FOOT = 272;

  private static final int APART = 14;

  static final int WHOLE = 4 * TALL + 3 * APART;

  PhoneAverages(ProgressTexts texts, Progress data) {
    super(texts, data);
  }

  @Override
  void paint(Graphics2D g, List<MyGame> games, double x, double y, double w, double t) {
    List<Bar> colours = Averages.of(Split.COLOUR, games);
    List<Bar> opponents = Averages.of(Split.OPPONENT, games);
    double[] scale = scale(colours, opponents);
    double step = TALL + APART;
    stages(g, games, x, y, w, t);
    leads(g, games, x, y + step, w, t);
    levels(g, Split.COLOUR, colours, scale, x, y + 2 * step, w, t);
    levels(g, Split.OPPONENT, opponents, scale, x, y + 3 * step, w, t);
  }

  @Override
  void head(Graphics2D g, Split split, double x, double y, double w) {
    ProgressStyle.card(g, x, y, w, TALL - 4, ProgressStyle.CARD);
    ProgressArt.question(g, split, x + 34, y + 31);
    double at = x + 22 + SIGN;
    int size = ProgressStyle.HEAD - 2;
    ProgressStyle.fitted(
        g, question(split), true, size, ProgressStyle.TEXT, at, y + 38, w - 40 - SIGN);
  }

  @Override
  void foot(Graphics2D g, String words, double x, double y, double w) {
    ProgressStyle.lines(
        g, words, false, ProgressStyle.BODY, ProgressStyle.TEXT, x + 22, y + FOOT, w - 40);
  }
}
