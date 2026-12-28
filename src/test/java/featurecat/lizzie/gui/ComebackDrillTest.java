package featurecat.lizzie.gui;

import static featurecat.lizzie.gui.StudyEdt.get;
import static featurecat.lizzie.gui.StudyEdt.run;
import static featurecat.lizzie.gui.StudyEdt.until;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.comeback.Comebacks;
import featurecat.lizzie.explorer.GoPosition;
import featurecat.lizzie.study.AnswerLog;
import featurecat.lizzie.study.FakeEngine;
import featurecat.lizzie.study.StudyQuery;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.stream.IntStream;
import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ComebackDrillTest {
  private static final LocalDate DAY = LocalDate.of(2026, 3, 1);

  @TempDir Path folder;
  private FakePracticeDesk desk;
  private volatile double lead = 5;
  private volatile boolean broken;

  @BeforeEach
  void aGameOfThePlayers() throws Exception {
    Path fox = Files.createDirectories(folder.resolve("fox"));
    StringBuilder sgf =
        new StringBuilder("(;SZ[19]KM[7.5]RU[Chinese]PB[me]PW[Snowpine]RE[W+R]AW[rs][sr]");
    for (int i = 0; i < 60; i++) {
      sgf.append(i % 2 == 0 ? ";B[" : ";W[");
      sgf.append((char) ('a' + i % 19)).append((char) ('a' + 2 * (i / 19) + 6 * (i % 2)));
      sgf.append(']');
    }
    Files.writeString(fox.resolve("g1.sgf"), sgf.append(')'));
    JSONObject game =
        new JSONObject()
            .put("account", "me")
            .put("id", "g1")
            .put("date", DAY.toString())
            .put("black", true)
            .put("opponent", "Snowpine")
            .put("rank", "3d")
            .put("result", "LOST")
            .put("moves", 60)
            .put("state", "READY")
            .put("mistakes", new org.json.JSONArray("[[21,\"B17\",8.2],[31,\"M17\",4]]"))
            .put("opened", false);
    Files.writeString(fox.resolve("games.jsonl"), game + "\n");
    desk =
        new FakePracticeDesk(
            folder,
            () ->
                new FakeEngine(
                    query -> {
                      if (broken) return new JSONObject().put("error", "out of memory");
                      String only = FakeEngine.only(query);
                      double worth = only.isEmpty() ? 5 : lead;
                      return FakeEngine.answer(
                          i -> 0, FakeEngine.move(only.isEmpty() ? "T1" : only, 50, worth, "T2"));
                    }));
    desk.myGames.follow("me");
  }

  @AfterEach
  void close() {
    desk.close();
  }

  private ComebackDrill drill(LocalDate today) throws Exception {
    Clock clock = Clock.fixed(today.atTime(9, 0).toInstant(ZoneOffset.UTC), ZoneOffset.UTC);
    ComebackDrill drill = get(() -> new ComebackDrill(desk, new PracticeBoard(desk), clock));
    run(drill::opened);
    return drill;
  }

  private static int free(StudyQuery position) {
    GoPosition board = position.position();
    return IntStream.range(0, 361).filter(board::isLegal).findFirst().getAsInt();
  }

  @Test
  void aPointThatCannotBePlayedIsNoAnswer() throws Exception {
    ComebackDrill drill = drill(DAY.plusDays(8));
    GoPosition board = drill.now().position();
    int suicide =
        IntStream.range(0, 361)
            .filter(p -> board.get(p) == GoPosition.EMPTY && !board.isLegal(p))
            .findFirst()
            .orElseThrow();
    run(() -> drill.clicked(suicide));
    assertEquals(ComebackDrill.Stage.ASKING, drill.stage(), "KataGo would find it as good as any");
  }

  @Test
  void aSolvedMistakeWaitsLongerAndTheNextOneComes() throws Exception {
    ComebackDrill drill = drill(DAY.plusDays(8));
    assertEquals(ComebackDrill.Stage.ASKING, drill.stage());
    assertEquals(StudyTexts.get("Study.back.lost", "8"), drill.detail());
    assertEquals(StudyTexts.get("Study.back.due", 2), get(drill::reached));
    assertFalse(drill.now().blackToMove(), "the colours are swapped");
    int last = drill.now().lastPoint();
    assertEquals(GoPosition.BLACK, drill.now().position().get(last), "the move before is known");
    run(() -> drill.clicked(free(drill.now())));
    until(() -> drill.stage() == ComebackDrill.Stage.DONE);
    assertTrue(drill.detail().contains("Snowpine"));
    assertFalse(drill.detail().contains("B17"), "a move of then has no place on the turned board");
    AnswerLog.Answer kept = desk.answers().of(Comebacks.KIND).get(0);
    assertEquals("g1:21", kept.game());
    assertTrue(kept.ok());
    run(drill::next);
    assertEquals(StudyTexts.get("Study.back.lost", "4"), drill.detail());
  }

  @Test
  void aMissIsKeptOnceAndComesBackInAWeek() throws Exception {
    lead = -1;
    ComebackDrill drill = drill(DAY.plusDays(8));
    int point = free(drill.now());
    run(() -> drill.clicked(point));
    until(() -> drill.stage() == ComebackDrill.Stage.WRONG);
    String move = StudyQuery.name(point, 19, 19);
    assertEquals(StudyTexts.get("Study.back.costs", move, "6"), drill.said());
    assertTrue(drill.detail().contains(ComebackDrill.day(DAY.plusDays(15))));
    assertEquals(1, desk.answers().of(Comebacks.KIND).size());
    assertFalse(desk.answers().of(Comebacks.KIND).get(0).ok());
  }

  @Test
  void aMoveKataGoCouldNotJudgeComesOffTheBoard() throws Exception {
    broken = true;
    Clock clock =
        Clock.fixed(DAY.plusDays(8).atTime(9, 0).toInstant(ZoneOffset.UTC), ZoneOffset.UTC);
    PracticeBoard board = get(() -> new PracticeBoard(desk));
    ComebackDrill drill = get(() -> new ComebackDrill(desk, board, clock));
    run(drill::opened);
    int point = free(drill.now());
    run(() -> drill.clicked(point));
    until(() -> drill.stage() == ComebackDrill.Stage.ASKING);
    assertEquals(GoPosition.EMPTY, get(() -> board.position().get(point)));
    assertTrue(desk.answers().of(Comebacks.KIND).isEmpty());
  }

  @Test
  void aLossOfAboutOnePointKeepsItsDecimal() {
    assertEquals("1.3", ComebackDrill.lost(1.31).replace(',', '.'));
    assertEquals("2", ComebackDrill.lost(1.6));
    assertEquals("50", ComebackDrill.lost(50.2));
  }

  @Test
  void withNothingDueItSaysWhenTheNextOneComes() throws Exception {
    ComebackDrill drill = drill(DAY.plusDays(2));
    assertEquals(ComebackDrill.Stage.RESTING, drill.stage());
    assertEquals(StudyTexts.get("Study.back.rest"), drill.said());
    assertEquals(
        StudyTexts.get("Study.back.nextDay", ComebackDrill.day(DAY.plusDays(7))), drill.detail());
  }

  @Test
  void everyReturnIsTurnedAnotherWay() {
    StudyQuery position =
        StudyQuery.of(featurecat.lizzie.practice.Classics.games().get(0).after(30), "chinese", 7.5);
    StudyQuery first = ComebackDrill.turned(position, "g1:21", 0);
    StudyQuery second = ComebackDrill.turned(position, "g1:21", 1);
    assertNotEquals(position.json().toString(), first.json().toString());
    assertNotEquals(position.json().toString(), second.json().toString());
    assertNotEquals(first.json().toString(), second.json().toString());
    assertNotEquals(position.blackToMove(), first.blackToMove());
    assertEquals(position.blackToMove(), second.blackToMove());
  }
}
