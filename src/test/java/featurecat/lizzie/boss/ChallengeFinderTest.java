package featurecat.lizzie.boss;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.explorer.GameMetadata;
import featurecat.lizzie.explorer.GoPosition;
import featurecat.lizzie.explorer.PlayedGame;
import featurecat.lizzie.study.StudyEngine;
import featurecat.lizzie.study.StudyQuery;
import featurecat.lizzie.study.StudyRank;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;

class ChallengeFinderTest {
  /** Black's ten stones in the middle, White's everywhere else; White has the last move. */
  private static final Set<Integer> GROUP = new HashSet<>();

  private static final PlayedGame GAME = game(40);
  private static final int LEVEL = StudyRank.dan(1).index();

  /**
   * A game of {@code length} moves, Black in the middle rows and White along the top and bottom.
   */
  private static PlayedGame game(int length) {
    List<Integer> black = new ArrayList<>();
    List<Integer> white = new ArrayList<>();
    for (int i = 0; i < 10; i++) black.add(8 * 19 + 5 + i % 5 + 19 * (i / 5));
    GROUP.addAll(black);
    for (int x = 0; x < 19; x += 2) black.add(18 * 19 + x);
    for (int x = 0; x < 19; x++) white.add(2 * 19 + x);
    white.add(3 * 19);
    int[] moves = new int[length];
    boolean[] colours = new boolean[length];
    for (int i = 0; i < length; i++) {
      colours[i] = i % 2 == 0;
      List<Integer> stones = colours[i] ? black : white;
      moves[i] = i / 2 < stones.size() ? stones.get(i / 2) : 9 * 19 + 18 - i % 19;
    }
    GameMetadata info =
        new GameMetadata("B", "W", "", "", "", "", "", "", "", 19, 19, "Japanese", 6.5, 0, "");
    return new PlayedGame("g", info, new GoPosition(19, 19), moves, colours);
  }

  /** An engine for which the ten stones live when Black moves first, and die otherwise. */
  private static final class Doubtful implements StudyEngine.Link {
    final List<JSONObject> asked = new ArrayList<>();
    double humans = 0.5;
    boolean settled;

    @Override
    public synchronized JSONObject request(JSONObject json, Duration timeout) {
      asked.add(json);
      StudyQuery query = StudyQuery.of(json);
      boolean black = query.blackToMove();
      int played = query.moveCount();
      // Whoever moves first gets their way, and the last move of a line was the one looking away.
      boolean lives = played == 0 ? black : settled;
      double sure = settled ? 0.95 : played == 0 ? 0.7 : -0.2;
      double life = lives ? sure : -sure;
      JSONArray ownership = new JSONArray();
      for (int p = 0; p < 361; p++) {
        double mine = GROUP.contains(p) ? life : query.position().get(p) == 2 ? -0.95 : 0.95;
        ownership.put(black ? mine : -mine);
      }
      // 30 points hang on it: Black is 5 ahead at the best and 25 behind at the worst.
      double lead = (lives ? 5 : -25) + 6.5 - json.getDouble("komi");
      double mine = black ? lead : -lead;
      JSONArray line = new JSONArray(List.of("A10", "B10", "C10", "D10", "E10"));
      JSONArray moves = new JSONArray();
      for (String move : List.of("A10", "B10")) {
        moves.put(
            new JSONObject()
                .put("move", move)
                .put("visits", 20)
                .put("scoreLead", mine)
                .put("winrate", FakeKataGo.odds(mine))
                .put("pv", line));
      }
      return new JSONObject()
          .put(
              "rootInfo",
              new JSONObject()
                  .put("visits", 1)
                  .put("winrate", FakeKataGo.odds(mine))
                  .put("scoreLead", mine)
                  .put("humanWinrate", humans))
          .put("moveInfos", moves)
          .put("ownership", ownership);
    }

    @Override
    public void close() {}
  }

  private static List<Challenge> search(Doubtful kataGo) throws Exception {
    try (StudyEngine engine = new StudyEngine(() -> kataGo)) {
      return new ChallengeFinder(engine)
          .search(GAME, LEVEL, true, new StudyEngine.Job())
          .get(20, TimeUnit.SECONDS);
    }
  }

  @Test
  void aGroupThatHangsOnTheFirstMoveIsATigersPrey() throws Exception {
    List<Challenge> found = search(new Doubtful());
    assertEquals(List.of(Boss.TIGER), found.stream().map(Challenge::boss).distinct().toList());
    Challenge start = found.get(0);
    assertTrue(start.black(), "Black's group, so the player is Black");
    assertTrue(start.blackFirst());
    assertTrue(GROUP.containsAll(start.target()));
    assertEquals(LEVEL, start.level());
    assertTrue(start.own());
    assertEquals(-3.5, start.komi(), 1e-9, "half way between its life and its death");
    assertTrue(start.position().isBlackToMove());
  }

  @Test
  void aStrongerOrWeakerPlayerWouldFindItUnfair() throws Exception {
    Doubtful kataGo = new Doubtful();
    kataGo.humans = 0.97;
    assertEquals(List.of(), search(kataGo));
    assertTrue(
        kataGo.asked.stream()
            .map(q -> q.getJSONObject("overrideSettings").optString("humanSLProfile"))
            .anyMatch("rank_1d"::equals));
  }

  @Test
  void aFightThatIsSoonOverIsNone() throws Exception {
    Doubtful kataGo = new Doubtful();
    kataGo.settled = true;
    assertEquals(List.of(), search(kataGo));
  }

  @Test
  void anotherBoardHasNoFights() throws Exception {
    GoPosition small = new GoPosition(9, 9);
    PlayedGame game = new PlayedGame("s", GAME.info(), small, new int[0], new boolean[0]);
    Doubtful kataGo = new Doubtful();
    try (StudyEngine engine = new StudyEngine(() -> kataGo)) {
      assertTrue(
          new ChallengeFinder(engine)
              .search(game, LEVEL, false, new StudyEngine.Job())
              .get(20, TimeUnit.SECONDS)
              .isEmpty());
    }
    assertTrue(kataGo.asked.isEmpty());
  }

  @Test
  void theKomiMakesTheGroupDecideAndNobodyWondersAboutADraw() {
    // Black leads by 12 when the group lives and is 20 behind when it dies.
    assertEquals(2.5, ChallengeFinder.halfWay(6.5, 12, -20, true), 1e-9);
    assertEquals(10.5, ChallengeFinder.halfWay(6.5, 12, -20, false), 1e-9);
    double komi = ChallengeFinder.halfWay(0, 7.3, -2.1, true);
    assertEquals(0.5, komi - Math.floor(komi), 1e-9);
    assertFalse(ChallengeFinder.halfWay(0, 400, 300, true) > 150, "KataGo takes no more");
  }
}
