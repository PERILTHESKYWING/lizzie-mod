package featurecat.lizzie.mygames;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.explorer.OpeningImporter;
import featurecat.lizzie.explorer.SgfReader;
import featurecat.lizzie.study.FakeEngine;
import featurecat.lizzie.study.StudyEngine;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class MyGamesTest {
  private static final int MOVES = 40;

  /** Fox's list comes in parts of so many games. */
  private static final int PAGE = 20;

  @TempDir Path folder;
  private final Fox fox = new Fox();
  private final FakeEngine link = new FakeEngine(MyGamesTest::answer);
  private final StudyEngine engine = new StudyEngine(() -> link);
  private final List<MyGame> ready = Collections.synchronizedList(new ArrayList<>());
  private MyGames games;

  /** So many games are kept here, or a test would have to make thousands. */
  private static final int KEPT = 60;

  private MyGames make() {
    return new MyGames(
        folder, fox, engine, Duration.ZERO, Duration.ofHours(1), Duration.ofMillis(1), KEPT);
  }

  private MyGames start(String name) {
    games = make();
    games.listen(
        new MyGames.Listener() {
          @Override
          public void changed() {}

          @Override
          public void ready(MyGame game) {
            ready.add(game);
          }
        });
    games.follow(name);
    return games;
  }

  @AfterEach
  void stop() {
    if (games != null) games.close();
    engine.close();
  }

  /** Fox with one player and the games the test puts there, newest first. */
  static final class Fox implements OpeningImporter.FoxSource {
    final Map<String, String> records = new LinkedHashMap<>();
    final List<String> downloads = Collections.synchronizedList(new ArrayList<>());

    @Override
    public String findUid(String accountName) throws IOException {
      later("uid");
      return Set.of("me", "ME", "7", "rival").contains(accountName) ? "7" : "";
    }

    /** What happens while a record is on its way. */
    Runnable downloading = () -> {};

    /** The questions that were answered already; null while Fox answers at once. */
    Set<String> known;

    /** Answers every question only the second time, as the phone's Fox does. */
    private void later(String question) throws OpeningImporter.Later {
      if (known == null || !known.add(question)) return;
      throw new OpeningImporter.Later() {
        @Override
        public void then(Runnable again) {
          again.run();
        }
      };
    }

    @Override
    public String nick(String wanted, String uid) {
      return wanted.equals("rival") ? wanted : "me";
    }

    @Override
    public List<OpeningImporter.FoxGame> games(String uid, String after) throws IOException {
      later("list " + after);
      assertEquals("7", uid);
      List<String> ids = List.copyOf(records.keySet());
      int from = after.equals("0") ? 0 : ids.indexOf(after) + 1;
      return ids.subList(from, Math.min(from + PAGE, ids.size())).stream()
          .map(id -> new OpeningImporter.FoxGame(id, LocalDate.of(2026, 12, 20)))
          .toList();
    }

    @Override
    public String download(String gameId) throws IOException {
      later(gameId);
      downloads.add(gameId);
      downloading.run();
      return records.get(gameId);
    }

    @Override
    public String toSgf(String record) {
      return record;
    }
  }

  /** A game of forty moves, one row after the other. */
  static String record(String black, String white, String result) {
    StringBuilder sgf = new StringBuilder("(;SZ[19]KM[7.5]RU[Chinese]PB[" + black + "]PW[");
    sgf.append(white).append("]WR[3d]").append(result.isEmpty() ? "" : "RE[" + result + "]");
    for (int i = 0; i < MOVES; i++) {
      sgf.append(i % 2 == 0 ? ";B[" : ";W[");
      sgf.append((char) ('a' + i % 19)).append((char) ('a' + 2 * (i / 19) + 3 * (i % 2)));
      sgf.append(']');
    }
    return sgf.append(')').toString();
  }

  /** Black's 11th move, move 21 of the game, gives away 6 points; nothing else does. */
  static JSONObject answer(JSONObject query) {
    int moves = query.getJSONArray("moves").length();
    boolean black = moves % 2 == 0;
    double lead = (moves <= 20 ? 4 : -2) * (black ? 1 : -1);
    return new JSONObject()
        .put(
            "rootInfo",
            new JSONObject().put("visits", 120).put("winrate", 0.5).put("scoreLead", lead))
        .put("moveInfos", new JSONArray().put(FakeEngine.move("K10", 100, lead, "K11")));
  }

  private static void until(BooleanSupplier done) throws InterruptedException {
    long end = System.nanoTime() + 20_000_000_000L;
    while (!done.getAsBoolean()) {
      assertTrue(System.nanoTime() < end, "nothing happened");
      Thread.sleep(5);
    }
  }

  @Test
  void aFinishedGameIsFetchedAnalysedAndKept() throws Exception {
    fox.records.put("g1", record("me", "Rival", "W+R"));
    start("me");
    until(() -> ready.size() == 1);
    MyGame game = ready.get(0);
    assertTrue(game.black());
    assertEquals("Rival", game.opponent());
    assertEquals("3d", game.rank());
    assertEquals(MyGame.Result.LOST, game.result());
    assertEquals(MyGame.State.READY, game.state());
    assertEquals(1, game.mistakes().size());
    assertEquals(21, game.mistakes().get(0).number());
    assertEquals(6, game.mistakes().get(0).lost(), 0.01);
    assertEquals(MOVES + 1, link.asked.size(), "every position once");

    games.opened(game);
    games.close(); // at once: the app may close while this is still to be written
    MyGames later = new MyGames(folder, fox, engine);
    later.follow("me");
    MyGame read = later.games().get(0);
    later.close();
    assertTrue(read.opened());
    assertEquals(game.mistakes(), read.mistakes());
    assertEquals(game.date(), read.date());
  }

  @Test
  void theRecordCarriesTheAnalysisOfEveryPosition() throws Exception {
    fox.records.put("g1", record("Rival", "me", "B+3.5"));
    start("me");
    until(() -> ready.size() == 1);
    assertFalse(ready.get(0).black());
    assertTrue(ready.get(0).mistakes().isEmpty(), "the mistake was the other player's");
    SgfReader.Node node = SgfReader.parse(Files.readString(games.file(ready.get(0)))).get(0);
    int nodes = 0;
    for (; node != null; node = node.children().isEmpty() ? null : node.children().get(0)) {
      nodes++;
      String analysis = node.first("LZ");
      assertTrue(analysis.startsWith("KataGo 50.00 120 "), analysis);
      assertTrue(analysis.contains("move K10 visits 100 winrate 5000 scoreMean"), analysis);
      assertTrue(analysis.endsWith("pv K10 K11"), analysis);
    }
    assertEquals(MOVES + 1, nodes);
    AnalysedGame analysed = games.analysed(ready.get(0));
    assertEquals(MOVES, analysed.game().length());
    assertEquals(4, analysed.at(0).lead(), 1e-9);
    assertEquals(2, analysed.at(21).bestLead(), 1e-9);
    assertEquals(0.5, analysed.at(21).bestWinrate(), 1e-9);
    assertEquals(List.of("K10", "K11"), analysed.at(MOVES).moves().get(0).line());
    assertNull(analysed.at(MOVES + 1));
  }

  @Test
  void aGameWithoutAResultIsLeftAloneAndAskedForAgain() throws Exception {
    fox.records.put("g1", record("me", "Rival", ""));
    start("me");
    until(() -> !games.isLooking());
    assertTrue(games.games().isEmpty());
    fox.records.put("g1", record("me", "Rival", "B+R"));
    games.look();
    until(() -> ready.size() == 1);
    assertEquals(List.of("g1", "g1"), fox.downloads);
    assertEquals(MyGame.Result.WON, ready.get(0).result());
  }

  @Test
  void aKnownGameIsNotFetchedTwiceAndOthersGamesAreNotShown() throws Exception {
    fox.records.put("g2", record("Someone", "Else", "B+R"));
    fox.records.put("g1", record("me", "Rival", "B+R"));
    start("me");
    until(() -> ready.size() == 1);
    games.look();
    until(() -> !games.isLooking());
    assertEquals(List.of("g2", "g1"), fox.downloads);
    assertEquals(1, games.games().size());
  }

  @Test
  void olderGamesAreKeptForTheHabitsButNotShownNorAnalysed() throws Exception {
    fox.records.put("new", record("me", "Rival", "")); // still going on
    for (int i = 99; i >= 10; i--) fox.records.put("g" + i, record("me", "Rival", "B+R"));
    fox.records.put("g97", record("Someone", "Else", "B+R"));
    start("me");
    until(() -> ready.size() == 3 && games.all().size() == KEPT);
    assertEquals(List.of("g99", "g98", "g96"), games.games().stream().map(MyGame::id).toList());
    assertEquals("g99", games.all().get(0).id(), "newest first");
    assertEquals("g39", games.all().get(KEPT - 1).id());
    assertEquals(MOVES, games.played(games.all().get(30)).length());
    assertEquals(3 * (MOVES + 1), link.asked.size(), "the older ones are not analysed");
    int asked = fox.downloads.size();
    games.look();
    until(() -> !games.isLooking());
    assertEquals(asked + 1, fox.downloads.size(), "only the game that is going on");
  }

  @Test
  void anAccountCanBeGivenAsANumber() throws Exception {
    fox.records.put("g1", record("Rival", "me", "W+R"));
    start("7");
    until(() -> ready.size() == 1);
    assertFalse(ready.get(0).black());
    assertEquals("7", ready.get(0).account());
    assertEquals("Rival", ready.get(0).opponent());
  }

  @Test
  void aGameOfTwoPlayersWhoAreFollowedIsShownToBoth() throws Exception {
    fox.records.put("g1", record("me", "Rival", "B+R"));
    start("me");
    until(() -> ready.size() == 1);
    games.follow("rival");
    until(() -> ready.size() == 2);
    assertFalse(ready.get(1).black());
    assertEquals(MyGame.Result.LOST, ready.get(1).result());
    assertEquals(List.of("g1"), fox.downloads, "its record is there");
    games.follow("ME"); // the first one again, written another way
    until(() -> !games.isLooking());
    assertEquals(1, games.games().size());
    assertEquals(MyGame.State.READY, games.games().get(0).state());
    assertEquals(1, games.games().get(0).mistakes().size());
    assertEquals(2, ready.size(), "nothing to analyse anew");
  }

  @Test
  void noGameOfTheNameBeforeEndsUpUnderTheNewOne() throws Exception {
    for (int i = 0; i < 9; i++) fox.records.put("g" + i, record("me", "Rival", "W+R"));
    fox.downloading = () -> games.follow("nobody"); // the name was wrong and is changed at once
    start("me");
    until(() -> games.problem() != null);
    assertInstanceOf(MyGames.NoSuchPlayer.class, games.problem());
    assertEquals(List.of(), games.all());
    assertEquals(1, fox.downloads.size());
  }

  @Test
  void aRecordThatIsGoneIsFetchedAgain() throws Exception {
    for (int i = 0; i < 2; i++) fox.records.put("g" + i, record("me", "Rival", "W+R"));
    games = make();
    games.hold(true);
    games.follow("me");
    until(() -> games.games().size() == 2 && !games.isLooking());
    games.close();
    Files.delete(folder.resolve("g1.sgf"));
    Files.writeString(
        folder.resolve("games.jsonl"), "{\"cut o", java.nio.file.StandardOpenOption.APPEND);
    start("me");
    until(() -> ready.size() == 1);
    games.look();
    until(() -> ready.size() == 2);
    assertEquals(3, fox.downloads.size());
    assertNull(games.problem());
    games.close();
    MyGames later = make();
    later.follow("me");
    assertEquals(2, later.games().stream().filter(g -> g.state() == MyGame.State.READY).count());
    later.close();
  }

  @Test
  void aFoxThatAnswersLaterIsAskedAgain() throws Exception {
    fox.known = Collections.synchronizedSet(new HashSet<>());
    for (int i = 0; i < 9; i++) fox.records.put("g" + i, record("me", "Rival", "W+R"));
    start("me");
    until(() -> games.all().size() == 9);
    assertEquals(MyGames.NEWEST, games.games().size());
    assertEquals(9, fox.downloads.size());
    assertNull(games.problem());
  }

  @Test
  void aNameNobodyHasIsSaid() throws Exception {
    start("nobody");
    until(() -> games.problem() != null);
    assertInstanceOf(MyGames.NoSuchPlayer.class, games.problem());
    fox.records.put("g1", record("me", "Rival", "B+R"));
    games.follow("me");
    until(() -> ready.size() == 1);
    assertEquals(null, games.problem());
  }

  @Test
  void theEngineIsLeftAloneWhileItIsWantedElsewhere() throws Exception {
    fox.records.put("g1", record("me", "Rival", "B+R"));
    games = make();
    games.hold(true);
    games.follow("me");
    until(() -> !games.games().isEmpty() && games.progress(games.games().get(0)) >= 0);
    assertTrue(link.asked.isEmpty());
  }

  @Test
  void aShortRoundTakesTheBiggestMistakesInTheOrderPlayed() {
    List<MyGame.Mistake> mistakes = new ArrayList<>();
    double[] lost = {3, 9, 2, 12, 5, 4, 2.5};
    for (int i = 0; i < lost.length; i++) {
      mistakes.add(new MyGame.Mistake(10 * i + 1, "K10", lost[i]));
    }
    MyGame game =
        new MyGame(
            "me",
            "1",
            null,
            true,
            "Rival",
            "",
            MyGame.Result.WON,
            90,
            MyGame.State.READY,
            mistakes,
            false);
    assertEquals(List.of(1, 11, 31, 41, 51), game.biggest().stream().map(m -> m.number()).toList());
  }
}
