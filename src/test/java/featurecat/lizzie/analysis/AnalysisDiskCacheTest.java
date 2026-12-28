package featurecat.lizzie.analysis;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.Config;
import featurecat.lizzie.rules.BoardData;
import featurecat.lizzie.rules.BoardHistoryList;
import featurecat.lizzie.rules.BoardHistoryNode;
import featurecat.lizzie.rules.Stone;
import java.io.OutputStream;
import java.lang.reflect.Field;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AnalysisDiskCacheTest {
  private static final String NS = AnalysisDiskCache.namespace(7.5, "rules", "b18");
  @TempDir Path dir;

  private static AnalysisDiskCache.Key key(int i) {
    return new AnalysisDiskCache.Key(i, -i);
  }

  private static String payload(int i) {
    return "KataGo 55.0 " + (1000 + i) + " 1.5 20.0 0\nmove D4 visits 600 winrate 5500 pv D4 Q16";
  }

  @Test
  void storedAnalysesAreFoundAgainAfterARestart() {
    Path file = dir.resolve("positions.bin");
    AnalysisDiskCache cache = new AnalysisDiskCache(file, 1 << 20);
    Map<AnalysisDiskCache.Key, String> stored = new LinkedHashMap<>();
    for (int i = 0; i < 50; i++) stored.put(key(i), payload(i));
    assertEquals(50, cache.putAll(stored));

    AnalysisDiskCache restarted = new AnalysisDiskCache(file, 1 << 20);
    Map<AnalysisDiskCache.Key, String> found = restarted.getAll(List.of(key(3), key(49), key(99)));
    assertEquals(Map.of(key(3), payload(3), key(49), payload(49)), found);
  }

  @Test
  void anUnchangedAnalysisIsNotWrittenAgainAndAChangedOneReplacesIt() throws Exception {
    Path file = dir.resolve("positions.bin");
    AnalysisDiskCache cache = new AnalysisDiskCache(file, 1 << 20);
    cache.putAll(Map.of(key(1), payload(1)));
    long size = Files.size(file);
    assertEquals(0, cache.putAll(Map.of(key(1), payload(1))));
    assertEquals(size, Files.size(file));

    assertEquals(1, cache.putAll(Map.of(key(1), payload(2))));
    assertEquals(
        payload(2), new AnalysisDiskCache(file, 1 << 20).getAll(List.of(key(1))).get(key(1)));
  }

  /** The quick analysis of a game whose stored results were not found in time is a shallow one. */
  @Test
  void aShallowerAnalysisDoesNotReplaceADeeperOne() {
    AnalysisDiskCache cache = new AnalysisDiskCache(dir.resolve("positions.bin"), 1 << 20);
    String quick = "FlashAnalyze 55.0 32 1.5 20.0 0\nmove D4 visits 20 winrate 5500 pv D4 Q16";
    cache.putAll(Map.of(key(1), payload(1)));

    assertEquals(1, cache.putAll(Map.of(key(1), quick, key(2), quick)));

    assertEquals(Map.of(key(1), payload(1), key(2), quick), cache.getAll(List.of(key(1), key(2))));
  }

  @Test
  void aWriteCutOffByACrashIsDroppedAndTheRestIsKept() throws Exception {
    Path file = dir.resolve("positions.bin");
    new AnalysisDiskCache(file, 1 << 20).putAll(Map.of(key(1), payload(1), key(2), payload(2)));
    long good = Files.size(file);
    try (OutputStream out = Files.newOutputStream(file, StandardOpenOption.APPEND)) {
      out.write(new byte[] {1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 1});
    }
    AnalysisDiskCache reopened = new AnalysisDiskCache(file, 1 << 20);
    assertEquals(2, reopened.size());
    assertEquals(good, Files.size(file), "the cut-off record is trimmed");
    reopened.putAll(Map.of(key(3), payload(3)));
    assertEquals(3, new AnalysisDiskCache(file, 1 << 20).size());
  }

  @Test
  void aFileInAnotherFormatIsReplaced() throws Exception {
    Path file = Files.writeString(dir.resolve("positions.bin"), "something else entirely");
    AnalysisDiskCache cache = new AnalysisDiskCache(file, 1 << 20);
    assertEquals(0, cache.size());
    cache.putAll(Map.of(key(1), payload(1)));
    assertEquals(
        payload(1), new AnalysisDiskCache(file, 1 << 20).getAll(List.of(key(1))).get(key(1)));
  }

  @Test
  void pastItsLimitTheFileKeepsTheNewestHalf() throws Exception {
    Path file = dir.resolve("positions.bin");
    long limit = 8 * 1024;
    AnalysisDiskCache cache = new AnalysisDiskCache(file, limit);
    for (int i = 0; i < 400; i++) cache.putAll(Map.of(key(i), payload(i) + " filler " + i * 7919));
    assertTrue(Files.size(file) <= limit, "size " + Files.size(file));
    AnalysisDiskCache reopened = new AnalysisDiskCache(file, limit);
    assertTrue(reopened.getAll(List.of(key(399))).containsKey(key(399)), "newest kept");
    assertFalse(reopened.getAll(List.of(key(0))).containsKey(key(0)), "oldest dropped");
    assertEquals(reopened.size(), cache.size());
  }

  @Test
  void aGamesScopeNeedsALoadedEngineAndNamesItsRulesAndEngine() throws Exception {
    Field unsafeField = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
    unsafeField.setAccessible(true);
    sun.misc.Unsafe unsafe = (sun.misc.Unsafe) unsafeField.get(null);
    Leelaz engine = (Leelaz) unsafe.allocateInstance(Leelaz.class);
    engine.engineCommand = "katago gtp -model kata1-b18c384nbt.bin.gz";
    engine.bestMovesEnginename = "KataGo";
    Config config = (Config) unsafe.allocateInstance(Config.class);
    config.kataRules = "chinese";
    BoardHistoryList history = new BoardHistoryList(BoardData.empty(19, 19));
    history.getGameInfo().setKomi(7.5);
    assertNull(AnalysisDiskCache.scopeFor(history, null, config), "no engine");
    assertNull(AnalysisDiskCache.scopeFor(history, engine, config), "still starting");
    engine.isLoaded = true;
    AnalysisDiskCache.Scope scope = AnalysisDiskCache.scopeFor(history, engine, config);
    assertEquals("KataGo", scope.engineName());
    engine.recentRulesLine = "= {\"ko\":\"SIMPLE\"}";
    assertEquals(
        scope,
        AnalysisDiskCache.scopeFor(history, engine, config),
        "the same whether or not KataGo has reported its rules yet");

    config.kataRules = "japanese";
    assertNotEquals(scope, AnalysisDiskCache.scopeFor(history, engine, config), "rule settings");
    config.kataRules = "chinese";
    history.publishExternalRules("Japanese");
    assertNotEquals(scope, AnalysisDiskCache.scopeFor(history, engine, config), "game's rules");
    BoardHistoryList otherKomi = new BoardHistoryList(BoardData.empty(19, 19));
    otherKomi.getGameInfo().setKomi(6.5);
    assertNotEquals(scope, AnalysisDiskCache.scopeFor(otherKomi, engine, config), "komi");
    BoardHistoryList same = new BoardHistoryList(BoardData.empty(19, 19));
    same.getGameInfo().setKomi(7.5);
    assertEquals(scope, AnalysisDiskCache.scopeFor(same, engine, config));
    engine.bestMovesEnginename = "KataGo-strong";
    assertNotEquals(scope, AnalysisDiskCache.scopeFor(same, engine, config), "engine entry");
  }

  @Test
  void aPositionIsTheBoardTheSideToMoveAndTheLastMovesWithinItsNamespace() {
    BoardHistoryNode a = play(new int[][] {{3, 3}, {15, 15}, {15, 3}});
    BoardHistoryNode same = play(new int[][] {{3, 3}, {15, 15}, {15, 3}});
    BoardHistoryNode transposed = play(new int[][] {{15, 3}, {15, 15}, {3, 3}});
    assertEquals(AnalysisDiskCache.key(a, NS), AnalysisDiskCache.key(same, NS));
    assertNotEquals(
        AnalysisDiskCache.key(a, NS),
        AnalysisDiskCache.key(transposed, NS),
        "same stones, other recent moves: KataGo sees them");
    assertNotEquals(
        AnalysisDiskCache.key(a, NS),
        AnalysisDiskCache.key(a, AnalysisDiskCache.namespace(6.5, "rules", "b18")),
        "komi");
    assertNotEquals(
        AnalysisDiskCache.key(a, NS),
        AnalysisDiskCache.key(a, AnalysisDiskCache.namespace(7.5, "rules", "b28")),
        "network");
    same.getData().blackToPlay = !same.getData().blackToPlay;
    assertNotEquals(AnalysisDiskCache.key(a, NS), AnalysisDiskCache.key(same, NS), "side to move");
  }

  static BoardHistoryNode play(int[][] moves) {
    BoardHistoryNode node = new BoardHistoryNode(BoardData.empty(19, 19));
    Stone color = Stone.BLACK;
    for (int[] move : moves) {
      BoardData data = BoardData.empty(19, 19);
      System.arraycopy(node.getData().stones, 0, data.stones, 0, data.stones.length);
      data.stones[move[0] * 19 + move[1]] = color;
      data.lastMove = Optional.of(move);
      data.lastMoveColor = color;
      data.blackToPlay = color == Stone.WHITE;
      node = node.add(new BoardHistoryNode(data));
      color = color == Stone.BLACK ? Stone.WHITE : Stone.BLACK;
    }
    return node;
  }
}
