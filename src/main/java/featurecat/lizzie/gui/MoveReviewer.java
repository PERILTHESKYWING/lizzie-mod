package featurecat.lizzie.gui;

import featurecat.lizzie.logging.LogCategories;
import featurecat.lizzie.rules.BoardHistoryNode;
import featurecat.lizzie.training.MoveFeedback;
import featurecat.lizzie.training.PositionReview;
import java.time.Duration;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;
import javax.swing.SwingUtilities;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * 边下边提醒: judges each of the player's moves by the rank-aware win chance.
 *
 * <p>Whenever it is the player's turn, the coach engine reviews the position while the player
 * thinks. A move is then usually judged from that review as soon as it is played; a move the search
 * hardly looked at needs a second, shorter review of the position after it. Reviews run one at a
 * time on their own thread, in the order they were asked for. Everything else here belongs to the
 * event thread.
 */
final class MoveReviewer extends JudgedMoves {
  private static final Logger LOG = LoggerFactory.getLogger(LogCategories.APP);

  /** About a second on a mid-range GPU; the time limit keeps slow engines to the same budget. */
  static final int TURN_VISITS = 400;

  static final Duration TURN_TIME = Duration.ofMillis(1500);
  static final int AFTER_VISITS = 200;
  static final Duration AFTER_TIME = Duration.ofMillis(800);
  private static final Duration TIMEOUT = Duration.ofSeconds(15);

  /** Reviews one position on the coach engine; empty when the engine could not. */
  interface Engine {
    Optional<PositionReview> review(
        BoardHistoryNode position, int maxVisits, Duration maxTime, Duration timeout);
  }

  private final Engine engine;
  private final Predicate<BoardHistoryNode> inGame;
  private final Supplier<String> terms;
  private final Runnable changed;
  private final Consumer<Runnable> eventThread;
  private final ExecutorService worker;

  /** Finished reviews by position. Only the worker touches it. */
  private final Map<BoardHistoryNode, PositionReview> reviews = new IdentityHashMap<>();

  /** What {@link #reviews} were made under. */
  private String reviewedUnder;

  /** The player's turn the engine could not review; null while a review runs or once one came. */
  private BoardHistoryNode failedTurn;

  private boolean closed;

  /**
   * @param inGame whether a position is still part of the game, so that feedback on a move taken
   *     back meanwhile is dropped
   * @param terms the komi and the rules the engine reviews by now: a review made under others says
   *     nothing about a move played since
   * @param changed called on the event thread when there is something new to show
   */
  MoveReviewer(
      Engine engine, Predicate<BoardHistoryNode> inGame, Supplier<String> terms, Runnable changed) {
    this(engine, inGame, terms, changed, SwingUtilities::invokeLater, newWorker());
  }

  MoveReviewer(
      Engine engine,
      Predicate<BoardHistoryNode> inGame,
      Supplier<String> terms,
      Runnable changed,
      Consumer<Runnable> eventThread,
      ExecutorService worker) {
    this.engine = engine;
    this.inGame = inGame;
    this.terms = terms;
    this.changed = changed;
    this.eventThread = eventThread;
    this.worker = worker;
  }

  private static ExecutorService newWorker() {
    return Executors.newSingleThreadExecutor(
        task -> {
          Thread thread = new Thread(task, "coach-move-review");
          thread.setDaemon(true);
          return thread;
        });
  }

  /** It is the player's turn in {@code position}: review it while they think. */
  void playerToMove(BoardHistoryNode position) {
    turnIn(position);
    failedTurn = null;
    submit(
        () -> {
          Optional<PositionReview> review = reviewOf(position, TURN_VISITS, TURN_TIME);
          eventThread.accept(
              () -> {
                if (!closed && reviewed(position, review.orElse(null))) {
                  failedTurn = review.isEmpty() ? position : null;
                  changed.run();
                }
              });
        });
  }

  /** Whether the review of the player's turn in {@code position} came back without an answer. */
  boolean failed(BoardHistoryNode position) {
    return failedTurn != null && failedTurn == position;
  }

  /**
   * The player played {@code move} in {@code before}, which led to {@code after}.
   *
   * @return completes on the worker thread with the judgement, or empty when the engine could not
   *     judge the move
   */
  CompletableFuture<Optional<MoveFeedback>> judge(
      BoardHistoryNode before, BoardHistoryNode after, String move) {
    CompletableFuture<Optional<MoveFeedback>> result = new CompletableFuture<>();
    int moveNumber = after.getData().moveNumber;
    judging(after);
    boolean submitted =
        submit(
            () -> {
              Optional<MoveFeedback> feedback = Optional.empty();
              try {
                Optional<PositionReview> review = reviewOf(before, TURN_VISITS, TURN_TIME);
                if (review.isPresent()) {
                  PositionReview afterReview =
                      MoveFeedback.needsPositionAfter(review.get(), move)
                          ? reviewOf(after, AFTER_VISITS, AFTER_TIME).orElse(null)
                          : null;
                  feedback = MoveFeedback.judge(moveNumber, move, review.get(), afterReview);
                }
              } catch (RuntimeException failure) {
                LOG.warn("Could not judge the move {} {}", moveNumber, move, failure);
              } finally {
                Optional<MoveFeedback> done = feedback;
                eventThread.accept(() -> record(after, done));
                result.complete(done);
              }
            });
    if (!submitted) {
      stopJudging();
      result.complete(Optional.empty());
    }
    return result;
  }

  private void record(BoardHistoryNode after, Optional<MoveFeedback> feedback) {
    if (closed) return;
    judged(after, feedback, inGame.test(after));
    changed.run();
  }

  void close() {
    // The event-thread owner also rejects results already queued before worker interruption.
    closed = true;
    stopJudging();
    worker.shutdownNow();
  }

  private boolean submit(Runnable task) {
    try {
      worker.execute(task);
      return true;
    } catch (RejectedExecutionException closed) {
      return false;
    }
  }

  private Optional<PositionReview> reviewOf(
      BoardHistoryNode position, int maxVisits, Duration maxTime) {
    String now = terms.get();
    if (!now.equals(reviewedUnder)) {
      reviews.clear();
      reviewedUnder = now;
    }
    PositionReview cached = reviews.get(position);
    if (cached != null) {
      return Optional.of(cached);
    }
    Optional<PositionReview> review = engine.review(position, maxVisits, maxTime, TIMEOUT);
    review.ifPresent(found -> reviews.put(position, found));
    return review;
  }
}
