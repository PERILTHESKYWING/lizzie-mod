package featurecat.lizzie.study;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.List;
import java.util.function.Function;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;

class GameStudyTest {
  private static final StudyRank DAN = StudyRank.dan(3);
  private final StudyEngine.Job job = new StudyEngine.Job();

  /** Black's move 3 after Q16 D4: Q4 was best, R4 as good, D16 the move played. */
  private static StudyMove move(String played, double lost) {
    return new StudyMove(
        3,
        true,
        played,
        lost,
        2,
        0.6,
        0.1,
        List.of(
            new StudyMove.Choice("Q4", 0),
            new StudyMove.Choice("R4", 0.8),
            new StudyMove.Choice("C10", 4)),
        StudyQueryTest.game("Q16", "D4"));
  }

  private static GameStudy study(Function<JSONObject, JSONObject> answers) {
    StudyEngine engine = new StudyEngine(() -> new FakeEngine(answers));
    return new GameStudy(engine, new HumanLens(engine, null));
  }

  private Difficulty label(Object... human) {
    return study(q -> FakeEngine.human(human))
        .label(move("D16", 5), DAN, job)
        .join()
        .difficulty();
  }

  @Test
  void aMistakeIsNamedByHowManyFindAMoveAsGoodAsTheBest() {
    assertEquals(Difficulty.SLIP, label("Q4", 0.3, "R4", 0.2, "D16", 0.4));
    assertEquals(Difficulty.STRETCH, label("Q4", 0.2, "D16", 0.6));
    assertEquals(Difficulty.BEYOND, label("Q4", 0.05, "D16", 0.7, "C10", 0.2));
    assertEquals(Difficulty.UNCLEAR, label("Q4", 0.04, "D16", 0.03));
  }

  @Test
  void theFinderIsTheWeakestRankThatUsuallySeesTheMove() {
    GameStudy study =
        study(
            q ->
                FakeEngine.profile(q).equals("rank_6d") || FakeEngine.profile(q).equals("rank_9d")
                    ? FakeEngine.human("Q4", 0.7)
                    : FakeEngine.human("Q4", 0.1, "D16", 0.8));
    assertEquals(StudyRank.dan(6), study.finder(move("D16", 5), job).join());
    GameStudy nobody = study(q -> FakeEngine.human("Q4", 0.1, "D16", 0.8));
    assertNull(nobody.finder(move("D16", 5), job).join());
  }

  @Test
  void aFindBeatsTheUsualMoveOfTheRank() {
    GameStudy study = study(q -> FakeEngine.human("Q4", 0.02, "C10", 0.7));
    GameStudy.Find find = study.find(move("Q4", 0), DAN, job).join();
    assertEquals("C10", find.usual());
    assertEquals(4, find.gain(), 1e-9);
    assertNull(study.find(move("D16", 5), DAN, job).join(), "a mistake is no find");
    GameStudy known = study(q -> FakeEngine.human("Q4", 0.3, "C10", 0.6));
    assertNull(known.find(move("Q4", 0), DAN, job).join(), "a move the rank knows is no find");
  }

  @Test
  void theNextRankIsJudgedByTheMoveItWouldHavePlayed() {
    // K10 was not in the game's analysis, so the engine is asked what it gives away.
    GameStudy study =
        study(
            q ->
                FakeEngine.only(q).isEmpty()
                    ? FakeEngine.human("K10", 0.5, "D16", 0.2)
                    : FakeEngine.lead(FakeEngine.only(q).equals("K10") ? 1 : -9));
    GameStudy.Step step = study.step(move("D16", 5), DAN.plus(1), job).join();
    assertEquals("K10", step.better());
    assertEquals(4, step.gain(), 1e-9);
    assertNull(study.step(move("D16", 1.5), DAN.plus(1), job).join(), "too little to gain");
    GameStudy same = study(q -> FakeEngine.human("D16", 0.5));
    assertNull(same.step(move("D16", 5), DAN.plus(1), job).join(), "they play the same move");
  }

  @Test
  void stepsComeBiggestFirstAndAtMostFive() {
    GameStudy study = study(q -> FakeEngine.human("Q4", 0.8));
    List<StudyMove> moves =
        java.util.stream.IntStream.rangeClosed(1, 8).mapToObj(i -> move("D16", i)).toList();
    List<GameStudy.Step> steps = study.steps(moves, DAN, job).join();
    assertEquals(
        List.of(8.0, 7.0, 6.0, 5.0, 4.0), steps.stream().map(GameStudy.Step::gain).toList());
  }
}
