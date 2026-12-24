package featurecat.lizzie.practice;

import featurecat.lizzie.study.AnswerLog;
import featurecat.lizzie.study.StudyRank;
import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * The player's puzzle rating, by Glicko: every answer moves it, by much while little is known and
 * by little later on. It is worked out from the answers each time, so it always says what they do.
 *
 * <p>The scale is laid over the ranks of KataGo's human network: 1 dan is 2000, and a rank is 75
 * points.
 *
 * @param value the rating
 * @param deviation how far off it may be: 68% of the time it is within this
 * @param change what the last answer did to it
 */
public record PuzzleRating(double value, double deviation, double change) {
  static final int DAN = 2000;
  static final int RANK = 75;

  private static final double START_DEVIATION = 300;

  /** It never gets surer than this, so a player who improves is followed. */
  private static final double SUREST = 45;

  /** After this long without puzzles, half a rank more doubt. */
  private static final double DOUBT_A_DAY = 6;

  private static final double Q = Math.log(10) / 400;

  /** The rating of a rank. */
  public static double of(StudyRank rank) {
    return DAN + RANK * (rank.index() - StudyRank.dan(1).index());
  }

  /** The rank with about this rating. */
  public static StudyRank rank(double rating) {
    return StudyRank.dan(1).plus((int) Math.round((rating - DAN) / RANK));
  }

  /**
   * @param first the rank the player said they are, where the rating starts
   * @param answers rated ones, the oldest first; their level is the puzzle's rating
   */
  public static PuzzleRating after(StudyRank first, List<AnswerLog.Answer> answers) {
    PuzzleRating rating = new PuzzleRating(of(first), START_DEVIATION, 0);
    Instant last = null;
    for (AnswerLog.Answer answer : answers) {
      if (last != null) rating = rating.rested(Duration.between(last, answer.at()));
      last = answer.at();
      rating = rating.answered(answer.level(), answer.ok());
    }
    return rating;
  }

  private PuzzleRating rested(Duration time) {
    double days = Math.max(0, time.toMinutes() / 1440.0);
    double doubt = Math.sqrt(deviation * deviation + DOUBT_A_DAY * DOUBT_A_DAY * days);
    return new PuzzleRating(value, Math.min(START_DEVIATION, doubt), change);
  }

  /** After one more answer, to a puzzle rated {@code level}. */
  public PuzzleRating answered(double level, boolean ok) {
    double expected = chance(level);
    double dSquared = 1 / (Q * Q * expected * (1 - expected));
    double spread = 1 / (1 / (deviation * deviation) + 1 / dSquared);
    double moved = Q * spread * ((ok ? 1 : 0) - expected);
    return new PuzzleRating(value + moved, Math.max(SUREST, Math.sqrt(spread)), moved);
  }

  /** How likely the player finds a puzzle rated {@code level}. */
  public double chance(double level) {
    return 1 / (1 + Math.pow(10, (level - value) / 400));
  }
}
