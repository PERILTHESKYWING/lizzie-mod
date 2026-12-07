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

  private final AnalysisDiskCache cache;
  private final Function<BoardHistoryList, String> namespaceOf;
  private final ExecutorService worker;
  private BoardHistoryList tracked;

  AnalysisCacheController(AnalysisDiskCache cache, Function<BoardHistoryList, String> namespaceOf) {
    this.cache = cache;
    this.namespaceOf = namespaceOf;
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
    if (history == null || history == tracked) return 0;
    save(tracked);
    tracked = history;
    return fill(history);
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
    String namespace = namespaceOf.apply(history);
    if (namespace == null) return;
    Map<AnalysisDiskCache.Key, String> analyses = new LinkedHashMap<>();
    for (BoardHistoryNode node : nodes(history.getStart())) {
      BoardData data = node.getData();
      if (data == null || data.isChanged) continue;
      String payload = AnalysisPayloads.primary(data);
      if (payload == null) continue;
      AnalysisDiskCache.Key key = AnalysisDiskCache.key(node, namespace);
      if (key != null) analyses.put(key, payload);
    }
    if (analyses.isEmpty()) return;
    worker.execute(
        () -> {
          int written = cache.putAll(analyses);
          if (written > 0) LOG.info("analysis cache stored {} positions", written);
        });
  }

  private int fill(BoardHistoryList history) {
    if (worker.isShutdown()) return 0;
    String namespace = namespaceOf.apply(history);
    if (namespace == null) return 0;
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
    if (filled > 0) LOG.info("analysis cache filled {} positions", filled);
    return filled;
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
