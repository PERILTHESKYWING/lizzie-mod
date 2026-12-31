package featurecat.lizzie.gui;

import featurecat.lizzie.house.House;
import featurecat.lizzie.house.Sorting;
import java.awt.Graphics2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;

/**
 * Why somebody is in their house: one of the two habits as a line from the least of it to the most,
 * with everybody of their level along it and the player's stone where they stand among them.
 */
enum HouseScale {
  /** How far they go from the last stones. */
  REACH(House.FIRE, House.WIND) {
    @Override
    double of(Sorting.Stand stand) {
      return stand.reach();
    }
  },
  /** How high they build. */
  HEIGHT(House.MOUNTAIN, House.FOREST) {
    @Override
    double of(Sorting.Stand stand) {
      return stand.height();
    }
  };

  /** Of twenty players, up to so many say no more than that somebody is like most. */
  private static final int LIKE_MOST = 12;

  private static final int TWENTY = 20;

  /** From the words to the line, and how high that is. */
  private static final double LINE = 16;

  private static final double STONE = 9;

  /** The houses at its two ends. */
  final House least;

  final House most;

  HouseScale(House least, House most) {
    this.least = least;
    this.most = most;
  }

  /** Their place on it, in the usual difference between two players. */
  abstract double of(Sorting.Stand stand);

  /** The part of all players of their level that is behind them, from 0 to 1. */
  static double part(double spreads) {
    // the normal distribution, to a hundredth
    return 1 / (1 + Math.exp(-1.7 * spreads));
  }

  /** What it says about them. */
  String words(ProgressTexts texts, Sorting.Stand stand) {
    double part = part(of(stand));
    int behind = (int) Math.round(TWENTY * Math.max(part, 1 - part));
    String key = "houses." + name().toLowerCase(java.util.Locale.ROOT);
    if (behind <= LIKE_MOST) return texts.get(key + ".usual");
    return texts.format(
        key + (part > 0.5 ? ".more" : ".less"), Math.min(TWENTY - 1, behind), TWENTY);
  }

  /**
   * Draws it.
   *
   * @param told whether to say what it means, or while the stone still swings only what it is about
   * @return the y under it
   */
  double paint(
      Graphics2D g,
      ProgressTexts texts,
      Sorting.Stand stand,
      boolean told,
      double x,
      double y,
      double w) {
    String key = "houses." + name().toLowerCase(java.util.Locale.ROOT);
    String words = told ? words(texts, stand) : texts.get(key);
    double under =
        ProgressStyle.lines(g, words, false, ProgressStyle.BODY, ProgressStyle.TEXT, x, y + 16, w);
    double line = under - 16 + LINE;
    double at = x + STONE + (w - 2 * STONE) * part(of(stand));
    double middle = x + w / 2;
    g.setColor(ProgressStyle.TRACK);
    g.fill(new RoundRectangle2D.Double(x, line - 4, w, 8, 8, 8));
    g.setColor(HouseCrest.colour(at > middle ? most : least));
    g.fill(new Rectangle2D.Double(Math.min(at, middle), line - 4, Math.abs(at - middle), 8));
    g.setColor(ProgressStyle.MUTED);
    g.fill(new Rectangle2D.Double(middle - 1, line - 9, 2, 18));
    ProgressStyle.stone(g, at, line, STONE, true);
    return line + STONE;
  }
}
