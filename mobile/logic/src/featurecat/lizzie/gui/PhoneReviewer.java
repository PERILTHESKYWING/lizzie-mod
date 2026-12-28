package featurecat.lizzie.gui;

import featurecat.lizzie.rules.BoardHistoryNode;
import featurecat.lizzie.training.MoveFeedback;
import featurecat.lizzie.training.PositionReview;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.function.Predicate;

/** Rates the player's moves as the desktop's {@code MoveReviewer} does. */
final class PhoneReviewer extends JudgedMoves {
  static final int TURN_VISITS = 400;
  static final double TURN_SECONDS = 1.5;
  static final int AFTER_VISITS = 200;
  static final double AFTER_SECONDS = 0.8;

  interface Engine {
    CompletableFuture<PositionReview> review(BoardHistoryNode position, int visits, double seconds);
  }

  private final Engine engine;
  private final Predicate<BoardHistoryNode> inGame;
  private final Runnable changed;
  private final Map<BoardHistoryNode, CompletableFuture<PositionReview>> reviews = new HashMap<>();

  /** The player's turn the engine could not review; null while a review runs or once one came. */
  private BoardHistoryNode failedTurn;

  PhoneReviewer(Engine engine, Predicate<BoardHistoryNode> inGame, Runnable changed) {
    this.engine = engine;
    this.inGame = inGame;
    this.changed = changed;
  }

  void playerToMove(BoardHistoryNode position) {
    turnIn(position);
    failedTurn = null;
    reviewOf(position, TURN_VISITS, TURN_SECONDS)
        .whenComplete(
            (review, failure) -> {
              if (!reviewed(position, review)) return;
              failedTurn = failure == null ? null : position;
              changed.run();
            });
  }

  /** Whether the review of the player's turn in {@code position} came back without an answer. */
  boolean failed(BoardHistoryNode position) {
    return failedTurn != null && failedTurn == position;
  }

  /** The komi or the rules are other ones: what was found out before no longer counts. */
  void forget() {
    reviews.clear();
  }

  /** The rating of {@code move}; never fails, empty when there is none. */
  CompletableFuture<Optional<MoveFeedback>> judge(
      BoardHistoryNode before, BoardHistoryNode after, String move) {
    judging(after);
    int number = after.getData().moveNumber;
    return reviewOf(before, TURN_VISITS, TURN_SECONDS)
        .thenCompose(
            review -> {
              if (!MoveFeedback.needsPositionAfter(review, move)) {
                return CompletableFuture.completedFuture(
                    MoveFeedback.judge(number, move, review, null));
              }
              return reviewOf(after, AFTER_VISITS, AFTER_SECONDS)
                  .thenApply(next -> MoveFeedback.judge(number, move, review, next));
            })
        .handle(
            (feedback, failure) -> {
              Optional<MoveFeedback> known = failure == null ? feedback : Optional.empty();
              judged(after, known, inGame.test(after));
              changed.run();
              return known;
            });
  }

  private CompletableFuture<PositionReview> reviewOf(
      BoardHistoryNode position, int visits, double seconds) {
    CompletableFuture<PositionReview> known = reviews.get(position);
    if (known == null || known.isCompletedExceptionally()) {
      known = engine.review(position, visits, seconds);
      reviews.put(position, known);
    }
    return known;
  }
}
