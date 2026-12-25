package featurecat.lizzie.rating;

import java.io.IOException;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.DoubleAdder;
import org.json.JSONObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Goes through games once: each game rated before is reported from the store, each game the model
 * cannot judge is reported with the reason, and the others are analysed (or, in a scan, only
 * counted). Up to {@link #IN_FLIGHT} games are in the engine at once, so it never waits for the
 * next game while the last one is rated, and the turns at the end of a game share the engine with
 * the next game's. Runs on the caller's thread; {@link #stop} from any thread ends it after the
 * game in hand, or at once while the engine is searching.
 */
public final class RatingRun {
  private static final Logger LOG = LoggerFactory.getLogger(RatingRun.class);

  /** Games sent to the engine before the first of them is waited for. */
  static final int IN_FLIGHT = 3;

  /** Loads a game's record; null when none is stored. */
  public interface Records {
    String load(int gameId) throws IOException;
  }

  /** Starts the engine, only once a game needs it. */
  public interface EngineStarter {
    GameEngine start() throws IOException;
  }

  /** Hears about each game, on the run's thread. */
  public interface Listener {
    /**
     * @param analysed true when analysed in this run, false when found in the store (a game rated
     *     at fewer visits than the run's is reported from the store first, then analysed or
     *     reported pending)
     */
    void rated(int gameId, GameRating rating, boolean analysed);

    void unrated(int gameId, GameRater.Unrated why);

    /**
     * How far the engine is, on the thread that reads its answers.
     *
     * @param games the positions searched so far, counted in games
     */
    default void searched(double games) {}

    /** A scan found a game that still needs analysing. */
    void pending(int gameId);

    /**
     * @param error why the run could not go on, or null when it went through or was stopped
     */
    void finished(String error);
  }

  private final List<Integer> games;
  private final Records records;
  private final RatingStore store;
  private final EngineStarter starter;
  private final int visits;
  private final String network;
  private final Listener listener;
  private final boolean stories;
  private int atOnce = IN_FLIGHT;
  private Runnable before = () -> {};
  private volatile boolean stopped;
  private volatile GameEngine engine;
  private final Deque<InFlight> inFlight = new ArrayDeque<>();
  private final DoubleAdder searched = new DoubleAdder();

  /** A game in the engine. */
  private record InFlight(int id, KifuGame game, String digest, Future<JSONObject[]> answers) {}

  public RatingRun(
      List<Integer> games,
      Records records,
      RatingStore store,
      EngineStarter starter,
      int visits,
      String network,
      Listener listener) {
    this(games, records, store, starter, visits, network, listener, false);
  }

  /**
   * @param stories true to analyse again the games rated before their {@link GameStory} was kept
   */
  public RatingRun(
      List<Integer> games,
      Records records,
      RatingStore store,
      EngineStarter starter,
      int visits,
      String network,
      Listener listener,
      boolean stories) {
    this.games = List.copyOf(games);
    this.records = records;
    this.store = store;
    this.starter = starter;
    this.visits = visits;
    this.network = network;
    this.listener = listener;
    this.stories = stories;
  }

  /**
   * Leaves the computer room for other things: one game at a time, and {@code before} is called
   * before each one goes to the engine; it may wait, or {@link #stop} the run.
   */
  public RatingRun gently(Runnable before) {
    this.atOnce = 1;
    this.before = before;
    return this;
  }

  /**
   * @param analyse false to only sort the games into rated, unratable and still to analyse
   */
  public void run(boolean analyse) {
    String error = null;
    try {
      for (int id : games) {
        if (stopped) break;
        step(id, analyse);
        while (inFlight.size() >= atOnce && !stopped) finish(inFlight.poll());
      }
      while (!inFlight.isEmpty() && !stopped) finish(inFlight.poll());
    } catch (IOException | RuntimeException e) {
      if (!stopped) {
        LOG.warn("Rating games stopped", e);
        error = e.getMessage() == null ? e.toString() : e.getMessage();
      }
    } finally {
      GameEngine e = engine;
      if (e != null) e.close();
    }
    listener.finished(error);
  }

  private void step(int id, boolean analyse) throws IOException {
    String record = records.load(id);
    if (record == null || record.isBlank()) {
      listener.unrated(id, GameRater.Unrated.NO_RECORD);
      return;
    }
    String digest = RatingStore.digest(record);
    GameRating known = store.get(digest);
    if (known != null) {
      listener.rated(id, known, false);
      if (known.visits() >= visits && (!stories || known.story() != null)) return;
    }
    KifuGame game;
    try {
      game = KifuGame.parse(record);
    } catch (IllegalArgumentException e) {
      listener.unrated(id, GameRater.Unrated.UNREADABLE);
      return;
    }
    GameRater.Unrated why = GameRater.unrated(game);
    if (why != null) {
      listener.unrated(id, why);
      return;
    }
    if (!analyse) {
      listener.pending(id);
      return;
    }
    before.run();
    if (stopped) return;
    if (engine == null) {
      engine = starter.start();
      if (stopped) return;
    }
    int last = GameRater.lastTurn(game);
    Runnable answered = () -> searched(1.0 / (last + 1));
    inFlight.add(
        new InFlight(
            id, game, digest, engine.submit(GameRater.query(game, visits), last, answered)));
  }

  private void searched(double part) {
    searched.add(part);
    listener.searched(searched.sum());
  }

  /** Waits for a game's answers and rates it. */
  private void finish(InFlight g) throws IOException {
    JSONObject[] turns;
    try {
      turns = GameEngine.await(g.answers());
    } catch (GameEngine.Rejected e) {
      LOG.info("KataGo refused game {}: {}", g.id(), e.getMessage());
      listener.unrated(g.id(), GameRater.Unrated.REJECTED);
      return;
    }
    GameRating rating = GameRater.rate(g.game(), turns, g.digest(), visits, network);
    store.add(rating);
    listener.rated(g.id(), rating, true);
  }

  /** Ends the run; a search in progress is cut short by closing the engine. */
  public void stop() {
    stopped = true;
    GameEngine e = engine;
    if (e != null) e.close();
  }
}
