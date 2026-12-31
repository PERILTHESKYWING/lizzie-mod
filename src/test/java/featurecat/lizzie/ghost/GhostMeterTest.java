package featurecat.lizzie.ghost;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.explorer.GameMetadata;
import featurecat.lizzie.explorer.GoPosition;
import featurecat.lizzie.explorer.PlayedGame;
import featurecat.lizzie.explorer.SgfReader;
import featurecat.lizzie.study.FakeEngine;
import featurecat.lizzie.study.StudyEngine;
import featurecat.lizzie.study.StudyQuery;
import featurecat.lizzie.study.StudyRank;
import featurecat.lizzie.training.Reading;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class GhostMeterTest {
  private static final int LENGTH = 60;

  @TempDir private Path folder;
  private StudyEngine engine;

  @AfterEach
  void stop() {
    if (engine != null) engine.close();
  }

  private GhostMeter meter(Function<JSONObject, JSONObject> answers) {
    engine = new StudyEngine(() -> new FakeEngine(answers));
    return new GhostMeter(folder, engine);
  }

  /** Games in which Black, whose games they are, always plays the next free point of the board. */
  private static Ghost ghost(int games, StudyRank rank) {
    GameMetadata info = GameMetadata.of(SgfReader.parse("(;SZ[19]KM[7.5])").get(0), "test");
    List<Ghost.Learnt> learnt = new ArrayList<>();
    for (int i = 0; i < games; i++) {
      int[] moves = new int[LENGTH];
      boolean[] black = new boolean[LENGTH];
      for (int at = 0; at < LENGTH; at++) {
        moves[at] = 2 * at + i % 2;
        black[at] = at % 2 == 0;
      }
      PlayedGame game = new PlayedGame("g" + i, info, new GoPosition(19, 19), moves, black);
      learnt.add(new Ghost.Learnt(game, true));
    }
    return new Ghost("Ko", rank, false, new PlayerHabits(true), learnt);
  }

  private static String next(JSONObject query, int further) {
    JSONArray moves = query.getJSONArray("moves");
    int last = StudyQuery.point(moves.getJSONArray(moves.length() - 1).getString(1), 19, 19);
    return StudyQuery.name(last + 2 + further, 19, 19);
  }

  /**
   * In every position the best move is far away and the player's next one loses {@code cost}; of a
   * hundred people of the rank 40 find the best, 30 play the player's, and 30 lose three points
   * more.
   */
  private static JSONObject answer(JSONObject query, double cost) {
    String played = next(query, 0);
    JSONObject answer = FakeEngine.human("T1", 0.4, played, 0.3, "S1", 0.3);
    JSONArray moves = answer.getJSONArray("moveInfos");
    moves.put(move("T1", 60, 3, 0)).put(move(played, 40, 3 - cost, 1));
    moves.put(move("S1", 20, -cost, 2));
    return answer;
  }

  private static JSONObject move(String move, int visits, double lead, int order) {
    return FakeEngine.move(move, visits, lead)
        .put("order", order)
        .put("utility", lead / 20)
        .put("scoreStdev", 10)
        .put("prior", 0.5)
        .put("humanPrior", 0.5);
  }

  private Ghost measured(GhostMeter meter, Ghost ghost) throws Exception {
    Ghost[] last = {ghost};
    meter
        .measure(ghost, new StudyEngine.Job(), () -> false, now -> last[0] = now)
        .get(30, TimeUnit.SECONDS);
    return last[0];
  }

  @Test
  void aPlayersMovesAreLookedAtOnceAndKept() throws Exception {
    GhostMeter meter = meter(query -> answer(query, 1));
    Ghost ghost = ghost(12, StudyRank.dan(9));
    assertFalse(meter.known(ghost).match().isKnown());
    Ghost found = measured(meter, ghost);
    GhostMatch match = found.match();
    assertEquals(336, match.moves(), "all of their moves from the fifth on");
    assertEquals(1, match.player(), 1e-9, "each of them costs a point");
    assertEquals(1.5, match.ghost(Reading.even(20)), 0.1, "as its rank does");
    assertEquals(1, match.ghost(found.strength().reading()), 0.01, "exactly as strong");
    assertTrue(match.ghost(Reading.even(0.01)) < 0.01, "whoever reads that far always does");

    Ghost known = meter.known(ghost(12, StudyRank.dan(9)));
    assertEquals(match.moves(), known.match().moves());
    assertEquals(found.strength().reading().usual(), known.strength().reading().usual(), 0.001);
    int lines = Files.readAllLines(file()).size();
    measured(meter, known);
    assertEquals(lines, Files.readAllLines(file()).size(), "there is nothing left to look at");
  }

  @Test
  void itGoesOnWhereItWasStopped() throws Exception {
    GhostMeter meter = meter(query -> answer(query, 1));
    Ghost ghost = ghost(12, StudyRank.dan(9));
    int before = 0;
    for (int stop = 120; stop <= 300; stop += 60) {
      StudyEngine.Job job = new StudyEngine.Job();
      int enough = stop;
      meter
          .measure(
              ghost,
              job,
              () -> false,
              now -> {
                if (now.match().moves() >= enough) job.cancel();
              })
          .handle((done, stopped) -> done)
          .get(30, TimeUnit.SECONDS);
      int moves = meter.known(ghost).match().moves();
      assertTrue(moves >= stop, moves + " after going on from " + before);
      before = moves;
    }
  }

  @Test
  void whoLosesMoreThanTheirRankGetsTheMovesOfALowerOne() throws Exception {
    // The 9 and 8 dans lose less than this player, the 7 dans as much.
    GhostMeter meter =
        meter(
            query -> {
              String profile = FakeEngine.profile(query);
              return answer(query, 4)
                  .put(
                      "humanPolicy",
                      FakeEngine.human(
                              "T1",
                              profile.equals("rank_7d") ? 0.1 : 0.7,
                              next(query, 0),
                              0.3,
                              "S1",
                              profile.equals("rank_7d") ? 0.6 : 0)
                          .get("humanPolicy"));
            });
    Ghost ghost = ghost(12, StudyRank.dan(9));
    Ghost found = measured(meter, ghost);
    assertEquals("rank_7d", found.profile());
    assertEquals(found.match().player(), found.match().ghost(found.strength().reading()), 0.05);
    assertEquals("rank_7d", meter.known(ghost).profile(), "the next time, too");
    Ghost later = ghost(12, StudyRank.dan(9));
    later = new Ghost("Ko", StudyRank.dan(9), false, later.habits(), later.games().subList(0, 3));
    assertEquals("rank_7d", meter.known(later).profile(), "also when those games are gone");
  }

  @Test
  void itWaitsWhileTheEngineIsWantedAndStopsWhenNobodyLooks() throws Exception {
    GhostMeter meter = meter(query -> answer(query, 1));
    StudyEngine.Job job = new StudyEngine.Job();
    List<Ghost> found = new ArrayList<>();
    var run = meter.measure(ghost(12, StudyRank.dan(9)), job, () -> true, found::add);
    assertFalse(run.isDone());
    job.cancel();
    assertTrue(found.isEmpty());
    assertFalse(Files.exists(folder.resolve("own.jsonl")));
    // A job that was given up asks nothing at all.
    meter
        .measure(ghost(12, StudyRank.dan(9)), job, () -> false, found::add)
        .get(5, TimeUnit.SECONDS);
    assertTrue(found.isEmpty());
  }

  @Test
  void aRecordKataGoCannotReadIsLeftOut() throws Exception {
    GhostMeter meter =
        meter(
            query ->
                query.getJSONArray("moves").getJSONArray(0).getString(1).equals("B19")
                    ? new JSONObject().put("error", "Illegal move")
                    : answer(query, 1));
    Ghost found = measured(meter, ghost(12, StudyRank.dan(9)));
    assertTrue(found.match().isKnown());
    assertTrue(found.match().moves() <= 6 * 28, "half of the games begin with that move");
  }

  @Test
  void aMoveThatSaysNothingIsNotAskedAgain() throws Exception {
    int[] asked = {0};
    GhostMeter meter =
        meter(
            query -> {
              asked[0]++;
              JSONObject answer = answer(query, 1);
              answer.getJSONObject("rootInfo").put("winrate", 0.001);
              return answer;
            });
    assertFalse(measured(meter, ghost(6, StudyRank.dan(9))).match().isKnown());
    assertTrue(asked[0] > 100, "every one of their moves was looked at");
    asked[0] = 0;
    measured(meter, ghost(6, StudyRank.dan(9)));
    assertEquals(0, asked[0]);
  }

  private Path file() throws Exception {
    try (var files = Files.list(folder)) {
      return files.findFirst().orElseThrow();
    }
  }
}
