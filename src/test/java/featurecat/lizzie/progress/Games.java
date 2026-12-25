package featurecat.lizzie.progress;

import featurecat.lizzie.rating.GameRating;
import featurecat.lizzie.rating.GameStory;
import featurecat.lizzie.rating.PlayerRatings;
import java.time.LocalDate;
import java.util.Random;

/** Made-up games for the progress tests. */
public final class Games {
  private Games() {}

  public static GameRating rating(double black, double white, GameStory story) {
    int moves = story == null ? 200 : story.moves();
    return new GameRating(
        "d" + black + "/" + white,
        moves,
        moves,
        64,
        "net",
        new GameRating.Side(black, moves / 2, 0.4, 0.7, 1.5, 0.05),
        new GameRating.Side(white, moves / 2, 0.4, 0.7, 1.5, 0.05),
        story);
  }

  public static PlayerRatings.Game game(
      int id, LocalDate day, String b, String w, double bl, double wl, String result) {
    return new PlayerRatings.Game(
        id, day.toString(), b, w, "", "", result, false, rating(bl, wl, null));
  }

  static PlayerRatings.Game ranked(
      int id, LocalDate day, String w, String whiteRank, String result, GameStory story) {
    GameRating r = rating(3, 3, story);
    return new PlayerRatings.Game(id, day.toString(), "me", w, "3d", whiteRank, result, false, r);
  }

  /** A story with the same win rate for Black throughout and the same loss at every move. */
  public static GameStory story(int moves, double black, double loss) {
    double[] w = new double[moves + 1];
    double[] l = new double[moves];
    java.util.Arrays.fill(w, black);
    java.util.Arrays.fill(l, loss);
    return GameStory.of(w, l);
  }

  static MyGame mine(int id, LocalDate day, double before, double shown, int outcome, String why) {
    return new MyGame(
        id,
        day,
        "other",
        before,
        before,
        10,
        true,
        outcome,
        why,
        shown,
        before,
        before,
        0.8,
        Points.of(shown, before, outcome),
        rating(shown, before, null));
  }

  static double noisy(Random random, double level) {
    return level + 2 * random.nextGaussian();
  }
}
