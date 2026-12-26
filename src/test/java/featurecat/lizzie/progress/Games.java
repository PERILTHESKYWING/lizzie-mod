package featurecat.lizzie.progress;

import featurecat.lizzie.rating.GameRating;
import featurecat.lizzie.rating.GameStory;
import featurecat.lizzie.rating.PlayerRatings;
import featurecat.lizzie.study.AnswerLog;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneOffset;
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

  static AnswerLog.Answer answer(
      LocalDate day, int second, String kind, String position, boolean ok, int level) {
    return new AnswerLog.Answer(
        day.atTime(LocalTime.NOON).plusSeconds(second).toInstant(ZoneOffset.UTC),
        kind,
        position,
        "",
        "",
        ok,
        level,
        0,
        "",
        0,
        "",
        0);
  }

  /** So many right puzzles a day, from {@code from} on. */
  public static Training.Log puzzles(LocalDate from, int days, int each) {
    java.util.List<AnswerLog.Answer> all = new java.util.ArrayList<>();
    for (int d = 0; d < days; d++) {
      for (int i = 0; i < each; i++) {
        all.add(answer(from.plusDays(d), i, "puzzle", d + "-" + i, true, 1500));
      }
    }
    return new Training.Log(all, ZoneOffset.UTC);
  }

  /** Opens the player's book on an earlier day than today. */
  public static void since(java.nio.file.Path folder, String player, LocalDate day) {
    Book.open(folder, player, day).save();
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
