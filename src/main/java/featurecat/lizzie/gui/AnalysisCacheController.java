package featurecat.lizzie.gui;

import featurecat.lizzie.analysis.AnalysisDiskCache;
import featurecat.lizzie.logging.LogCategories;
import featurecat.lizzie.rules.AnalysisPayloads;
import featurecat.lizzie.rules.BoardData;
import featurecat.lizzie.rules.BoardHistoryList;
import featurecat.lizzie.rules.BoardHistoryNode;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Keeps the analysis of the games shown in the main window in an {@link AnalysisDiskCache}, and
 * fills the positions of a game that is opened from it, so a game opened again shows its winrate
 * graph and candidates at once and the automatic quick analysis has nothing left to do.
 *
 * <p>Board data is read and written on the event thread only; the cache file belongs to one worker
 * thread. A game's analysis is stored when another game is opened, when its quick analysis finishes
 * and when the app exits. Results marked stale by a komi or rule change are not stored.
 */
final class AnalysisCacheController {
  private static final Logger LOG = LoggerFactory.getLogger(LogCategories.ENGINE);
  static final long FILL_WAIT_MILLIS = 500;
  static final int RETRY_MILLIS = 250;
  static final int MAX_RETRIES = 240;

  /** Runs a task on the event thread after a delay. */
  interface Retry {
    void after(int millis, Runnable task);
  }

  private final AnalysisDiskCache cache;
  private final Function<BoardHistoryList, AnalysisDiskCache.Scope> scopeOf;
  private final Retry retry;
  private final Runnable onLateFill;
  private final ExecutorService worker;
  private BoardHistoryList tracked;
  private boolean fillPending;
  private int retriesLeft;
  private boolean retryScheduled;

  /**
   * {@code scopeOf} returns null while no engine is loaded; a game opened then is filled by {@code
   * retry} as soon as one is, and {@code onLateFill} runs after such a late fill.
   */
  AnalysisCacheController(
      AnalysisDiskCache cache,
      Function<BoardHistoryList, AnalysisDiskCache.Scope> scopeOf,
      Retry retry,
      Runnable onLateFill) {
    this.cache = cache;
    this.scopeOf = scopeOf;
    this.retry = retry;
    this.onLateFill = onLateFill;
    this.worker =
        Executors.newSingleThreadExecutor(
            r -> {
              Thread t = new Thread(r, "analysis-cache");
              t.setDaemon(true);
              t.setPriority(Thread.NORM_PRIORITY - 1);
              return t;
            });
    worker.execute(cache::open);
  }

  /**
   * A game was opened in the main window: stores the analysis of the game shown before and fills
   * this one's positions that have none. Returns how many positions were filled.
   */
  int gameOpened(BoardHistoryList history) {
    if (history == null) return 0;
    if (history != tracked) {
      save(tracked);
      tracked = history;
      fillPending = true;
      retriesLeft = MAX_RETRIES;
    } else if (fillPending && retriesLeft <= 0) {
      // Asked again after giving up, such as when an engine that took minutes to tune is ready.
      retriesLeft = MAX_RETRIES;
    }
    return fillWhenReady();
  }

  private int fillWhenReady() {
    if (!fillPending || retriesLeft <= 0 || worker.isShutdown()) return 0;
    BoardHistoryList history = tracked;
    AnalysisDiskCache.Scope scope = scopeOf.apply(history);
    if (scope != null) {
      fillPending = false;
      return fill(history, scope.namespace());
    }
    if (!retryScheduled) {
      retryScheduled = true;
      retry.after(
          RETRY_MILLIS,
          () -> {
            retryScheduled = false;
            if (tracked != history) return;
            retriesLeft--;
            if (fillWhenReady() > 0) onLateFill.run();
          });
    }
    return 0;
  }

  /** Stores the analysis of the game shown now. */
  void saveCurrent() {
    save(tracked);
  }

  /** Stores the game shown now and waits up to {@code millis} for the cache to be written. */
  void saveAndFlush(long millis) {
    saveCurrent();
    worker.shutdown();
    try {
      worker.awaitTermination(millis, TimeUnit.MILLISECONDS);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    }
  }

  private void save(BoardHistoryList history) {
    if (history == null || worker.isShutdown()) return;
    AnalysisDiskCache.Scope scope = scopeOf.apply(history);
    if (scope == null) return;
    Map<AnalysisDiskCache.Key, String> analyses = new LinkedHashMap<>();
    for (BoardHistoryNode node : nodes(history.getStart())) {
      BoardData data = node.getData();
      // Only this engine's results: not a previous engine's, nor ones stale after a komi change.
      if (data == null || data.isChanged || !scope.engineName().equals(data.engineName)) continue;
      String payload = AnalysisPayloads.primary(data);
      if (payload == null) continue;
      AnalysisDiskCache.Key key = AnalysisDiskCache.key(node, scope.namespace());
      if (key != null) analyses.put(key, payload);
    }
    if (analyses.isEmpty()) return;
    worker.execute(
        () -> {
          int written = cache.putAll(analyses);
          if (written > 0) LOG.info("analysis cache stored {} positions", written);
        });
  }

  private int fill(BoardHistoryList history, String namespace) {
    long started = System.nanoTime();
    Map<AnalysisDiskCache.Key, List<BoardHistoryNode>> missing = new LinkedHashMap<>();
    for (BoardHistoryNode node : nodes(history.getStart())) {
      BoardData data = node.getData();
      if (data == null || data.hasDisplayablePrimaryAnalysis()) continue;
      AnalysisDiskCache.Key key = AnalysisDiskCache.key(node, namespace);
      if (key != null) missing.computeIfAbsent(key, k -> new ArrayList<>()).add(node);
    }
    if (missing.isEmpty()) return 0;
    Map<AnalysisDiskCache.Key, String> found;
    Future<Map<AnalysisDiskCache.Key, String>> lookup =
        worker.submit(() -> cache.getAll(missing.keySet()));
    try {
      found = lookup.get(FILL_WAIT_MILLIS, TimeUnit.MILLISECONDS);
    } catch (Exception slowOrFailed) {
      lookup.cancel(false);
      LOG.info("analysis cache lookup skipped", slowOrFailed);
      return 0;
    }
    int filled = 0;
    for (Map.Entry<AnalysisDiskCache.Key, String> hit : found.entrySet()) {
      for (BoardHistoryNode node : missing.get(hit.getKey())) {
        BoardData data = node.getData();
        if (data.hasDisplayablePrimaryAnalysis()) continue;
        AnalysisPayloads.applyPrimary(data, hit.getValue());
        if (data.hasDisplayablePrimaryAnalysis()) filled++;
      }
    }
    if (filled > 0)
      LOG.info(
          "analysis cache filled {} positions in {} ms",
          filled,
          (System.nanoTime() - started) / 1_000_000);
    return filled;
  }

  /** The production {@link Retry}: a one-shot Swing timer. */
  static void retryOnEventThread(int millis, Runnable task) {
    javax.swing.Timer timer = new javax.swing.Timer(millis, e -> task.run());
    timer.setRepeats(false);
    timer.start();
  }

  /** Every node of the game, main line and variations. */
  static List<BoardHistoryNode> nodes(BoardHistoryNode root) {
    List<BoardHistoryNode> all = new ArrayList<>();
    if (root == null) return all;
    Deque<BoardHistoryNode> todo = new ArrayDeque<>();
    todo.push(root);
    while (!todo.isEmpty()) {
      BoardHistoryNode node = todo.pop();
      all.add(node);
      List<BoardHistoryNode> children = node.getVariations();
      for (int i = children.size() - 1; i >= 0; i--) todo.push(children.get(i));
    }
    return all;
  }
}
