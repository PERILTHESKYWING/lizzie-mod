package featurecat.lizzie.rating;

import java.io.IOException;
import java.util.List;
import org.json.JSONObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Goes through games once: each game rated before is reported from the store, each game the model
 * cannot judge is reported with the reason, and the others are analysed (or, in a scan, only
 * counted). Runs on the caller's thread; {@link #stop} from any thread ends it after the game in
 * hand, or at once while the engine is searching.
 */
public final class RatingRun {
  private static final Logger LOG = LoggerFactory.getLogger(RatingRun.class);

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
  private volatile boolean stopped;
  private volatile GameEngine engine;

  public RatingRun(
      List<Integer> games,
      Records records,
      RatingStore store,
      EngineStarter starter,
      int visits,
      String network,
      Listener listener) {
    this.games = List.copyOf(games);
    this.records = records;
    this.store = store;
    this.starter = starter;
    this.visits = visits;
    this.network = network;
    this.listener = listener;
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
      }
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
      if (known.visits() >= visits) return;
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
    if (engine == null) {
      engine = starter.start();
      if (stopped) return;
    }
    JSONObject[] turns;
    try {
      turns = engine.analyze(GameRater.query(game, visits), GameRater.lastTurn(game));
    } catch (GameEngine.Rejected e) {
      LOG.info("KataGo refused game {}: {}", id, e.getMessage());
      listener.unrated(id, GameRater.Unrated.REJECTED);
      return;
    }
    GameRating rating = GameRater.rate(game, turns, digest, visits, network);
    store.add(rating);
    listener.rated(id, rating, true);
  }

  /** Ends the run; a search in progress is cut short by closing the engine. */
  public void stop() {
    stopped = true;
    GameEngine e = engine;
    if (e != null) e.close();
  }
}
