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
import java.util.Collection;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;
import java.util.function.Consumer;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * The fight with the Fox. It makes an offer for each of its tails: a move in a position of a real
 * game. Take it when it is honest, or play the better move, and the tail is gone. Whoever falls for
 * it sees why, and gets the same offer again at the end. The fifth time the Fox runs away.
 */
public final class TailFight implements Fight {
  public static final int TAILS = 9;

  /** The kind the answers to single offers have in the answer log. */
  public static final String OFFER = "fox";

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
  private boolean right;
  private int played = GoPosition.PASS;

  /**
   * @param tricks one for each tail, in the order they are offered; at least one
   * @param level the rank of the mountain
   */
  public TailFight(List<Trick> tricks, int level, StudyEngine engine, Executor hands, int visits) {
    this.all = List.copyOf(tricks);
    this.left = new ArrayDeque<>(tricks);
    this.trick = tricks.get(0);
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

  /** The offer on the board, the first one before the fight begins. */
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
    return trick.puzzle().isBlackToMove();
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
    right = true;
    state = State.THEIRS;
    listener.accept(new Event.Tail(trick, played));
    int gone = all.size() - left.size();
    for (int stage = 1; stage <= 2; stage++) {
      if (gone == stage * all.size() / 3) listener.accept(new Event.Stage(stage));
    }
  }

  private void wrong(List<String> line, double lost) {
    left.add(left.poll());
    fooled.add(trick);
    misses.add(trick);
    right = false;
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
    return 1 - left.size() / (double) all.size();
  }

  /**
   * The player's last answer to an offer, for the answer log: from there {@link TrickFinder} knows
   * what was offered before.
   */
  public AnswerLog.Answer answered(Instant at, String network, long millis) {
    int width = trick.puzzle().game().start().width();
    int height = trick.puzzle().game().start().height();
    return new AnswerLog.Answer(
        at,
        OFFER,
        CanonicalPosition.of(trick.puzzle().position()).key().toString(),
        StudyQuery.name(played, width, height),
        StudyQuery.name(trick.puzzle().right().get(0), width, height),
        right,
        trick.puzzle().rating(),
        right ? 0 : trick.cost(),
        network,
        visits,
        trick.id(),
        millis);
  }

  /** The fight as it stands, to go on with another day. */
  public JSONObject json() {
    JSONArray tricks = new JSONArray();
    for (Trick each : all) tricks.put(each.json());
    return new JSONObject()
        .put("boss", boss().id())
        .put("level", level)
        .put("tricks", tricks)
        .put("left", places(left))
        .put("misses", places(misses));
  }

  private JSONArray places(Collection<Trick> tricks) {
    JSONArray places = new JSONArray();
    for (Trick each : tricks) places.put(all.indexOf(each));
    return places;
  }

  /** The fight {@link #json} wrote; it goes on with {@link #start}. */
  public static TailFight read(JSONObject json, StudyEngine engine, Executor hands, int visits) {
    List<Trick> tricks = new ArrayList<>();
    JSONArray all = json.getJSONArray("tricks");
    for (int i = 0; i < all.length(); i++) tricks.add(Trick.read(all.getJSONObject(i)));
    TailFight fight = new TailFight(tricks, json.getInt("level"), engine, hands, visits);
    fight.left.clear();
    JSONArray left = json.getJSONArray("left");
    for (int i = 0; i < left.length(); i++) fight.left.add(tricks.get(left.getInt(i)));
    if (!fight.left.isEmpty()) fight.trick = fight.left.peek();
    JSONArray misses = json.getJSONArray("misses");
    for (int i = 0; i < misses.length(); i++) fight.misses.add(tricks.get(misses.getInt(i)));
    fight.fooled.addAll(fight.misses);
    return fight;
  }

  @Override
  public List<Earned> earned() {
    return List.of(
        new Earned(Earned.Feat.WON, true),
        new Earned(Earned.Feat.TWICE, misses.size() <= 2),
        new Earned(Earned.Feat.NEVER, misses.isEmpty()));
  }

  @Override
  public AnswerLog.Answer result(Instant at, String network, long millis) {
    return new AnswerLog.Answer(
        at,
        KIND,
        CanonicalPosition.of(all.get(0).puzzle().position()).key().toString(),
        boss().id(),
        state == State.WON ? String.valueOf(marks()) : "",
        state == State.WON,
        level,
        left.size(),
        network,
        visits,
        "fox:" + all.get(0).puzzle().id(),
        millis);
  }
}
