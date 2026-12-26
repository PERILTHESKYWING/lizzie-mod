package featurecat.lizzie.explorer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Fox account imports: dates, one collection per year, short games, parallel downloads. */
class FoxImportTest {
  @TempDir Path tmp;

  /** A game of distinct points from a seeded shuffle. */
  private static String game(String id, String date, int moveCount) {
    List<Integer> points = new ArrayList<>();
    for (int i = 0; i < 361; i++) points.add(i);
    Collections.shuffle(points, new Random(id.hashCode()));
    StringBuilder sb = new StringBuilder("(;SZ[19]PB[" + id + "]PW[opp]DT[" + date + "]");
    for (int i = 0; i < moveCount; i++) {
      int p = points.get(i);
      sb.append(i % 2 == 0 ? ";B[" : ";W[")
          .append((char) ('a' + p % 19))
          .append((char) ('a' + p / 19))
          .append(']');
    }
    return sb.append(')').toString();
  }

  /** Accounts whose lists are given newest first, three games a page. */
  private static class ScriptedFox implements OpeningImporter.FoxSource {
    final Map<String, List<OpeningImporter.FoxGame>> lists = new LinkedHashMap<>();
    final Map<String, String> dates = new HashMap<>();
    final Map<String, Integer> lengths = new HashMap<>();
    final Map<String, Integer> downloads = new ConcurrentHashMap<>();
    final List<String> converted = Collections.synchronizedList(new ArrayList<>());
    final Map<String, List<String>> linked = new HashMap<>();
    int pages;

    ScriptedFox account(String name, String... gamesWithDates) {
      List<OpeningImporter.FoxGame> list = new ArrayList<>();
      for (String g : gamesWithDates) {
        String[] parts = g.split("@");
        String date = parts.length > 1 ? parts[1] : "";
        list.add(
            new OpeningImporter.FoxGame(parts[0], date.isEmpty() ? null : LocalDate.parse(date)));
        dates.putIfAbsent(parts[0], date.isEmpty() ? "2026-03-03" : date);
      }
      lists.put(name, list);
      return this;
    }

    @Override
    public String findUid(String accountName) {
      return lists.containsKey(accountName) ? "uid-" + accountName : "";
    }

    @Override
    public List<OpeningImporter.FoxGame> games(String uid, String after) {
      pages++;
      List<OpeningImporter.FoxGame> all = lists.get(uid.substring(4));
      int start = 0;
      if (!after.equals("0")) {
        while (!all.get(start).id().equals(after)) start++;
        start++;
      }
      return all.subList(Math.min(start, all.size()), Math.min(start + 3, all.size()));
    }

    @Override
    public String download(String gameId) throws IOException {
      downloads.merge(gameId, 1, Integer::sum);
      return game(gameId, dates.get(gameId), lengths.getOrDefault(gameId, 40));
    }

    @Override
    public List<String> linkedAccounts(String accountName) {
      return linked.getOrDefault(accountName, List.of());
    }

    @Override
    public String toSgf(String record) {
      converted.add(record.substring(record.indexOf("PB[") + 3, record.indexOf("]PW")));
      return record;
    }
  }

  private static OpeningImporter.FoxOptions options(
      int games, String from, String to, int maxMoves, boolean perYear, int downloads) {
    return new OpeningImporter.FoxOptions(
        games,
        from == null ? null : LocalDate.parse(from),
        to == null ? null : LocalDate.parse(to),
        maxMoves,
        perYear,
        downloads);
  }

  private static OpeningImporter.FoxOptions withLinkedAccounts(OpeningImporter.FoxOptions o) {
    return new OpeningImporter.FoxOptions(
        o.gamesPerAccount(),
        o.from(),
        o.to(),
        o.maxMoves(),
        o.collectionPerYear(),
        o.downloads(),
        true);
  }

  @Test
  void aPlayersLinkedAccountIsImportedRightAfterItOnce() throws IOException {
    ScriptedFox fox =
        new ScriptedFox()
            .account("gu", "m1@2026-02-01")
            .account("xingxiu", "o2@2026-03-01", "o1@2026-01-01")
            .account("ke", "k1@2026-01-05");
    fox.linked.put("gu", List.of("xingxiu"));
    fox.linked.put("xingxiu", List.of("gu"));
    OpeningDatabase db = OpeningDatabase.open(tmp.resolve("linked"));
    OpeningImporter.Report r =
        run(
            db,
            fox,
            withLinkedAccounts(options(200, null, null, 0, false, 2)),
            "gu",
            "ke",
            "xingxiu");
    assertEquals(4, r.gamesAdded());
    assertEquals(Set.of("fox:gu:m1", "fox:xingxiu:o2", "fox:xingxiu:o1", "fox:ke:k1"), sources(db));
    assertEquals(List.of("m1", "o2", "o1", "k1"), fox.converted);
    assertEquals(6, fox.pages, "each account is listed once (its games, then the empty page)");
  }

  @Test
  void withoutTheOptionLinkedAccountsAreNotImported() throws IOException {
    ScriptedFox fox = new ScriptedFox().account("gu", "m1").account("xingxiu", "o1");
    fox.linked.put("gu", List.of("xingxiu"));
    OpeningDatabase db = OpeningDatabase.open(tmp.resolve("unlinked"));
    run(db, fox, options(200, null, null, 0, false, 2), "gu");
    assertEquals(Set.of("fox:gu:m1"), sources(db));
  }

  private OpeningImporter.Report run(
      OpeningDatabase db, ScriptedFox fox, OpeningImporter.FoxOptions options, String... accounts)
      throws IOException {
    return OpeningImporter.importFox(
        db, List.of(accounts), "Top", options, fox, (a, b, c, d) -> {}, () -> false);
  }

  private static Map<String, Integer> gamesPerCollection(OpeningDatabase db) {
    return db.collections().stream()
        .collect(
            Collectors.toMap(OpeningDatabase.Collection::name, OpeningDatabase.Collection::games));
  }

  private static Set<String> sources(OpeningDatabase db) {
    CanonicalPosition empty = CanonicalPosition.of(new GoPosition(19, 19));
    return db.gamesAt(empty.key(), OpeningFilter.ALL, 1000).stream()
        .map(GameMetadata::source)
        .collect(Collectors.toSet());
  }

  @Test
  void gamesOutsideTheDatesAreNeitherDownloadedNorImported() throws IOException {
    ScriptedFox fox =
        new ScriptedFox()
            .account(
                "ke",
                "g9@2027-01-02",
                "g8@2026-06-01",
                "g7@2025-01-01",
                "g6@2024-12-31",
                "g5@2024-11-01",
                "g4@2024-10-01",
                "g3@2024-09-01",
                "g2@2024-08-01",
                "g1@2024-07-01");
    OpeningDatabase db = OpeningDatabase.open(tmp.resolve("dates"));
    OpeningImporter.Report r =
        run(db, fox, options(200, "2025-01-01", "2026-12-31", 0, false, 2), "ke");
    assertEquals(2, r.gamesAdded());
    assertEquals(Set.of("fox:ke:g8", "fox:ke:g7"), sources(db));
    assertEquals(Set.of("g8", "g7"), fox.downloads.keySet());
    // Page 2 (g6, g5, g4) is wholly older than the first day, so page 3 is never asked for.
    assertEquals(2, fox.pages);
  }

  @Test
  void theLimitCountsOnlyGamesWithinTheDates() throws IOException {
    ScriptedFox fox =
        new ScriptedFox()
            .account("ke", "g5@2027-01-01", "g4@2026-02-01", "g3@2026-01-01", "g2@2025-05-05");
    OpeningDatabase db = OpeningDatabase.open(tmp.resolve("limit"));
    run(db, fox, options(2, null, "2026-12-31", 0, false, 2), "ke");
    assertEquals(Set.of("fox:ke:g4", "fox:ke:g3"), sources(db));
  }

  @Test
  void oneCollectionPerYearSortsGamesByTheirListDateOrElseTheirSgfDate() throws IOException {
    ScriptedFox fox =
        new ScriptedFox().account("ke", "a@2026-03-01", "b@2025-12-31", "c@2025-01-02", "d");
    fox.dates.put("d", "2025-07-07"); // no date in the list: the record's DT decides
    OpeningDatabase db = OpeningDatabase.open(tmp.resolve("years"));
    run(db, fox, options(200, null, null, 0, true, 3), "ke");
    assertEquals(Map.of("Top 2026", 1, "Top 2025", 3), gamesPerCollection(db));
  }

  @Test
  void withoutTheYearSplitEverythingGoesIntoTheNamedCollection() throws IOException {
    ScriptedFox fox = new ScriptedFox().account("ke", "a@2026-03-01", "b@2025-12-31");
    OpeningDatabase db = OpeningDatabase.open(tmp.resolve("one"));
    run(db, fox, options(200, null, null, 0, false, 3), "ke");
    assertEquals(Map.of("Top", 2), gamesPerCollection(db));
  }

  @Test
  void aGameInTwoAccountsListsDownloadsOnce() throws IOException {
    ScriptedFox fox =
        new ScriptedFox()
            .account("ke", "shared@2026-01-01", "k1@2025-01-01")
            .account("shin", "s1@2026-02-02", "shared@2026-01-01");
    OpeningDatabase db = OpeningDatabase.open(tmp.resolve("shared"));
    OpeningImporter.Report r = run(db, fox, options(200, null, null, 0, false, 3), "ke", "shin");
    assertEquals(3, r.gamesAdded());
    assertEquals(1, r.duplicates());
    assertEquals(1, fox.downloads.get("shared"));
  }

  @Test
  void shortenedGamesKeepTheirFirstMovesAndTheWholeGameLaterReplacesThem() throws IOException {
    ScriptedFox fox = new ScriptedFox().account("ke", "long@2026-01-01");
    fox.lengths.put("long", 150);
    OpeningDatabase db = OpeningDatabase.open(tmp.resolve("short"));
    run(db, fox, options(200, null, null, 100, false, 2), "ke");
    assertEquals(100, moveCount(db.record(db.lastAddedId())));

    run(db, fox, options(200, null, null, 0, false, 2), "ke");
    assertEquals(1, db.gameCount());
    assertEquals(150, moveCount(db.record(db.lastAddedId())));
  }

  private static int moveCount(String sgf) {
    return sgf.split(";[BW]\\[").length - 1;
  }

  @Test
  void gamesAnEarlierImportStoredJoinTheNewCollectionWithoutADownload() throws IOException {
    ScriptedFox fox = new ScriptedFox().account("ke", "a@2026-03-01", "b@2025-12-31");
    OpeningDatabase db = OpeningDatabase.open(tmp.resolve("again"));
    run(db, fox, options(200, null, null, 100, false, 2), "ke");
    fox.account("ke", "new@2026-05-05", "a@2026-03-01", "b@2025-12-31");
    fox.downloads.clear();

    OpeningImporter.Report r =
        OpeningImporter.importFox(
            db,
            List.of("ke"),
            "Again",
            options(200, null, null, 100, true, 2),
            fox,
            (x, y, z, w) -> {},
            () -> false);
    assertEquals(Set.of("new"), fox.downloads.keySet());
    assertEquals(1, r.gamesAdded());
    assertEquals(2, r.duplicates());
    assertEquals(3, db.gameCount());
    assertEquals(Map.of("Top", 2, "Again 2026", 2, "Again 2025", 1), gamesPerCollection(db));
    assertEquals(
        Map.of("Top", 2, "Again 2026", 2, "Again 2025", 1),
        gamesPerCollection(OpeningDatabase.open(tmp.resolve("again"))));
  }

  @Test
  void recordsDownloadInParallelAndAreIndexedInListOrder() throws IOException {
    int threads = 4;
    CountDownLatch allStarted = new CountDownLatch(threads);
    AtomicInteger concurrent = new AtomicInteger();
    AtomicInteger most = new AtomicInteger();
    ScriptedFox fox =
        new ScriptedFox() {
          @Override
          public String download(String gameId) throws IOException {
            most.accumulateAndGet(concurrent.incrementAndGet(), Math::max);
            allStarted.countDown();
            try {
              // Each download waits until four are running at once: only parallel downloads finish.
              assertTrue(allStarted.await(10, TimeUnit.SECONDS), "downloads ran one at a time");
            } catch (InterruptedException e) {
              throw new IOException(e);
            } finally {
              concurrent.decrementAndGet();
            }
            return super.download(gameId);
          }
        }.account("ke", "g8", "g7", "g6", "g5", "g4", "g3", "g2", "g1");
    OpeningDatabase db = OpeningDatabase.open(tmp.resolve("parallel"));
    OpeningImporter.Report r = run(db, fox, options(200, null, null, 0, false, threads), "ke");
    assertEquals(8, r.gamesAdded());
    assertTrue(most.get() >= threads);
    assertTrue(most.get() <= threads);
    assertEquals(List.of("g8", "g7", "g6", "g5", "g4", "g3", "g2", "g1"), fox.converted);
  }

  @Test
  void aFailedDownloadIsReportedAndTheRestStillImport() throws IOException {
    ScriptedFox fox =
        new ScriptedFox() {
          @Override
          public String download(String gameId) throws IOException {
            if (gameId.equals("bad")) throw new IOException("Fox returned no game record");
            return super.download(gameId);
          }
        }.account("ke", "a", "bad", "c");
    OpeningDatabase db = OpeningDatabase.open(tmp.resolve("fail"));
    OpeningImporter.Report r = run(db, fox, options(200, null, null, 0, false, 2), "ke");
    assertEquals(2, r.gamesAdded());
    assertEquals(1, r.failedGames());
    assertTrue(r.failures().get(0).contains("fox:ke:bad"), r.failures().toString());
    assertFalse(r.nobody());
    assertFalse(r.cancelled());
  }

  @Test
  void cancellingWhileDownloadsAreRunningStopsWithoutWaitingForThem() throws IOException {
    CountDownLatch never = new CountDownLatch(1);
    boolean[] cancel = {false};
    ScriptedFox fox =
        new ScriptedFox() {
          @Override
          public String download(String gameId) throws IOException {
            if (!gameId.equals("first")) {
              cancel[0] = true;
              try {
                never.await(); // stuck download: interrupted by the cancel
              } catch (InterruptedException e) {
                throw new IOException("interrupted");
              }
            }
            return super.download(gameId);
          }
        }.account("ke", "first", "stuck1", "stuck2");
    OpeningDatabase db = OpeningDatabase.open(tmp.resolve("cancel"));
    OpeningImporter.Report r =
        OpeningImporter.importFox(
            db,
            List.of("ke"),
            "Top",
            options(200, null, null, 0, false, 1),
            fox,
            (a, b, c, d) -> {},
            () -> cancel[0] && fox.converted.contains("first"));
    assertTrue(r.cancelled());
    assertEquals(1, r.gamesAdded());
  }
}
