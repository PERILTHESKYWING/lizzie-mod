package featurecat.lizzie.boss;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.explorer.GameMetadata;
import featurecat.lizzie.explorer.GoPosition;
import featurecat.lizzie.explorer.PlayedGame;
import featurecat.lizzie.study.StudyRank;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ChallengePoolTest {
  private static final int DAN = StudyRank.dan(1).index();

  @TempDir Path folder;

  private final Deque<ChallengePool.Found> games = new ArrayDeque<>();
  private final List<Set<String>> searched = new ArrayList<>();

  private static Challenge start(Boss boss, String game, int level, int chance, boolean own) {
    GameMetadata info =
        new GameMetadata("", "", "", "", "", "", "", "", "", 19, 19, "Chinese", 7.5, 0, "");
    PlayedGame played =
        new PlayedGame(
            game, info, new GoPosition(19, 19), new int[] {60, 72}, new boolean[] {true, false});
    Set<Integer> target = boss.isLife() ? Set.of(72) : Set.of();
    return new Challenge(boss, played, true, true, target, 7.5, false, level, chance, own);
  }

  private ChallengePool pool(Challenge... shipped) {
    return new ChallengePool(
        folder.resolve("starts.jsonl"),
        () -> List.of(shipped).stream().map(start -> start.json().toString()).toList(),
        (level, known, job) -> {
          searched.add(known);
          return games.isEmpty()
              ? new CompletableFuture<>()
              : CompletableFuture.completedFuture(games.poll());
        });
  }

  @Test
  void theNearestRankThatWasNotPlayedComesFirst() {
    Challenge near = start(Boss.DRAGON, "near", DAN + 1, 50, false);
    Challenge far = start(Boss.DRAGON, "far", DAN - 6, 50, false);
    Challenge other = start(Boss.TIGER, "tiger", DAN, 50, false);
    ChallengePool pool = pool(far, other, near);
    assertEquals(near.id(), pool.take(Boss.DRAGON, DAN, List.of()).orElseThrow().id());
    assertEquals(far.id(), pool.take(Boss.DRAGON, DAN, List.of(near.id())).orElseThrow().id());
    assertEquals(
        near.id(),
        pool.take(Boss.DRAGON, DAN, List.of(near.id(), far.id())).orElseThrow().id(),
        "all were played: the one longest ago");
    assertTrue(pool.take(Boss.MONKEY, DAN, List.of()).isEmpty());
  }

  @Test
  void theBossIsAsStrongAsThePlayerWhereverTheStartCameFrom() {
    ChallengePool pool = pool(start(Boss.DRAGON, "a", DAN + 3, 60, false));
    Challenge taken = pool.take(Boss.DRAGON, DAN, List.of()).orElseThrow();
    assertEquals(DAN, taken.level(), "or the win would count for another mountain");
    assertEquals(0, taken.chance(), "nobody of this rank tried");
    assertEquals(60, pool.take(Boss.DRAGON, DAN + 3, List.of()).orElseThrow().chance());
  }

  @Test
  void whatIsFoundInTheirGamesIsKeptAndComesBeforeTheRest() {
    Challenge mine = start(Boss.TIGER, "mine", DAN, 0, true);
    games.add(new ChallengePool.Found("mine@20", List.of(mine)));
    ChallengePool pool = pool(start(Boss.TIGER, "shipped", DAN, 50, false));
    List<Throwable> heard = new ArrayList<>();
    pool.open(DAN, heard::add);
    pool.close();
    assertEquals(1, heard.size());
    assertEquals(Set.of("mine@20"), searched.get(1), "it went on with the next game");
    assertEquals(mine.id(), pool.take(Boss.TIGER, DAN, List.of()).orElseThrow().id());
    ChallengePool later = pool();
    assertTrue(later.take(Boss.TIGER, DAN, List.of()).orElseThrow().own());
    later.open(DAN, heard::add);
    assertEquals(Set.of("mine@20"), searched.get(2), "no game is looked through twice");
  }

  @Test
  void itStopsWhenEnoughAreWaiting() {
    for (int i = 0; i < ChallengePool.ENOUGH; i++) {
      List<Challenge> all = new ArrayList<>();
      for (Boss boss : ChallengePool.FOUND) all.add(start(boss, "g" + i, DAN, 0, false));
      games.add(new ChallengePool.Found("g" + i, all));
    }
    games.add(new ChallengePool.Found("more", List.of()));
    ChallengePool pool = pool();
    pool.open(DAN, failure -> {});
    assertEquals(1, games.size());
    pool.open(DAN, failure -> {});
    assertEquals(1, games.size(), "nor does it start again");
    pool.open(DAN + 5, failure -> {});
    assertEquals(0, games.size(), "but it does for another rank");
  }

  @Test
  void whatWentWrongIsSaidAndEndsTheSearch() {
    List<Throwable> heard = new ArrayList<>();
    ChallengePool pool =
        new ChallengePool(
            folder.resolve("starts.jsonl"),
            List::of,
            (level, known, job) -> CompletableFuture.failedFuture(new IOException("no engine")));
    pool.open(DAN, heard::add);
    assertInstanceOf(IOException.class, heard.get(0));
    assertEquals(1, heard.size());
  }

  @Test
  void aBrokenLineDoesNotCostTheOthers() throws IOException {
    Challenge good = start(Boss.MONKEY, "good", DAN, 0, false);
    Files.writeString(folder.resolve("starts.jsonl"), "{oops\n\n" + good.json() + "\n");
    assertEquals(good.id(), pool().take(Boss.MONKEY, DAN, List.of()).orElseThrow().id());
  }

  @Test
  void theSummitTakesAStoneLessOnEveryMountain() {
    ChallengePool pool = pool();
    Challenge best = pool.take(Boss.IMMORTAL, 28, List.of()).orElseThrow();
    assertEquals(2, best.game().info().handicap());
    assertEquals(0.5, best.komi(), 1e-9);
    assertFalse(best.position().isBlackToMove());
    assertTrue(best.black());
    for (int level = 1; level <= 28; level++) {
      Challenge start = Summit.start(level);
      int stones = 0;
      for (byte cell : start.position().copyCells()) if (cell == GoPosition.BLACK) stones++;
      assertEquals(start.game().info().handicap(), stones);
      assertTrue(Math.abs(start.komi()) < 150, "KataGo takes no more");
      Challenge read = Challenge.read(new JSONObject(start.json().toString()));
      assertEquals(start.id(), read.id());
      assertEquals(start.query().json().toMap(), read.query().json().toMap());
    }
  }

  @Test
  void theShippedStartsCanAllBePlayed() {
    for (String line : ChallengePool.shipped()) {
      Challenge start = Challenge.read(new JSONObject(line));
      assertTrue(start.chance() > 0 && start.chance() < 100, line);
      assertFalse(start.japanese());
      for (int stone : start.target()) {
        boolean black = start.position().get(stone) == GoPosition.BLACK;
        assertEquals(start.black() == (start.boss() == Boss.TIGER), black, start.id());
      }
    }
  }
}
