package featurecat.lizzie.practice;

import featurecat.lizzie.explorer.GameMetadata;
import featurecat.lizzie.explorer.OpeningDatabase;
import featurecat.lizzie.explorer.PlayedGame;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.Deque;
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

  /** A game comes up again after so many others, as far as there are others. */
  private static final int APART = 12;

  private final Library library;
  private final Random random;

  /** The last games handed out, by their ids; only used on {@link #reader}. */
  private final Deque<String> recent = new ArrayDeque<>();

  /** The last game came from the library though it was played not long ago. */
  private boolean repeated;

  private final ExecutorService reader =
      Executors.newSingleThreadExecutor(
          r -> {
            Thread t = new Thread(r, "practice-games");
            t.setDaemon(true);
            return t;
          });

  public GameShelf(Library library, Random random) {
    this.library = library;
    this.random = random;
  }

  /** The games of the library now: some may have been added since the last question. */
  private CompletableFuture<List<OpeningDatabase.GameRef>> list() {
    CompletableFuture<List<OpeningDatabase.GameRef>> asked = new CompletableFuture<>();
    library.games(asked::complete);
    return asked;
  }

  /** The thread the drills prepare questions on. */
  public java.util.concurrent.Executor thread() {
    return reader;
  }

  /**
   * A random 19x19 game that {@code wanted} accepts, of the library when it has one. While all of
   * those were just played, every other one is one of the app's own, or a library of a few games
   * without anything to ask about would be searched for ever.
   *
   * @param shortest the fewest moves it must have
   */
  public CompletableFuture<PlayedGame> next(Predicate<GameMetadata> wanted, int shortest) {
    return list().thenApplyAsync(refs -> remembered(pick(refs, wanted, shortest)), reader);
  }

  private PlayedGame remembered(PlayedGame game) {
    recent.remove(game.id());
    recent.addLast(game.id());
    if (recent.size() > APART) recent.removeFirst();
    return game;
  }

  private PlayedGame pick(
      List<OpeningDatabase.GameRef> refs, Predicate<GameMetadata> wanted, int shortest) {
    if (!refs.isEmpty()) {
      OpeningDatabase.GameRef again = null;
      for (int i = 0; i < TRIES; i++) {
        OpeningDatabase.GameRef ref = refs.get(random.nextInt(refs.size()));
        GameMetadata info = ref.metadata();
        if (!ref.hasRecord() || info.width() != 19 || info.height() != 19) continue;
        if (!wanted.test(info)) continue;
        if (recent.contains(String.valueOf(ref.id()))) {
          again = ref;
          continue;
        }
        PlayedGame game = read(ref);
        if (game == null || game.length() < shortest) continue;
        repeated = false;
        return game;
      }
      PlayedGame game = again == null || repeated ? null : read(again);
      repeated = game != null && game.length() >= shortest;
      if (repeated) return game;
    }
    List<PlayedGame> classics =
        Classics.games().stream().filter(g -> g.length() >= shortest).toList();
    List<PlayedGame> fitting = classics.stream().filter(g -> wanted.test(g.info())).toList();
    List<PlayedGame> all = fitting.isEmpty() ? classics : fitting;
    List<PlayedGame> others = all.stream().filter(g -> !recent.contains(g.id())).toList();
    List<PlayedGame> from = others.isEmpty() ? all : others;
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
