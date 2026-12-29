package featurecat.lizzie.explorer;

import java.io.IOException;
import java.time.LocalDate;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * One import of Fox accounts' games (see {@link OpeningImporter#importFox}).
 *
 * <p>Waiting for Fox, not indexing, is what takes time, so records download on {@link
 * OpeningImporter.FoxOptions#downloads()} threads at once. Everything else (game lists, cleaning
 * the records, indexing, the database) stays on the importing thread, and games are indexed in list
 * order. At most two downloads per thread are queued ahead, so a cancel stops quickly and memory
 * stays small.
 *
 * <p>Games outside the dates are skipped before they are downloaded, using the dates in the game
 * list; an account's list is read only until a whole page is older than the first day. A game that
 * appears in several accounts' lists (two of the players were imported) downloads once, and a game
 * an earlier import stored is not downloaded at all: it only joins this import's collection.
 */
final class FoxImport {
  /** Why nothing came of a name that Fox does not know. */
  static final String NO_ACCOUNT = "no Fox account with this name";

  private static final Logger LOG = LoggerFactory.getLogger(FoxImport.class);
  private static final long CANCEL_POLL_MILLIS = 100;

  private record Pending(String account, String label, int year, Future<String> record) {}

  private final OpeningImporter importer;
  private final OpeningDatabase db;
  private final String collectionName;
  private final OpeningImporter.FoxOptions options;
  private final OpeningImporter.FoxSource source;
  private final OpeningImporter.Progress progress;
  private final BooleanSupplier cancelled;
  private final Map<Integer, Integer> collectionOfYear = new HashMap<>();
  private final Set<String> queued = new HashSet<>();
  private Map<String, OpeningDatabase.StoredFoxGame> stored = Map.of();
  private final ArrayDeque<Pending> inFlight = new ArrayDeque<>();
  private ExecutorService downloads;
  private boolean stopped;
  private int total;
  private int done;

  FoxImport(
      OpeningImporter importer,
      OpeningDatabase db,
      String collectionName,
      OpeningImporter.FoxOptions options,
      OpeningImporter.FoxSource source,
      OpeningImporter.Progress progress,
      BooleanSupplier cancelled) {
    this.importer = importer;
    this.db = db;
    this.collectionName = collectionName.trim();
    this.options = options;
    this.source = source;
    this.progress = progress;
    this.cancelled = cancelled;
  }

  OpeningImporter.Report run(List<String> accounts) throws IOException {
    Set<String> named = new LinkedHashSet<>();
    for (String account : accounts) if (!account.isBlank()) named.add(account.trim());
    total = Math.max(1, named.size() * options.gamesPerAccount());
    if (!options.collectionPerYear()) collectionOf(0);
    stored = db.foxGames();
    AtomicInteger thread = new AtomicInteger();
    downloads =
        Executors.newFixedThreadPool(
            options.downloads(),
            r -> {
              Thread t = new Thread(r, "fox-download-" + thread.incrementAndGet());
              t.setDaemon(true);
              return t;
            });
    int accountsDone = 0;
    Set<String> imported = new HashSet<>();
    try {
      for (String name : named) {
        if (!imported.add(name)) continue; // already imported as a linked account
        importAccount(name);
        accountsDone++;
        if (stopped) break;
        for (String linked : linkedAccounts(name)) {
          if (stopped || !imported.add(linked)) continue;
          // A linked account that was typed too is already counted in the total.
          if (!named.contains(linked)) total += options.gamesPerAccount();
          importAccount(linked);
          accountsDone++;
        }
        if (stopped) break;
      }
      if (!stopped) drainTo(0);
      importer.finish();
    } catch (IOException | RuntimeException e) {
      db.rollback();
      throw e;
    } finally {
      downloads.shutdownNow();
    }
    progress.update(done, total, importer.added(), "");
    return importer.report(accountsDone, stopped);
  }

  private void importAccount(String name) throws OpeningImporter.NotSaved {
    int taken = 0;
    try {
      taken = queueAccount(name);
    } catch (OpeningImporter.NotSaved e) {
      throw e;
    } catch (IOException | RuntimeException e) {
      importer.fail("fox:" + name, e);
    }
    // The account had fewer games in range than the limit: the bar should not wait for them.
    total = Math.max(1, total - (options.gamesPerAccount() - taken));
  }

  /** The player's other accounts to import after {@code name}; a failed lookup only logs. */
  private List<String> linkedAccounts(String name) {
    if (!options.linkedAccounts() || isCancelled()) return List.of();
    try {
      List<String> linked = new ArrayList<>();
      for (String other : source.linkedAccounts(name)) {
        if (other != null && !other.isBlank()) linked.add(other.trim());
      }
      FoxLinks.remember(db.directory(), name, linked);
      return linked;
    } catch (IOException | RuntimeException e) {
      LOG.info("Fox import: no linked account for {}: {}", name, e.toString());
      return List.of();
    }
  }

  /**
   * Queues the account's newest games within the dates.
   *
   * @return how many of its games were taken
   */
  private int queueAccount(String name) throws IOException {
    String uid = source.findUid(name);
    if (uid == null || uid.isEmpty()) throw new IOException(NO_ACCOUNT);
    String after = "0";
    Set<String> seen = new HashSet<>();
    int taken = 0;
    while (taken < options.gamesPerAccount()) {
      List<OpeningImporter.FoxGame> page = source.games(uid, after);
      if (page.isEmpty()) break;
      boolean allTooOld = options.from() != null;
      for (OpeningImporter.FoxGame game : page) {
        if (isCancelled()) return taken;
        LocalDate date = game.date();
        if (date == null || options.from() == null || !date.isBefore(options.from())) {
          allTooOld = false;
        }
        if (!seen.add(game.id()) || !inDates(date)) continue;
        if (taken >= options.gamesPerAccount()) break;
        taken++;
        String label = "fox:" + name + ":" + game.id();
        if (!queued.add(game.id()) || reuseStored(game.id(), date)) {
          importer.skippedDuplicate();
          done++;
          progress.update(done, total, importer.added(), name);
          continue;
        }
        drainTo(2 * options.downloads() - 1);
        if (stopped) return taken;
        String id = game.id();
        inFlight.add(
            new Pending(
                name,
                label,
                date == null ? 0 : date.getYear(),
                downloads.submit(() -> source.download(id))));
      }
      // The list is newest first: once a whole page is older than the first day, so is the rest.
      if (allTooOld) break;
      String last = page.get(page.size() - 1).id();
      if (last.equals(after)) break;
      after = last;
    }
    return taken;
  }

  /**
   * Adds a game that an earlier import already stored to this import's collection, so it is not
   * downloaded again. A stored copy cut at the first 100 moves is downloaded again when this import
   * keeps whole games (a game that really ended at move 100 is too, harmlessly).
   *
   * @return true when the stored copy was used
   */
  private boolean reuseStored(String id, LocalDate date) {
    OpeningDatabase.StoredFoxGame have = stored.get(id);
    if (have == null) return false;
    if (options.maxMoves() == 0 && have.moves() == SgfGameIndexer.PREFIX_MOVES) return false;
    db.linkGame(have.id(), collectionOf(date != null ? date.getYear() : have.year()));
    return true;
  }

  private boolean inDates(LocalDate date) {
    if (date == null) return true; // unknown dates are kept; the SGF date still names the year
    if (options.from() != null && date.isBefore(options.from())) return false;
    return options.to() == null || !date.isAfter(options.to());
  }

  /** Indexes finished downloads, oldest first, until at most {@code limit} are left. */
  private void drainTo(int limit) throws IOException {
    while (inFlight.size() > limit && !stopped) {
      Pending next = inFlight.peekFirst();
      String record;
      try {
        record = await(next.record());
      } catch (ExecutionException e) {
        inFlight.removeFirst();
        Throwable cause = e.getCause() == null ? e : e.getCause();
        importer.fail(
            next.label(), cause instanceof Exception ex ? ex : new IOException(cause.toString()));
        advance(next);
        continue;
      }
      if (record == null) return; // cancelled
      inFlight.removeFirst();
      try {
        importer.importText(
            source.toSgf(record),
            next.label(),
            metadata -> collectionOf(next.year() > 0 ? next.year() : metadata.year()));
      } catch (OpeningImporter.NotSaved e) {
        throw e;
      } catch (IOException | RuntimeException e) {
        importer.fail(next.label(), e);
      }
      advance(next);
    }
  }

  private void advance(Pending finished) {
    done++;
    progress.update(done, total, importer.added(), finished.account());
  }

  /** The download's result, or null when the import was cancelled while waiting. */
  private String await(Future<String> record) throws ExecutionException {
    while (true) {
      if (isCancelled()) return null;
      try {
        return record.get(CANCEL_POLL_MILLIS, TimeUnit.MILLISECONDS);
      } catch (TimeoutException e) {
        // poll the cancel flag again
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
        stopped = true;
        return null;
      }
    }
  }

  private boolean isCancelled() {
    if (!stopped && cancelled.getAsBoolean()) {
      stopped = true;
      for (Pending p : inFlight) p.record().cancel(true);
      inFlight.clear();
    }
    return stopped;
  }

  /** The collection for games of {@code year} (0: unknown), created when first needed. */
  private int collectionOf(int year) {
    int key = options.collectionPerYear() ? year : 0;
    Integer id = collectionOfYear.get(key);
    if (id == null) {
      try {
        id = db.createCollection(key == 0 ? collectionName : collectionName + " " + key);
      } catch (IOException e) {
        throw new java.io.UncheckedIOException(e);
      }
      collectionOfYear.put(key, id);
    }
    return id;
  }
}
