package featurecat.lizzie.explorer;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Owns the {@link OpeningDatabase} on one background thread. Every database read and write runs on
 * that thread, so the database needs no locks; results are handed to {@code callbacks} (the Swing
 * event thread in the application, a direct executor in tests).
 *
 * <p>Queries are coalesced: when the board changes faster than queries finish, only the newest
 * request is answered.
 */
public final class OpeningExplorerService implements AutoCloseable {
  private static final Logger LOGGER = LoggerFactory.getLogger(OpeningExplorerService.class);

  /** Result of a query: the statistics plus the position they were computed for. */
  public record QueryResult(CanonicalPosition position, OpeningStats stats, String error) {}

  /** A running import that can be cancelled. */
  public static final class ImportHandle {
    private final AtomicBoolean cancelled = new AtomicBoolean();

    public void cancel() {
      cancelled.set(true);
    }

    public boolean isCancelled() {
      return cancelled.get();
    }
  }

  private final Path directory;
  private final java.util.concurrent.Executor callbacks;
  private final ExecutorService worker;
  private final AtomicLong latestQuery = new AtomicLong();
  private OpeningDatabase db; // worker thread only
  private IOException openFailure; // worker thread only

  /**
   * What the board and the user ask. An import, which can wait for Fox for minutes, answers them
   * between two games, so that the explorer goes on working meanwhile.
   */
  private final Queue<Runnable> questions = new ConcurrentLinkedQueue<>();

  private volatile Runnable changed = () -> {};
  private int toldGeneration; // worker thread only
  private volatile int changes; // written on the worker thread

  public OpeningExplorerService(Path directory, java.util.concurrent.Executor callbacks) {
    this.directory = directory;
    this.callbacks = callbacks;
    this.worker =
        Executors.newSingleThreadExecutor(
            r -> {
              Thread t = new Thread(r, "opening-explorer");
              t.setDaemon(true);
              t.setPriority(Thread.NORM_PRIORITY - 1);
              return t;
            });
  }

  public Path directory() {
    return directory;
  }

  /** Hears of every change to the games, whoever made it, on the callbacks' thread. */
  public void onChange(Runnable listener) {
    changed = listener;
  }

  /** How often the games have changed since the start. */
  public int changes() {
    return changes;
  }

  /** Work that may change the library. */
  private void work(Runnable work) {
    worker.execute(
        () -> {
          work.run();
          tellChange();
        });
  }

  private void tellChange() {
    if (db == null || db.generation() == toldGeneration) return;
    toldGeneration = db.generation();
    changes++;
    callbacks.execute(changed);
  }

  private void ask(Runnable question) {
    questions.add(question);
    worker.execute(this::answerQuestions);
  }

  private void answerQuestions() {
    for (Runnable next = questions.poll(); next != null; next = questions.poll()) next.run();
  }

  /** Whether an import is to stop; it asks between any two games. */
  private boolean stops(ImportHandle handle) {
    answerQuestions();
    return handle.isCancelled();
  }

  private OpeningDatabase db() throws IOException {
    if (db != null && db.changedOutside()) {
      LOGGER.info("Another copy of the app changed the library: reading it again");
      db = null;
      toldGeneration = -1;
    }
    if (db == null) {
      if (openFailure != null) throw openFailure;
      try {
        db = OpeningDatabase.open(directory);
      } catch (IOException | RuntimeException e) {
        IOException failure = e instanceof IOException io ? io : new IOException(e.getMessage(), e);
        if (toldGeneration >= 0) openFailure = failure; // read again later: it was fine before
        LOGGER.warn("Opening database at {} could not be opened", directory, e);
        throw failure;
      }
    }
    if (toldGeneration < 0) tellChange();
    return db;
  }

  public void query(
      CanonicalPosition position,
      OpeningFilter filter,
      boolean includeVariations,
      Consumer<QueryResult> result) {
    long ticket = latestQuery.incrementAndGet();
    ask(
        () -> {
          if (ticket != latestQuery.get()) return; // superseded
          QueryResult r;
          try {
            r =
                new QueryResult(
                    position, db().query(position.key(), filter, includeVariations), null);
          } catch (IOException | RuntimeException e) {
            r =
                new QueryResult(
                    position,
                    OpeningStats.empty(position.key(), includeVariations),
                    e.getMessage());
          }
          QueryResult answer = r;
          if (ticket == latestQuery.get()) callbacks.execute(() -> result.accept(answer));
        });
  }

  public void collections(Consumer<List<OpeningDatabase.Collection>> result) {
    worker.execute(
        () -> {
          List<OpeningDatabase.Collection> list;
          try {
            list = db().collections();
          } catch (IOException | RuntimeException e) {
            list = List.of();
          }
          List<OpeningDatabase.Collection> answer = list;
          callbacks.execute(() -> result.accept(answer));
        });
  }

  /** Creates (or finds) the collection {@code name}, then imports {@code files} into it. */
  public ImportHandle importFiles(
      List<Path> files,
      String collectionName,
      boolean includeVariations,
      OpeningImporter.Progress progress,
      Consumer<OpeningImporter.Report> done,
      Consumer<String> failed) {
    ImportHandle handle = new ImportHandle();
    work(
        () -> {
          try {
            OpeningDatabase d = db();
            int collection = d.createCollection(collectionName);
            OpeningImporter.Report report =
                OpeningImporter.importFiles(
                    d,
                    files,
                    collection,
                    includeVariations,
                    (a, b, c, n) -> callbacks.execute(() -> progress.update(a, b, c, n)),
                    () -> stops(handle));
            callbacks.execute(() -> done.accept(report));
          } catch (IOException | RuntimeException e) {
            LOGGER.warn("Opening import failed", e);
            String message = e.getMessage() == null ? e.toString() : e.getMessage();
            callbacks.execute(() -> failed.accept(message));
          }
        });
    return handle;
  }

  /**
   * Imports game records given as text; see {@link OpeningImporter#importRecords}.
   *
   * @param label what the games are said to come from
   */
  public ImportHandle importRecords(
      List<String> records,
      String label,
      String collectionName,
      Consumer<OpeningImporter.Report> done,
      Consumer<String> failed) {
    ImportHandle handle = new ImportHandle();
    work(
        () -> {
          try {
            OpeningDatabase d = db();
            OpeningImporter.Report report =
                OpeningImporter.importRecords(
                    d, records, label, d.createCollection(collectionName));
            callbacks.execute(() -> done.accept(report));
          } catch (IOException | RuntimeException e) {
            LOGGER.warn("Taking in games failed", e);
            String message = e.getMessage() == null ? e.toString() : e.getMessage();
            callbacks.execute(() -> failed.accept(message));
          }
        });
    return handle;
  }

  /**
   * Imports Fox games into the collection {@code collectionName}, or into one collection per year
   * (see {@link OpeningImporter#importFox}).
   */
  public ImportHandle importFox(
      List<String> accounts,
      String collectionName,
      OpeningImporter.FoxOptions options,
      OpeningImporter.FoxSource source,
      OpeningImporter.Progress progress,
      Consumer<OpeningImporter.Report> done,
      Consumer<String> failed) {
    ImportHandle handle = new ImportHandle();
    work(
        () -> {
          try {
            OpeningImporter.Report report =
                OpeningImporter.importFox(
                    db(),
                    accounts,
                    collectionName,
                    options,
                    source,
                    (a, b, c, n) -> callbacks.execute(() -> progress.update(a, b, c, n)),
                    () -> stops(handle));
            callbacks.execute(() -> done.accept(report));
          } catch (IOException | RuntimeException e) {
            LOGGER.warn("Fox import failed", e);
            String message = e.getMessage() == null ? e.toString() : e.getMessage();
            callbacks.execute(() -> failed.accept(message));
          }
        });
    return handle;
  }

  /**
   * Combines collections into the collection {@code name}; see {@link
   * OpeningDatabase#mergeCollections}.
   */
  public void mergeCollections(
      java.util.Set<Integer> ids,
      String name,
      java.util.function.IntConsumer done,
      Consumer<String> failed) {
    java.util.Set<Integer> sources = java.util.Set.copyOf(ids);
    work(
        () -> {
          try {
            int target = db().mergeCollections(sources, name);
            callbacks.execute(() -> done.accept(target));
          } catch (IOException | RuntimeException e) {
            LOGGER.warn("Combining opening collections failed", e);
            String message = e.getMessage() == null ? e.toString() : e.getMessage();
            callbacks.execute(() -> failed.accept(message));
          }
        });
  }

  public void deleteCollection(int id, Runnable done, Consumer<String> failed) {
    work(
        () -> {
          try {
            db().deleteCollection(id);
            callbacks.execute(done);
          } catch (IOException | RuntimeException e) {
            String message = e.getMessage() == null ? e.toString() : e.getMessage();
            callbacks.execute(() -> failed.accept(message));
          }
        });
  }

  /** Games behind one statistics row; see {@link OpeningDatabase#gamesPlaying}. */
  public void gamesPlaying(
      PositionKey key,
      int canonicalMove,
      OpeningFilter filter,
      boolean includeVariations,
      int limit,
      Consumer<List<OpeningDatabase.GameRef>> result) {
    ask(
        () -> {
          List<OpeningDatabase.GameRef> list;
          try {
            list = db().gamesPlaying(key, canonicalMove, filter, includeVariations, limit);
          } catch (IOException | RuntimeException e) {
            LOGGER.warn("Listing opening games failed", e);
            list = List.of();
          }
          List<OpeningDatabase.GameRef> answer = list;
          callbacks.execute(() -> result.accept(answer));
        });
  }

  /** Players, ranks, events and years found in the given collections. */
  public void facets(java.util.Set<Integer> collections, Consumer<OpeningDatabase.Facets> result) {
    ask(
        () -> {
          OpeningDatabase.Facets f;
          try {
            f = db().facets(collections);
          } catch (IOException | RuntimeException e) {
            f =
                new OpeningDatabase.Facets(
                    java.util.Map.of(),
                    java.util.Map.of(),
                    java.util.Map.of(),
                    java.util.Map.of(),
                    0);
          }
          OpeningDatabase.Facets answer = f;
          callbacks.execute(() -> result.accept(answer));
        });
  }

  /** The stored record of a game, or null. */
  public void record(int gameId, Consumer<String> result) {
    ask(
        () -> {
          String text;
          try {
            text = db().record(gameId);
          } catch (IOException | RuntimeException e) {
            LOGGER.warn("Reading game record {} failed", gameId, e);
            text = null;
          }
          String answer = text;
          callbacks.execute(() -> result.accept(answer));
        });
  }

  /** Every game the filter selects, newest first; see {@link OpeningDatabase#games}. */
  public void games(OpeningFilter filter, Consumer<List<OpeningDatabase.GameRef>> result) {
    worker.execute(
        () -> {
          List<OpeningDatabase.GameRef> list;
          try {
            list = db().games(filter);
          } catch (IOException | RuntimeException e) {
            LOGGER.warn("Listing games failed", e);
            list = List.of();
          }
          List<OpeningDatabase.GameRef> answer = list;
          callbacks.execute(() -> result.accept(answer));
        });
  }

  /**
   * The stored record of a game, or null, for a caller on another background thread: waits for the
   * database's thread without going through the callback executor.
   */
  public String recordNow(int gameId) throws IOException {
    return now(database -> database.record(gameId));
  }

  /** Something read from the database or done to it, on its own thread. */
  public interface Work<T> {
    T on(OpeningDatabase database) throws IOException;
  }

  /** Runs {@code work} on the database's thread and waits; never for the event thread. */
  public <T> T now(Work<T> work) throws IOException {
    try {
      return java.util.concurrent.CompletableFuture.supplyAsync(
              () -> {
                try {
                  return work.on(db());
                } catch (IOException e) {
                  throw new java.io.UncheckedIOException(e);
                } finally {
                  tellChange();
                }
              },
              worker)
          .get();
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new IOException("Interrupted while waiting for the library", e);
    } catch (java.util.concurrent.ExecutionException e) {
      Throwable cause = e.getCause();
      if (cause instanceof java.io.UncheckedIOException u) throw u.getCause();
      throw new IOException(cause == null ? e.toString() : cause.getMessage(), cause);
    }
  }

  /**
   * Walks back from the newest position: the first one that games in the filter reached, as {@code
   * {index, games}} (index into {@code keys}, newest first), or {@code {-1, 0}}.
   */
  public void lastMatch(
      List<PositionKey> keys,
      OpeningFilter filter,
      boolean includeVariations,
      Consumer<int[]> result) {
    ask(
        () -> {
          int[] answer = firstMatch(keys, filter, includeVariations);
          callbacks.execute(() -> result.accept(answer));
        });
  }

  /** A board position as recorded in the game, keyed on the worker thread. */
  public record BoardPosition(
      Object identity,
      featurecat.lizzie.rules.Stone[] stones,
      featurecat.lizzie.rules.Stone[] parentStones,
      java.util.Optional<int[]> lastMove,
      boolean blackToPlay) {}

  /**
   * Keys of positions already seen, by the game node that holds them, with a hash of the stones
   * they were computed from: stones edited in place are keyed again (worker thread only).
   */
  private final java.util.Map<Object, CachedKey> keyCache = new java.util.WeakHashMap<>();

  private record CachedKey(int stonesHash, PositionKey key) {}

  /** The position's key, from the cache unless its stones changed since it was computed. */
  PositionKey keyOf(int width, int height, BoardPosition p) {
    int hash =
        31
                * (31 * java.util.Arrays.hashCode(p.stones())
                    + java.util.Arrays.hashCode(p.parentStones()))
            + Boolean.hashCode(p.blackToPlay());
    CachedKey cached = keyCache.get(p.identity());
    if (cached != null && cached.stonesHash() == hash) return cached.key();
    PositionKey key =
        BoardPositionAdapter.canonical(
                width, height, p.stones(), p.parentStones(), p.lastMove(), p.blackToPlay())
            .key();
    keyCache.put(p.identity(), new CachedKey(hash, key));
    return key;
  }

  /**
   * Like {@link #lastMatch}, but the positions' symmetry keys are computed here, off the event
   * thread, and remembered per game node: walking back through hundreds of positions on every move
   * made navigating a game stutter.
   */
  public void lastMatchOfPositions(
      int width,
      int height,
      List<BoardPosition> positions,
      OpeningFilter filter,
      boolean includeVariations,
      Consumer<int[]> result) {
    ask(
        () -> {
          List<PositionKey> keys = new java.util.ArrayList<>(positions.size());
          for (BoardPosition p : positions) keys.add(keyOf(width, height, p));
          int[] answer = firstMatch(keys, filter, includeVariations);
          callbacks.execute(() -> result.accept(answer));
        });
  }

  private int[] firstMatch(List<PositionKey> keys, OpeningFilter filter, boolean variations) {
    try {
      OpeningDatabase d = db();
      for (int i = 0; i < keys.size(); i++) {
        int games = d.query(keys.get(i), filter, variations).games();
        if (games > 0) return new int[] {i, games};
      }
    } catch (IOException | RuntimeException e) {
      LOGGER.warn("Searching the last matching position failed", e);
    }
    return new int[] {-1, 0};
  }

  public void renameCollection(int id, String name, Runnable done) {
    worker.execute(
        () -> {
          try {
            db().renameCollection(id, name);
          } catch (IOException | RuntimeException e) {
            LOGGER.warn("Renaming opening collection failed", e);
          }
          callbacks.execute(done);
        });
  }

  /** Runs {@code task} on the worker after everything submitted so far (used by tests). */
  void flush(Runnable task) {
    worker.execute(task);
  }

  @Override
  public void close() {
    worker.shutdown();
  }

  /**
   * Closes and waits until everything asked for is written. Not for the thread of the callbacks.
   *
   * @return whether it was in time
   */
  public boolean finish(long millis) throws InterruptedException {
    worker.shutdown();
    return worker.awaitTermination(millis, java.util.concurrent.TimeUnit.MILLISECONDS);
  }
}
