package featurecat.lizzie.boss;

import featurecat.lizzie.explorer.CanonicalPosition;
import featurecat.lizzie.explorer.GoPosition;
import featurecat.lizzie.study.AnswerLog;
import featurecat.lizzie.study.MoveCheck;
import featurecat.lizzie.study.StudyEngine;
import featurecat.lizzie.study.StudyQuery;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;
import java.util.function.Consumer;

/**
 * The fight with the Fox. It makes an offer for each of its tails: a move in a position of a real
 * game. Take it when it is honest, or play the better move, and the tail is gone. Whoever falls for
 * it sees why, and gets the same offer again at the end. The fifth time the Fox runs away.
 */
public final class TailFight implements Fight {
  public static final int TAILS = 9;

  /** How often the player may fall for it, and still win. */
  public static final int MISSES = 4;

  /** A move this close to the best one is right too, whatever the offer's maker thought. */
  private static final double CLOSE = 1;

  private final List<Trick> all;
  private final Deque<Trick> left;
  private final Set<Trick> fooled = new HashSet<>();
  private final List<Trick> misses = new ArrayList<>();
  private final StudyEngine engine;
  private final Executor hands;
  private final int visits;
  private final int level;
  private Consumer<Event> listener = event -> {};
  private StudyEngine.Job job = new StudyEngine.Job();
  private State state = State.WAITING;
  private Trick trick;
  private int played = GoPosition.PASS;

  /**
   * @param tricks one for each tail, in the order they are offered
   * @param level the rank of the mountain
   */
  public TailFight(List<Trick> tricks, int level, StudyEngine engine, Executor hands, int visits) {
    this.all = List.copyOf(tricks);
    this.left = new ArrayDeque<>(tricks);
    this.level = level;
    this.engine = engine;
    this.hands = hands;
    this.visits = visits;
  }

  @Override
  public Boss boss() {
    return Boss.FOX;
  }

  @Override
  public State state() {
    return state;
  }

  /** The offer on the board. */
  public Trick trick() {
    return trick;
  }

  public int tails() {
    return left.size();
  }

  /** The offers the player fell for, the first one first; one may be there twice. */
  public List<Trick> misses() {
    return List.copyOf(misses);
  }

  @Override
  public GoPosition position() {
    GoPosition position = trick.puzzle().position();
    position.setBlackToMove(isBlack());
    return position;
  }

  @Override
  public int last() {
    return trick.puzzle().last();
  }

  @Override
  public boolean isBlack() {
    return trick != null && trick.puzzle().isBlackToMove();
  }

  @Override
  public void listen(Consumer<Event> listener) {
    this.listener = listener;
  }

  @Override
  public void start() {
    if (state == State.WAITING) offer();
  }

  private void offer() {
    trick = left.peek();
    state = State.YOURS;
    listener.accept(new Event.Offer(trick));
  }

  @Override
  public boolean play(int point) {
    if (state != State.YOURS || point < 0) return false;
    if (!position().isLegal(point, isBlack() ? GoPosition.BLACK : GoPosition.WHITE)) return false;
    played = point;
    listener.accept(new Event.Played(point));
    if (trick.puzzle().right().contains(point)) right();
    else if (point == trick.bait()) wrong(trick.punished(), trick.cost());
    else check();
    return true;
  }

  /** The move is neither on offer nor known to be right: KataGo has a look at it. */
  private void check() {
    state = State.LOOKING;
    StudyQuery query = trick.puzzle().query();
    String move = StudyQuery.name(played, query.width(), query.height());
    StudyEngine.Job asked = job;
    MoveCheck.of(engine, query, move, visits, asked)
        .whenComplete(
            (check, failure) ->
                hands.execute(
                    () -> {
                      if (asked != job || state != State.LOOKING) return;
                      if (failure == null) {
                        if (check.lost() <= CLOSE) right();
                        else wrong(check.line(), check.lost());
                        return;
                      }
                      Throwable cause =
                          failure instanceof CompletionException && failure.getCause() != null
                              ? failure.getCause()
                              : failure;
                      if (!(cause instanceof CancellationException)) {
                        listener.accept(new Event.Failed(cause));
                      }
                    }));
  }

  private void right() {
    left.poll();
    state = State.THEIRS;
    listener.accept(new Event.Tail(trick, played));
    int gone = TAILS - left.size();
    if (gone == 3 || gone == 6) listener.accept(new Event.Stage(gone / 3));
  }

  private void wrong(List<String> line, double lost) {
    left.add(left.poll());
    fooled.add(trick);
    misses.add(trick);
    state = State.THEIRS;
    listener.accept(new Event.Fooled(trick, played, line, lost));
  }

  /** Whether the offer on the board is one the player fell for before. */
  public boolean isAgain() {
    return fooled.contains(trick);
  }

  @Override
  public void go() {
    if (state != State.THEIRS) return;
    if (left.isEmpty()) end(true, Event.Why.REACHED);
    else if (misses.size() > MISSES) end(false, Event.Why.REACHED);
    else offer();
  }

  private void end(boolean won, Event.Why why) {
    close();
    state = won ? State.WON : State.LOST;
    listener.accept(new Event.End(won, why));
  }

  @Override
  public boolean canGoBack() {
    return false;
  }

  @Override
  public void back() {}

  @Override
  public void again() {
    if (state == State.LOOKING) check();
  }

  @Override
  public void giveUp() {
    if (state != State.WON && state != State.LOST) end(false, Event.Why.GAVE_UP);
  }

  @Override
  public void close() {
    job.cancel();
    job = new StudyEngine.Job();
  }

  @Override
  public double progress() {
    return 1 - left.size() / (double) TAILS;
  }

  @Override
  public AnswerLog.Answer result(Instant at, String network, long millis) {
    return new AnswerLog.Answer(
        at,
        KIND,
        CanonicalPosition.of(all.get(0).puzzle().position()).key().toString(),
        boss().id(),
        "",
        state == State.WON,
        level,
        left.size(),
        network,
        visits,
        "fox:" + all.get(0).puzzle().id(),
        millis);
  }
}
