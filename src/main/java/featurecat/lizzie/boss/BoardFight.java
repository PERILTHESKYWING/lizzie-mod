package featurecat.lizzie.boss;

import featurecat.lizzie.explorer.CanonicalPosition;
import featurecat.lizzie.explorer.GoPosition;
import featurecat.lizzie.study.AnswerLog;
import featurecat.lizzie.study.StudyAnswer;
import featurecat.lizzie.study.StudyEngine;
import featurecat.lizzie.study.StudyQuery;
import featurecat.lizzie.study.StudyRank;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;
import java.util.function.Consumer;
import java.util.function.DoubleSupplier;
import java.util.function.Function;
import java.util.function.IntFunction;
import java.util.function.Predicate;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * A fight that is played out on the board, from a position of a real game. KataGo looks at every
 * position; what it says is the only thing the bar shows and the only thing that ends the fight.
 */
public final class BoardFight implements Fight {
  /** A move that is this much better than the next one is the only good one. */
  private static final double ALONE = 4;

  /** The same in odds to win: a move that saves or kills the group decides the game. */
  private static final double ALONE_ODDS = 0.25;

  /** So far ahead without the group, the player has got more for it than it was worth. */
  private static final double TRADE = 3;

  /** A move that brought at least so many points is one of those that won the fight. */
  private static final double GAIN = 2;

  /** A move more than this share of players find comes to mind by itself. */
  private static final double OBVIOUS = 0.4;

  /** How much longer KataGo looks before a fight is called won or lost. */
  private static final int DEEPER = 4;

  private final Challenge challenge;
  private final StudyEngine engine;
  private final Executor hands;
  private final int visits;
  private final Terms terms;
  private final Replies replies;
  private final String profile;

  /** Every position since the start, the start first. */
  private final List<GoPosition> positions = new ArrayList<>();

  private final List<Integer> moves = new ArrayList<>();
  private final List<Turn> turns = new ArrayList<>();
  private Consumer<Event> listener = event -> {};
  private StudyEngine.Job job = new StudyEngine.Job();
  private State state = State.WAITING;
  private Runnable question = () -> {};

  /** The position on the player's turn, and what players of the rank do there. */
  private Reading reading;

  private StudyAnswer look;

  /** The position after the player's move. */
  private StudyAnswer after;

  private Reading afterwards;

  /** The measure at the start, and after the player's last move: where the bar stands. */
  private double first = Double.NaN;

  private double bar = Double.NaN;

  /** Where the bar stood when this sitting began. */
  private double began = Double.NaN;

  private int stage;

  /** The player's last moves in a row after which the group was where they want it. */
  private int held;

  /** The bar and the count before the player's last move. */
  private double barBefore = Double.NaN;

  private int heldBefore;

  /** Won: what the last move did is still to be shown. */
  private boolean won;

  /** Won without the group the fight was about. */
  private boolean traded;

  private boolean tookBack;

  /** Whether the player made a mistake in an earlier sitting. */
  private boolean slipped;

  public BoardFight(
      Challenge challenge, StudyEngine engine, Executor hands, DoubleSupplier random, int visits) {
    this(challenge, Manner.USUAL, engine, hands, random, visits);
  }

  /**
   * @param manner how the boss's moves differ from those of its rank, such as {@link Mirror}
   * @param hands runs what an answer changes on the stage's thread
   * @param random uniform in [0, 1)
   * @param visits how long KataGo looks at a position
   */
  public BoardFight(
      Challenge challenge,
      Manner manner,
      StudyEngine engine,
      Executor hands,
      DoubleSupplier random,
      int visits) {
    this.challenge = challenge;
    this.engine = engine;
    this.hands = hands;
    this.visits = visits;
    this.terms = challenge.boss().terms();
    this.replies = new Replies(challenge, manner, random);
    int level = challenge.level();
    boolean summit = challenge.boss() == Boss.IMMORTAL && !ImmortalStones.isKataGo(level);
    this.profile = (summit ? ImmortalStones.strength(level) : new StudyRank(level)).profile();
    positions.add(challenge.position());
  }

  public Challenge challenge() {
    return challenge;
  }

  @Override
  public Boss boss() {
    return challenge.boss();
  }

  @Override
  public State state() {
    return state;
  }

  @Override
  public GoPosition position() {
    return positions.get(positions.size() - 1);
  }

  @Override
  public int last() {
    return moves.isEmpty() ? challenge.last() : moves.get(moves.size() - 1);
  }

  @Override
  public boolean isBlack() {
    return challenge.black();
  }

  /** The player's moves so far, the first one first. */
  public List<Turn> turns() {
    return List.copyOf(turns);
  }

  /** What KataGo makes of the board on the player's turn; null until it has looked. */
  public Reading reading() {
    return reading;
  }

  /** The player's moves that are left before the measure decides. */
  public int movesLeft() {
    return Math.max(0, terms.moves() - played());
  }

  /** How many moves the player has made, those of an earlier sitting too. */
  private int played() {
    boolean theirs = challenge.position().isBlackToMove() == challenge.black();
    return (moves.size() + (theirs ? 1 : 0)) / 2;
  }

  /** The player's move that cost the most, or null when none cost anything to speak of. */
  public Turn turningPoint() {
    Turn worst = null;
    for (Turn turn : turns) {
      if (turn.grade().compareTo(Grade.MISTAKE) < 0) continue;
      if (worst == null || cost(turn) > cost(worst)) worst = turn;
    }
    return worst;
  }

  /**
   * A move of the player's that brought points.
   *
   * @param points how much better they stood after it than after their move before
   */
  public record Gain(int point, double points) {}

  /** The moves that won it: up to three that brought the most, in the order they were played. */
  public List<Gain> gains() {
    if (terms.life()) return List.of();
    List<Gain> all = new ArrayList<>();
    double before = began;
    for (Turn turn : turns) {
      double now = measure(turn.now());
      if (turn.point() >= 0 && now - before >= GAIN) all.add(new Gain(turn.point(), now - before));
      before = now;
    }
    List<Gain> most = new ArrayList<>(all);
    most.sort((a, b) -> Double.compare(b.points(), a.points()));
    List<Gain> best = most.subList(0, Math.min(3, most.size()));
    return all.stream().filter(best::contains).toList();
  }

  private double cost(Turn turn) {
    return terms.life() ? measure(turn.then()) - measure(turn.now()) : turn.lost();
  }

  @Override
  public void listen(Consumer<Event> listener) {
    this.listener = listener;
  }

  @Override
  public void start() {
    if (state != State.WAITING) return;
    if (position().isBlackToMove() == challenge.black()) {
      state = State.YOURS;
      look();
    } else {
      state = State.THEIRS;
      judge();
    }
  }

  @Override
  public boolean play(int point) {
    if (state != State.YOURS) return false;
    byte colour = challenge.black() ? GoPosition.BLACK : GoPosition.WHITE;
    if (point >= 0 && !position().isLegal(point, colour)) return false;
    state = State.LOOKING;
    after = null;
    put(point);
    listener.accept(new Event.Played(point));
    judge();
    return true;
  }

  private void put(int point) {
    GoPosition next = position().copy();
    boolean black = next.isBlackToMove();
    if (point >= 0) next.play(point, black ? GoPosition.BLACK : GoPosition.WHITE);
    next.setBlackToMove(!black);
    positions.add(next);
    moves.add(point);
  }

  /**
   * What KataGo says about a position.
   *
   * @param idle the same if the player does nothing, asked at the start of a fight for a group
   *     only: what becomes of it then is where the bar begins; null everywhere else
   */
  private record Seen(StudyAnswer answer, StudyAnswer idle) {}

  /** Looks at the board on the player's turn, while they think. */
  private void look() {
    reading = null;
    look = null;
    question = this::look;
    ask(asked -> onTheirTurn(moves.size(), asked), this::looked);
  }

  /** The player's turn after {@code plies} moves: which moves are good. */
  private CompletableFuture<Seen> onTheirTurn(int plies, StudyEngine.Job asked) {
    StudyQuery position = asked(plies);
    boolean begins = terms.life() && Double.isNaN(first);
    return deeper(
        looks -> {
          CompletableFuture<StudyAnswer> answer = engine.compare(position, looks, asked);
          if (!begins) return answer.thenApply(a -> new Seen(a, null));
          return answer.thenCombine(engine.ask(idle(plies).visits(looks), asked), Seen::new);
        },
        seen -> lost(read(seen.answer(), true)));
  }

  /** The same position when the player does nothing. */
  private StudyQuery idle(int plies) {
    GoPosition board = positions.get(plies).copy();
    board.setBlackToMove(!board.isBlackToMove());
    return Near.ask(whole(plies).play("pass"), board, challenge.group(board));
  }

  private void looked(Seen seen) {
    look = seen.answer();
    reading = read(look, true);
    double measure = measure(reading);
    boolean begins = Double.isNaN(first);
    if (begins) {
      first = bar = seen.idle() == null ? measure : measure(read(seen.idle(), false));
      began = first;
    }
    double open = begins || measure - bar < terms.slip() ? 0 : measure - bar;
    double threat = begins || !terms.life() || bar - measure < terms.slip() ? 0 : bar - measure;
    listener.accept(new Event.Look(reading, open, threat));
    if (lost(reading) && !isKo()) {
      // What the player got for the group may be worth more than the group.
      traded = terms.life() && reading.lead() >= TRADE;
      end(traded, traded ? Event.Why.TRADED : Event.Why.REACHED);
    } else if (movesLeft() == 0) {
      end(terms.life() ? bar > terms.even() : reading.lead() > 0, Event.Why.MOVES);
    } else {
      weigh();
    }
  }

  private boolean lost(Reading of) {
    return measure(of) <= terms.lost();
  }

  /** Whether the fight stands as the player wants it, with the boss to move. */
  private boolean good(Reading of) {
    return measure(of) >= terms.won() && !isKo();
  }

  /** How often in a row it stood so, the player's last move included. */
  private int held(Reading now) {
    if (!good(now)) return 0;
    return isTaken() ? terms.hold() : held + 1;
  }

  /** Whether the Dragon is off the board. */
  private boolean isTaken() {
    return boss() == Boss.DRAGON && challenge.group(position()).isEmpty();
  }

  /** Nobody is dead or safe while a ko can still be taken back. */
  public boolean isKo() {
    return position().koPoint() >= 0;
  }

  /** Looks at the board after a move, before the boss answers it. */
  private void judge() {
    boolean opening = state == State.THEIRS;
    question =
        opening || reading != null
            ? this::judge
            : () -> {
              // Whatever failed, both looks were dropped.
              judge();
              relook();
            };
    StudyQuery position = query();
    boolean last = !opening && !isKo() && (held + 1 >= terms.hold() || isTaken());
    ask(
        asked ->
            deeper(
                looks ->
                    engine.ask(position.visits(looks), asked).thenApply(a -> new Seen(a, null)),
                seen -> {
                  boolean ends = last && measure(read(seen.answer(), false)) >= terms.won();
                  if (ends) hands.execute(() -> twice(asked));
                  return ends;
                }),
        seen -> {
          after = seen.answer();
          afterwards = read(after, false);
          if (opening) go();
          else weigh();
        });
  }

  private void twice(StudyEngine.Job asked) {
    if (asked == job && state == State.LOOKING) listener.accept(new Event.Twice());
  }

  /** The look at the board before the player's move, asked for again. */
  private void relook() {
    ask(asked -> onTheirTurn(moves.size() - 1, asked), this::looked);
  }

  /** An answer that would end the fight is only believed after a longer look. */
  private CompletableFuture<Seen> deeper(
      IntFunction<CompletableFuture<Seen>> look, Predicate<Seen> ends) {
    return look.apply(visits)
        .thenCompose(
            seen ->
                ends.test(seen)
                    ? look.apply(DEEPER * visits)
                    : CompletableFuture.completedFuture(seen));
  }

  /** Says what the player's move did, once both looks are there. */
  private void weigh() {
    if (state != State.LOOKING || after == null || reading == null) return;
    Reading now = afterwards;
    Turn turn = turn(moves.get(moves.size() - 1), now);
    turns.add(turn);
    barBefore = bar;
    heldBefore = held;
    held = turn.grade().compareTo(Grade.MISTAKE) >= 0 ? 0 : held(now);
    bar = measure(now);
    won = held >= terms.hold();
    state = State.THEIRS;
    listener.accept(new Event.Blow(turn, barBefore, bar));
    if (terms.life()) {
      if (held > 0 && !won) listener.accept(new Event.Stage(held));
      return;
    }
    int reached = Math.min(2, (int) Math.floor(progress() * 3));
    if (reached > stage && !won && turn.grade().compareTo(Grade.MISTAKE) < 0) {
      stage = reached;
      listener.accept(new Event.Stage(stage));
    }
  }

  private Turn turn(int point, Reading now) {
    GoPosition before = positions.get(positions.size() - 2);
    StudyAnswer.Move best = look.best().orElse(null);
    String name = StudyQuery.name(point, before.width(), before.height());
    boolean isBest = best != null && best.move().equalsIgnoreCase(name);
    double lost = isBest ? 0 : Math.max(0, reading.lead() - now.lead());
    double life = isBest ? 0 : Math.max(0, measure(reading) - measure(now));
    return new Turn(
        before,
        point,
        reading,
        now,
        lost,
        best == null ? name : best.move(),
        best == null ? List.of(name) : best.line(),
        after.best().map(StudyAnswer.Move::line).orElse(List.of()),
        grade(point, lost, life));
  }

  /**
   * @param lost the points the move cost
   * @param chance how much of what the fight is about it cost, where that is a group
   */
  private Grade grade(int point, double lost, double chance) {
    // In a fight for a group a move is as good as what it does for the group.
    boolean life = terms.life();
    if (life ? chance >= 0.35 : lost >= 7) return Grade.BLUNDER;
    if (life ? chance >= 0.15 : lost >= 3) return Grade.MISTAKE;
    if (life ? chance >= 0.08 : lost >= 1) return Grade.FAIR;
    boolean found = look.human().length == 0 || point < 0 || look.human()[point] < OBVIOUS;
    return found && alone() ? Grade.ONLY : Grade.GOOD;
  }

  /** Whether one move was far better than every other. */
  private boolean alone() {
    List<StudyAnswer.Move> tried = look.moves().stream().filter(m -> m.visits() > 1).toList();
    if (tried.size() < 2) return false;
    StudyAnswer.Move best = tried.get(0);
    for (StudyAnswer.Move other : tried.subList(1, tried.size())) {
      boolean close =
          terms.life()
              ? best.winrate() - other.winrate() < ALONE_ODDS
              : best.lead() - other.lead() < ALONE;
      if (close) return false;
    }
    return true;
  }

  @Override
  public void go() {
    if (state != State.THEIRS || after == null) return;
    if (won) {
      end(true, Event.Why.REACHED);
      return;
    }
    int point = replies.choose(position(), after, challenge.game().length() + moves.size());
    boolean passed = !moves.isEmpty() && last() < 0;
    put(point);
    after = null;
    listener.accept(new Event.Reply(point));
    if (point < 0 && passed) {
      end(bar > terms.even(), Event.Why.COUNTED);
      return;
    }
    state = State.YOURS;
    look();
  }

  private void end(boolean won, Event.Why why) {
    drop();
    state = won ? State.WON : State.LOST;
    listener.accept(new Event.End(won, why));
  }

  /** What the fight is about, seen by the player: see {@link Terms}. */
  private double measure(Reading of) {
    if (!terms.life()) return of.lead();
    return challenge.boss() == Boss.DRAGON ? 1 - of.life() : of.life();
  }

  /** Where the bar stands: the measure of the fight after the player's last move. */
  public double bar() {
    return bar;
  }

  /** The measure the player has to reach, or to be beyond when the last move is played. */
  public double goal() {
    return terms.life() ? terms.won() : 0;
  }

  /** How it stood before the player's last move: see {@link #held}. */
  public int heldBefore() {
    return heldBefore;
  }

  /** Whether the group is where the player wants it, but for a ko. */
  public boolean isGoal() {
    return bar >= terms.won();
  }

  /** Whether the bar still says what becomes of the group if the player looks away. */
  public boolean isIdle() {
    return terms.life() && moves.isEmpty();
  }

  /** What the best move would have made of it, instead of the player's last one. */
  public double best() {
    return turns.isEmpty() ? Double.NaN : measure(turns.get(turns.size() - 1).then());
  }

  /** How many more moves the group has to stay as it is; 0 while it does not stand so. */
  public int toHold() {
    return held == 0 ? 0 : Math.max(0, terms.hold() - held);
  }

  /** The moves in a row it takes in all, and how many of them are behind the player. */
  public int hold() {
    return terms.hold();
  }

  public int held() {
    return Math.min(held, terms.hold());
  }

  @Override
  public double progress() {
    if (state == State.WON) return 1;
    if (Double.isNaN(first)) return 0;
    double goal = Math.max(terms.life() ? terms.won() : Math.min(terms.won(), 5), first + 0.05);
    double there = (bar - first) / (goal - first);
    if (!terms.life()) return there;
    return held > 0 ? (double) held() / terms.hold() : Math.min(there, 1) / terms.hold();
  }

  @Override
  public boolean canGoBack() {
    return !tookBack && !turns.isEmpty() && (state == State.YOURS || state == State.THEIRS);
  }

  @Override
  public void back() {
    if (!canGoBack()) return;
    drop();
    tookBack = true;
    int plies = state == State.THEIRS ? 1 : 2;
    for (int i = 0; i < plies; i++) {
      positions.remove(positions.size() - 1);
      moves.remove(moves.size() - 1);
    }
    turns.remove(turns.size() - 1);
    bar = barBefore;
    held = heldBefore;
    after = null;
    won = false;
    state = State.YOURS;
    listener.accept(new Event.Back());
    look();
  }

  @Override
  public void again() {
    question.run();
  }

  @Override
  public void giveUp() {
    if (state == State.WON || state == State.LOST) return;
    end(false, Event.Why.GAVE_UP);
  }

  @Override
  public void close() {
    drop();
  }

  private void drop() {
    job.cancel();
    job = new StudyEngine.Job();
  }

  private StudyQuery query() {
    return asked(moves.size());
  }

  /** The question about the board after {@code plies} moves, at the group if it is about one. */
  private StudyQuery asked(int plies) {
    GoPosition board = positions.get(plies);
    return Near.ask(whole(plies), board, challenge.group(board));
  }

  private StudyQuery whole(int plies) {
    StudyQuery query = challenge.query().ownership().human(profile);
    for (int i = 0; i < plies; i++) {
      query = query.play(StudyQuery.name(moves.get(i), query.width(), query.height()));
    }
    return query;
  }

  private Reading read(StudyAnswer answer, boolean playerToMove) {
    double life = Reading.life(boss(), answer, playerToMove, challenge.target());
    return Reading.of(answer, playerToMove, life);
  }

  private <T> void ask(Function<StudyEngine.Job, CompletableFuture<T>> what, Consumer<T> answered) {
    StudyEngine.Job asked = job;
    what.apply(asked)
        .whenComplete(
            (answer, failure) ->
                hands.execute(
                    () -> {
                      if (asked != job) return;
                      if (failure == null) {
                        answered.accept(answer);
                        return;
                      }
                      Throwable cause =
                          failure instanceof CompletionException && failure.getCause() != null
                              ? failure.getCause()
                              : failure;
                      if (cause instanceof CancellationException) return;
                      drop();
                      listener.accept(new Event.Failed(cause));
                    }));
  }

  @Override
  public AnswerLog.Answer result(Instant at, String network, long millis) {
    return new AnswerLog.Answer(
        at,
        KIND,
        CanonicalPosition.of(challenge.position()).key().toString(),
        boss().id(),
        state == State.WON ? String.valueOf(marks()) : "",
        state == State.WON,
        challenge.level(),
        Double.isNaN(bar) ? 0 : bar,
        network,
        visits,
        challenge.id(),
        millis);
  }

  /** The fight as it stands, to go on with another day. */
  public JSONObject json() {
    // A move the boss has not answered yet is played again.
    boolean half = state == State.LOOKING || state == State.THEIRS;
    JSONObject json = json(half ? moves.size() - 1 : moves.size());
    if (state == State.THEIRS && Double.isFinite(barBefore)) {
      json.put("bar", barBefore).put("held", heldBefore);
    }
    return json;
  }

  /** The fight from before one of the player's moves, to play that one better. */
  public JSONObject before(Turn turn) {
    int since = moves.size();
    for (int i = positions.size() - 1; i >= 0; i--)
      if (positions.get(i) == turn.before()) since = i;
    int at = turns.indexOf(turn);
    double then = at > 0 ? measure(turns.get(at - 1).now()) : first;
    int before = 0;
    while (terms.life() && at > before && good(at - before - 1)) before++;
    return json(since).put("bar", then).put("held", before).put("tookBack", true).put("stage", 0);
  }

  private boolean good(int turn) {
    Turn then = turns.get(turn);
    return then.grade().compareTo(Grade.MISTAKE) < 0 && measure(then.now()) >= terms.won();
  }

  @Override
  public List<Earned> earned() {
    return List.of(
        new Earned(Earned.Feat.WON, true),
        new Earned(Earned.Feat.KEPT, !tookBack),
        new Earned(Earned.Feat.CLEAN, !traded && turningPoint() == null && !slipped));
  }

  private JSONObject json(int whole) {
    JSONObject json =
        new JSONObject()
            .put("challenge", challenge.json())
            .put("moves", new JSONArray(moves.subList(0, Math.max(0, whole))))
            .put("stage", stage)
            .put("held", held);
    if (Double.isFinite(first)) json.put("first", first).put("bar", bar);
    if (tookBack) json.put("tookBack", true);
    if (slipped || turningPoint() != null) json.put("slipped", true);
    return json;
  }

  /** Plays the moves of a fight that was left; call it before {@link #start}. */
  public void resume(JSONObject json) {
    JSONArray played = json.optJSONArray("moves");
    for (int i = 0; played != null && i < played.length(); i++) put(played.getInt(i));
    first = json.optDouble("first", Double.NaN);
    bar = began = json.optDouble("bar", Double.NaN);
    stage = json.optInt("stage");
    held = json.optInt("held");
    tookBack = json.optBoolean("tookBack");
    slipped = json.optBoolean("slipped");
  }
}
