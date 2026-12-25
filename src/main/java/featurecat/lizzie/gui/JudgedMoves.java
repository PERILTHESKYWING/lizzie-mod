package featurecat.lizzie.gui;

import featurecat.lizzie.rules.BoardHistoryNode;
import featurecat.lizzie.training.MoveFeedback;
import featurecat.lizzie.training.MoveVerdict;
import featurecat.lizzie.training.PositionReview;
import featurecat.lizzie.training.RankAwareWinrate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * What 边下边提醒 knows of a game: the player's moves with their ratings, and the review of the position
 * the player is to move in. Who asks the engine for them is up to the subclass. Belongs to the
 * event thread.
 */
abstract class JudgedMoves {
  private final List<MoveFeedback> judged = new ArrayList<>();
  private BoardHistoryNode turn;
  private PositionReview turnReview;
  private BoardHistoryNode judging;

  /** The player is to move in {@code position}, whose review is on its way. */
  final void turnIn(BoardHistoryNode position) {
    turn = position;
    turnReview = null;
  }

  /** The review of {@code position} came, or null for none; false when the game went on already. */
  final boolean reviewed(BoardHistoryNode position, PositionReview review) {
    if (turn != position) return false;
    turnReview = review;
    return true;
  }

  /** The player's move that led to {@code after} waits for its rating. */
  final void judging(BoardHistoryNode after) {
    turnIn(null);
    judging = after;
  }

  /**
   * The rating of the move that led to {@code after} came, or empty when there is none.
   *
   * @param inGame whether that position is still part of the game
   */
  final void judged(BoardHistoryNode after, Optional<MoveFeedback> feedback, boolean inGame) {
    if (judging == after) {
      judging = null;
    }
    if (feedback.isPresent() && inGame) {
      int moveNumber = feedback.get().moveNumber();
      judged.removeIf(entry -> entry.moveNumber() >= moveNumber);
      judged.add(feedback.get());
    }
  }

  /** Nothing is on its way any more. */
  final void stopJudging() {
    judging = null;
  }

  /** Moves were taken back down to {@code live}: forget what was said about the moves after it. */
  final void takenBack(BoardHistoryNode live) {
    int moveNumber = live.getData().moveNumber;
    judged.removeIf(entry -> entry.moveNumber() > moveNumber);
    if (judging != null && judging.getData().moveNumber > moveNumber) {
      judging = null;
    }
  }

  /** The judged moves, in the order they were played. */
  final List<MoveFeedback> feedback() {
    return List.copyOf(judged);
  }

  final Optional<MoveFeedback> latest() {
    return judged.isEmpty() ? Optional.empty() : Optional.of(judged.get(judged.size() - 1));
  }

  /** The review of {@code position} if the player is to move there and it is done, else null. */
  final PositionReview currentReview(BoardHistoryNode position) {
    return turn == position ? turnReview : null;
  }

  /**
   * The moves that swung the game, its 恶手. 问题手 are counted in the history but are not key: kyu
   * players make five to fifteen a game.
   */
  final int keyMistakes() {
    return count(MoveVerdict.BLUNDER);
  }

  /**
   * The game's {@code count} biggest mistakes, worst rating and largest drop first when choosing,
   * listed in the order they were played.
   */
  final List<MoveFeedback> worstMistakes(int count) {
    return judged.stream()
        .filter(feedback -> feedback.verdict().isMistake())
        .sorted(
            Comparator.comparing(MoveFeedback::verdict)
                .reversed()
                .thenComparingDouble(MoveFeedback::winChange))
        .limit(count)
        .sorted(Comparator.comparingInt(MoveFeedback::moveNumber))
        .toList();
  }

  /** True from the player's move until its judgement arrives. */
  final boolean isJudging() {
    return judging != null;
  }

  /** The positions with something to find that many players of the rank miss. */
  final int hardSpots() {
    return (int) judged.stream().filter(MoveFeedback::wasHardSpot).count();
  }

  /** How many of {@link #hardSpots()} the player solved. */
  final int hardSpotsSolved() {
    return (int) judged.stream().filter(MoveFeedback::solved).count();
  }

  final int count(MoveVerdict verdict) {
    return (int) judged.stream().filter(entry -> entry.verdict() == verdict).count();
  }

  /**
   * The player's rank-aware win chance in percent, oldest first: before and after each judged move,
   * then in the position the player is to move in once it is reviewed.
   */
  final double[] winChances() {
    List<Double> values = new ArrayList<>();
    for (MoveFeedback entry : judged) {
      values.add(entry.winBefore() * 100.0);
      values.add(entry.winAfter() * 100.0);
    }
    PositionReview current = turnReview;
    if (current != null && current.best().isPresent()) {
      values.add(
          RankAwareWinrate.of(current.best().get().scoreLead(), current.scoreStdev()) * 100.0);
    }
    double[] chances = new double[values.size()];
    for (int i = 0; i < chances.length; i++) {
      chances[i] = values.get(i);
    }
    return chances;
  }
}
