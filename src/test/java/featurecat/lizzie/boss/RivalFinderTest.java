package featurecat.lizzie.boss;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.boss.RivalFinder.Rival;
import featurecat.lizzie.boss.RivalFinder.Turning;
import featurecat.lizzie.explorer.GameMetadata;
import featurecat.lizzie.explorer.GoPosition;
import featurecat.lizzie.explorer.PlayedGame;
import featurecat.lizzie.mygames.MyGames;
import featurecat.lizzie.study.AnswerLog.Answer;
import featurecat.lizzie.study.StudyAnswer;
import featurecat.lizzie.study.StudyEngine;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.function.IntToDoubleFunction;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class RivalFinderTest {
  private static final int LEVEL = 23;

  @TempDir Path folder;

  private final FakeKataGo nobody =
      new FakeKataGo(
          q -> {
            throw new IllegalStateException("no engine");
          });

  private static PlayedGame game(int length) {
    int[] moves = new int[length];
    boolean[] black = new boolean[length];
    for (int i = 0; i < length; i++) {
      moves[i] = i;
      black[i] = i % 2 == 0;
    }
    GameMetadata info =
        new GameMetadata("me", "R", "", "", "", "", "", "", "", 19, 19, "", 7.5, 0, "");
    return new PlayedGame("g", info, new GoPosition(19, 19), moves, black);
  }

  /** What KataGo says about a game in which Black, the player, leads by {@code lead}. */
  private static Optional<Turning> turning(int length, IntToDoubleFunction lead) {
    return RivalFinder.turning(
        game(length),
        true,
        moves -> {
          double mine = lead.applyAsDouble(moves);
          double odds = FakeKataGo.odds(mine);
          return new StudyAnswer(
              50,
              odds,
              mine,
              List.of(new StudyAnswer.Move("A1", 50, odds, mine, 0, List.of("A1"))),
              new double[0],
              new double[0],
              new double[0]);
        });
  }

  @Test
  void theFightStartsShortlyBeforeTheGameWasLostForGood() {
    // Behind at 80, back in the game at 100, and move 143 loses it.
    Optional<Turning> found = turning(180, n -> n < 80 ? 3 : n < 100 ? -12 : n < 143 ? 2 : -14);
    assertEquals(Optional.of(new Turning(138, 143)), found);
  }

  @Test
  void aStartIsNeverFromBeforeTheGameWasOpen() {
    // Two turns before the losing move the player was still far behind.
    assertEquals(
        Optional.of(new Turning(62, 63)),
        turning(120, n -> n < 40 ? 0 : n < 61 ? -20 : n < 63 ? 1 : -20));
  }

  @Test
  void aGameThrownAwayFromFarAheadIsNoFight() {
    assertEquals(Optional.empty(), turning(180, n -> n < 143 ? 30 : -14));
  }

  @Test
  void aCloseGameWasLostByTheLastRealMistakeBeforeTheEnd() {
    assertEquals(
        Optional.of(new Turning(146, 151)),
        turning(260, n -> n < 151 ? 1.5 : n < 240 ? -0.5 : n < 258 ? -0.6 : -9));
  }

  private Answer won(Challenge challenge) {
    return new Answer(
        Instant.EPOCH,
        Fight.KIND,
        "",
        "rival",
        "",
        true,
        LEVEL,
        0,
        "",
        0,
        challenge.id() + "9", // seen a few moves later on another device
        0);
  }

  @Test
  void everyLostGameIsARivalTheNewestFirstUntilItIsSettled() throws Exception {
    OwnGames.keep(folder, "f1", "2026-12-03", n -> n < 71 ? 2 : -20);
    OwnGames.keep(folder, "f2", "2026-12-09", false, "LOST", n -> n < 82 ? 1 : 20);
    OwnGames.keep(folder, "f3", "2026-12-11", true, "WON", n -> 5);
    try (MyGames games = OwnGames.open(folder, nobody)) {
      RivalFinder finder = new RivalFinder(games, null);
      StudyEngine.Job job = new StudyEngine.Job();
      Rival next = finder.next(LEVEL, List.of(), job).get(20, TimeUnit.SECONDS).orElseThrow();
      assertEquals("huanle_88", next.opponent());
      assertEquals("4段", next.rank());
      assertEquals("2026-12-09", next.date().toString());
      assertEquals(82, next.lostAt());
      Challenge challenge = next.challenge();
      assertFalse(challenge.black());
      assertFalse(challenge.blackFirst());
      assertEquals(77, challenge.game().length());
      assertEquals(7.5, challenge.komi(), 1e-9);
      assertEquals(LEVEL, challenge.level());
      assertTrue(challenge.own());
      Challenge kept = Challenge.read(new JSONObject(challenge.json().toString()));
      assertEquals("huanle_88", kept.game().info().blackPlayer());
      assertEquals("4段", kept.game().info().blackRank());

      List<Answer> answers = List.of(won(challenge));
      List<Rival> all = finder.all(LEVEL, answers).get();
      assertEquals(List.of(true, false), all.stream().map(Rival::beaten).toList());
      assertEquals(71, finder.next(LEVEL, answers, job).get().orElseThrow().lostAt());
    }
  }

  @Test
  void aPlayerWithoutALostGamePlaysAFamousOneAgain() throws Exception {
    try (MyGames games = OwnGames.open(folder, nobody)) {
      Rival rival =
          new RivalFinder(games, nobody.engine)
              .next(LEVEL, List.of(), new StudyEngine.Job())
              .get()
              .orElseThrow();
      assertFalse(rival.challenge().own());
      assertEquals(LEVEL, rival.challenge().level());
      assertTrue(rival.date().getYear() < 1860);
    }
    for (Rival famous : RivalFinder.famous(LEVEL)) {
      Challenge challenge = famous.challenge();
      GoPosition position = challenge.position();
      assertEquals(challenge.black(), position.isBlackToMove());
      assertTrue(famous.lostAt() > challenge.game().length());
      assertFalse(famous.opponent().isEmpty());
    }
  }
}
