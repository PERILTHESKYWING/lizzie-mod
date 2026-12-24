package featurecat.lizzie.opponent;

import featurecat.lizzie.training.Lesson;
import featurecat.lizzie.training.PositionReview;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

/**
 * Plays for the player's sake: among good moves of its rank it picks the ones that leave a problem
 * the player can solve, one that players of the rank find some of the time and that costs something
 * to miss. Far ahead it gives more away to keep the game a game.
 */
final class TeacherStyle implements OpponentStyle {
  /** Moves looked at closer; each costs the engine a short search. */
  static final int CANDIDATES = 5;

  private static final double MIN_SHARE = 0.03;
  private static final double MIN_TOP_RATIO = 0.10;
  private static final double SMALL_LOSS = 1.5;
  private static final double GIFT_LOSS = 3.5;
  private static final double COMFORTABLE_LEAD = 12.0;
  private static final double MOST_APPEAL = 7.0;

  @Override
  public String id() {
    return "teacher";
  }

  /** Ahead by a lot it may give points away, as long as there is something to learn from it. */
  @Override
  public double goodUpTo(Turn turn) {
    return turn.lead() > COMFORTABLE_LEAD ? GIFT_LOSS : OpponentStyle.super.goodUpTo(turn);
  }

  @Override
  public double[] appeal(Turn turn) {
    double[] appeal = new double[turn.options().size()];
    Arrays.fill(appeal, 1.0);
    List<MoveOption> candidates = candidates(turn);
    if (candidates.size() < 2) {
      return appeal;
    }
    Map<String, PositionReview> reviews =
        turn.lookahead().after(candidates.stream().map(MoveOption::move).toList());
    for (MoveOption candidate : candidates) {
      Lesson lesson = Lesson.of(reviews.get(candidate.move()));
      if (lesson != null) {
        appeal[turn.options().indexOf(candidate)] = 1.0 + MOST_APPEAL * lesson.worth();
      }
    }
    return appeal;
  }

  /** The good moves players of the rank also play, the most usual first. */
  static List<MoveOption> candidates(Turn turn) {
    double top = turn.options().stream().mapToDouble(MoveOption::share).max().orElse(0.0);
    double allowed = turn.lead() > COMFORTABLE_LEAD ? GIFT_LOSS : SMALL_LOSS;
    List<MoveOption> candidates = new ArrayList<MoveOption>();
    for (MoveOption option : turn.options()) {
      if (option.searched()
          && option.loss() <= allowed
          && option.share() >= Math.max(MIN_SHARE, MIN_TOP_RATIO * top)) {
        candidates.add(option);
      }
    }
    candidates.sort(Comparator.comparingDouble(MoveOption::share).reversed());
    return candidates.subList(0, Math.min(CANDIDATES, candidates.size()));
  }
}
