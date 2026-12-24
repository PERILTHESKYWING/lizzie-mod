package featurecat.lizzie.practice;

import featurecat.lizzie.explorer.GameMetadata;
import featurecat.lizzie.explorer.OpeningDatabase;
import featurecat.lizzie.explorer.PlayedGame;
import java.io.IOException;
import java.util.List;
import java.util.Random;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.function.Predicate;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Games for the drills to take positions from: the player's own kifus (the Opening Explorer's
 * library), or the ones that come with the app while there are none.
 */
public final class GameShelf implements AutoCloseable {
  /** The player's kifus. */
  public interface Library {
    void games(Consumer<List<OpeningDatabase.GameRef>> result);

    /** The record of a game, or null; called on a background thread. */
    String record(int id) throws IOException;
  }

  private static final Logger LOG = LoggerFactory.getLogger(GameShelf.class);
  private static final int TRIES = 40;

  private final Library library;
  private final Random random;
  private final ExecutorService reader =
      Executors.newSingleThreadExecutor(
          r -> {
            Thread t = new Thread(r, "practice-games");
            t.setDaemon(true);
            return t;
          });
  private CompletableFuture<List<OpeningDatabase.GameRef>> list;

  public GameShelf(Library library, Random random) {
    this.library = library;
    this.random = random;
  }

  /** Looks at the library anew: games may have been added. */
  public synchronized void refresh() {
    CompletableFuture<List<OpeningDatabase.GameRef>> asked = new CompletableFuture<>();
    library.games(asked::complete);
    list = asked;
  }

  private synchronized CompletableFuture<List<OpeningDatabase.GameRef>> list() {
    if (list == null) refresh();
    return list;
  }

  /** The thread the drills prepare questions on. */
  public java.util.concurrent.Executor thread() {
    return reader;
  }

  /**
   * A random 19x19 game that {@code wanted} accepts, of the library when it has one.
   *
   * @param shortest the fewest moves it must have
   */
  public CompletableFuture<PlayedGame> next(Predicate<GameMetadata> wanted, int shortest) {
    return list().thenApplyAsync(refs -> pick(refs, wanted, shortest), reader);
  }

  private PlayedGame pick(
      List<OpeningDatabase.GameRef> refs, Predicate<GameMetadata> wanted, int shortest) {
    if (!refs.isEmpty()) {
      for (int i = 0; i < TRIES; i++) {
        OpeningDatabase.GameRef ref = refs.get(random.nextInt(refs.size()));
        GameMetadata info = ref.metadata();
        if (!ref.hasRecord() || info.width() != 19 || info.height() != 19) continue;
        if (!wanted.test(info)) continue;
        PlayedGame game = read(ref);
        if (game != null && game.length() >= shortest) return game;
      }
    }
    List<PlayedGame> classics =
        Classics.games().stream().filter(g -> g.length() >= shortest).toList();
    List<PlayedGame> fitting = classics.stream().filter(g -> wanted.test(g.info())).toList();
    List<PlayedGame> from = fitting.isEmpty() ? classics : fitting;
    return from.get(random.nextInt(from.size()));
  }

  private PlayedGame read(OpeningDatabase.GameRef ref) {
    try {
      String record = library.record(ref.id());
      return record == null
          ? null
          : PlayedGame.read(String.valueOf(ref.id()), ref.metadata(), record);
    } catch (IOException e) {
      LOG.warn("Game {} could not be read", ref.id(), e);
      return null;
    }
  }

  @Override
  public void close() {
    reader.shutdownNow();
  }
}
