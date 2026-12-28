package featurecat.lizzie.practice;

import static featurecat.lizzie.practice.ReadingFinderTest.game;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.explorer.PlayedGame;
import featurecat.lizzie.study.FakeEngine;
import featurecat.lizzie.study.StudyAnswer;
import featurecat.lizzie.study.StudyEngine;
import featurecat.lizzie.study.StudyQuery;
import featurecat.lizzie.study.Tenuki;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.IntToDoubleFunction;
import org.junit.jupiter.api.Test;

class JudgementTest {
  /** A wall down the middle, Black left and White right, with a White stone lost on the left. */
  private static final PlayedGame WALL = wall();

  private static PlayedGame wall() {
    StringBuilder moves = new StringBuilder();
    for (int row = 1; row <= 19; row++) moves.append("K" + row + " L" + row + " ");
    return game(moves + "D4 C4 D3 C6"); // White's C4 and C6 have no hope; Black is to move
  }

  /** Black owns the left ten columns; the answer is from the side of Black, who is to move. */
  private static StudyAnswer counted(double lead) {
    return answer(p -> p % 19 <= 9 ? 0.98 : -0.98, lead);
  }

  private static StudyAnswer answer(IntToDoubleFunction ownership, double lead) {
    double[] owners = new double[361];
    Arrays.setAll(owners, ownership);
    return new StudyAnswer(100, 0.5, lead, List.of(), owners, new double[0], new double[0]);
  }

  private static int point(String name) {
    return StudyQuery.point(name, 19, 19);
  }

  @Test
  void kataGoIsToldOfAKoThatWasJustTaken() {
    PlayedGame game = game("P10 Q12 Q11 R11 Q9 S10 C3 R9 R10 Q10 C9");
    StudyQuery query = Questions.query(game, 10);
    assertEquals(1, query.moveCount());
    assertFalse(query.position().isLegal(point("R10")), "Black cannot take it back at once");
    assertTrue(query.blackToMove());
    assertEquals(
        Arrays.toString(game.after(10).copyCells()), Arrays.toString(query.position().copyCells()));

    boolean[] black = {true, true, false};
    PlayedGame twice =
        new PlayedGame("t", game.info(), game.start(), new int[] {60, 70, 80}, black);
    assertTrue(Questions.query(twice, 1).blackToMove(), "Black played twice in a row");
    assertFalse(Questions.query(twice, 2).blackToMove());
  }

  @Test
  void theEndOfAGameIsCounted() {
    Counting counting = Counting.of(WALL, 7.5, counted(11.8)).orElseThrow();
    assertEquals(Set.of(point("C4"), point("C6")), counting.dead());
    assertEquals(190 - 171 - 7.5, counting.score(), 1e-9);
    assertTrue(counting.black().contains(point("C4")), "Black's once it is off");
    assertEquals(Set.of(point("K5")), counting.wronglyLifted(Set.of(point("C4"), point("K5"))));
    assertEquals(Set.of(point("C6")), counting.missed(Set.of(point("C4"))));
  }

  @Test
  void stonesThatShareTheirFateComeOffTogether() {
    Counting counting = Counting.of(WALL, 7.5, counted(11.8)).orElseThrow();
    assertEquals(Set.of(point("C4"), point("C6")), counting.together(point("C6")));
    assertEquals(
        Set.of(point("D3"), point("D4")),
        counting.together(point("D4")),
        "a living chain comes off alone, not with everything around it");
    assertEquals(19, counting.together(point("L1")).size());
    assertTrue(counting.together(point("A1")).isEmpty());
  }

  @Test
  void aGameThatIsNotOverIsNotCounted() {
    assertTrue(Counting.of(WALL, 7.5, counted(5)).isEmpty(), "KataGo sees another score");
    assertTrue(
        Counting.of(WALL, 7.5, answer(p -> p % 19 <= 9 ? 0.98 : -0.3, 11.8)).isEmpty(),
        "too much is open");
  }

  @Test
  void aGroupKataGoIsNotSureOfIsNeverWrong() {
    Counting counting =
        Counting.of(
                WALL, 7.5, answer(p -> p == point("C6") ? 0.6 : p % 19 <= 9 ? 0.98 : -0.98, 11.8))
            .orElseThrow();
    assertEquals(Set.of(point("C6")), counting.unsure());
    assertTrue(counting.wronglyLifted(Set.of(point("C6"))).isEmpty());
    assertTrue(counting.missed(Set.of(point("C4"))).isEmpty());
  }

  @Test
  void theWeakestGroupStandsOut() {
    // Three groups of three: Black's in the corner, White's above it, Black's far away.
    PlayedGame game = game("C3 C9 C4 C10 C5 C11 Q3 Q16 Q4 Q17 Q5 Q15 K10");
    IntToDoubleFunction owners =
        p -> { // White is to move
          int x = p % 19;
          int row = 19 - p / 19;
          if (x == 2 && row <= 5) return 0.2; // Black's: 40% safe
          if (x == 2) return 0.6;
          return row < 10 ? -0.9 : 0.9;
        };
    WeakGroup weak = WeakGroup.of(game, 13, answer(owners, 0)).orElseThrow();
    assertEquals(4, weak.groups().size(), "the single stone is no group");
    assertTrue(weak.weakest().black());
    assertEquals(0.4, weak.weakest().safe(), 1e-9);
    assertTrue(weak.isRight(point("C4")));
    assertFalse(weak.isRight(point("C10")));
    assertTrue(
        WeakGroup.of(game, 13, answer(p -> p % 19 == 2 ? 0 : 0.9, 0)).isEmpty(),
        "two groups are as weak as each other");
  }

  @Test
  void theSearchGoesOnToTheNextGameUntilOneIsClear() throws Exception {
    int[] asked = new int[1];
    try (GameShelf games = new GameShelf(noGames(), new Random(3));
        StudyEngine engine =
            new StudyEngine(
                () ->
                    new FakeEngine(
                        query -> {
                          asked[0]++;
                          return FakeEngine.answer(i -> 0);
                        }))) {
      Questions questions = new Questions(games, engine, new Random(3));
      Optional<WeakGroup> found = questions.weakGroup(new StudyEngine.Job()).get();
      assertTrue(found.isEmpty());
      assertTrue(asked[0] > 5, "asked " + asked[0]);
    }
  }

  @Test
  void aMoveIsSenteWhenPlayingElsewhereCosts() {
    Tenuki.Verdict verdict =
        new Tenuki.Verdict(
            Tenuki.Answer.NO,
            6,
            "D3",
            "Q16",
            List.of("Q16", "D3"),
            new featurecat.lizzie.study.Region(List.of(), 0));
    SenteQuestion question = new SenteQuestion(game("C3 C9 C4"), 3, verdict);
    assertEquals("C4", question.lastName());
    assertTrue(question.isRight(true));
    assertFalse(question.isRight(false));
  }

  @Test
  void aClearQuestionOfTheOtherKindIsKeptForLater() {
    Questions questions = new Questions(null, null, new Random(1));
    SenteQuestion sente = sente(Tenuki.Answer.NO, 6);
    assertEquals(Optional.empty(), questions.keep(sente, Tenuki.Answer.YES));
    assertEquals(sente, questions.spare(Tenuki.Answer.NO));
    assertNull(questions.spare(Tenuki.Answer.NO), "asked once only");
    assertEquals(Optional.of(sente), questions.keep(sente, null), "the first may be either");
    assertEquals(Optional.empty(), questions.keep(sente(Tenuki.Answer.EITHER, 4), null));
    assertEquals(Optional.empty(), questions.keep(sente(Tenuki.Answer.NO, 2), null));
  }

  private static SenteQuestion sente(Tenuki.Answer answer, double cost) {
    return new SenteQuestion(
        game("C3 C9 C4"),
        3,
        new Tenuki.Verdict(
            answer,
            cost,
            "D3",
            "Q16",
            List.of("Q16", "D3"),
            new featurecat.lizzie.study.Region(List.of(), 0)));
  }

  private static GameShelf.Library noGames() {
    return new GameShelf.Library() {
      @Override
      public void games(Consumer<List<featurecat.lizzie.explorer.OpeningDatabase.GameRef>> to) {
        to.accept(List.of());
      }

      @Override
      public String record(int id) {
        return null;
      }
    };
  }
}
