package featurecat.lizzie.boss;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.explorer.GoPosition;
import featurecat.lizzie.mygames.MyGames;
import featurecat.lizzie.study.AnswerLog.Answer;
import featurecat.lizzie.study.HumanLens;
import featurecat.lizzie.study.StudyEngine;
import featurecat.lizzie.study.StudyQuery;
import featurecat.lizzie.study.StudyRank;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class TrickFinderTest {
  @TempDir Path folder;

  private final FakeKataGo nobody =
      new FakeKataGo(
          q -> {
            throw new IllegalStateException("no engine");
          });

  private static int rated(int number) {
    return 1200 + 20 * number;
  }

  /** Offers rated 1200 to 2780, every third of them honest. */
  private static List<Trick> many() {
    List<Trick> tricks = new ArrayList<>();
    for (int i = 0; i < 80; i++) {
      Trick trick = TailFightTest.trick(i, i % 3 == 0);
      var puzzle = trick.puzzle();
      tricks.add(
          new Trick(
              new featurecat.lizzie.practice.Puzzle(
                  puzzle.game(), puzzle.right(), puzzle.line(), 6, rated(i), puzzle.phase(), false),
              trick.bait(),
              trick.cost(),
              trick.punished(),
              false));
    }
    return tricks;
  }

  private static Answer offered(Trick trick, int second) {
    return new Answer(
        Instant.ofEpochSecond(second),
        TailFight.OFFER,
        "",
        "",
        "",
        true,
        2000,
        0,
        "",
        0,
        trick.id(),
        0);
  }

  @Test
  void nineOffersGetHarderAndThreeAreHonestButNeverTwoInARow() {
    for (int seed = 0; seed < 50; seed++) {
      List<Trick> nine =
          TrickFinder.choose(List.of(), many(), 2000, Map.of(), new Random(seed)::nextDouble);
      assertEquals(9, nine.size());
      assertEquals(9, new HashSet<>(nine.stream().map(Trick::id).toList()).size());
      assertEquals(3, nine.stream().filter(Trick::isHonest).count());
      assertFalse(nine.get(0).isHonest());
      for (int i = 1; i < 9; i++) {
        assertFalse(nine.get(i).isHonest() && nine.get(i - 1).isHonest());
      }
      assertTrue(nine.get(0).puzzle().rating() < 1850);
      assertTrue(nine.get(8).puzzle().rating() > 2000);
    }
  }

  @Test
  void nothingComesAgainWhileOtherOffersAreLeft() {
    List<Answer> answers = new ArrayList<>();
    Set<String> seen = new HashSet<>();
    Random random = new Random(3);
    for (int fight = 0; fight < 5; fight++) {
      List<Trick> nine =
          TrickFinder.choose(
              List.of(), many(), 2000, TrickFinder.lastOffered(answers), random::nextDouble);
      for (Trick trick : nine) {
        assertTrue(seen.add(trick.id()), "fight " + fight);
        answers.add(offered(trick, answers.size()));
      }
    }
  }

  @Test
  void theMountainSaysHowHardItIsAndThePlayersOwnRatingMovesItHalfOfTheWay() {
    int dan1 = StudyRank.dan(1).index();
    assertEquals(2000, TrickFinder.rating(dan1, List.of()), 1e-9);
    List<Answer> answers = new ArrayList<>();
    for (int i = 0; i < 40; i++) {
      answers.add(
          new Answer(
              Instant.ofEpochSecond(i), "puzzle", "", "", "", true, 2200, 0, "", 0, "p" + i, 0));
    }
    double rating = TrickFinder.rating(dan1, answers);
    assertTrue(rating > 2100 && rating <= 2150, "" + rating);
  }

  @Test
  void whatWorkedOnThePlayerComesFirstAndNeedsNoEngine() throws Exception {
    // Move 41 gives 8 points away. Move 60 is a trick: it costs 2, and move 61 falls for it.
    OwnGames.keep(
        folder, "f1", "2026-12-03", n -> n < 41 ? 6 : n < 60 ? -2 : n < 61 ? 0 : -5, 41, 61);
    try (MyGames games = OwnGames.open(folder, nobody)) {
      TrickFinder finder =
          new TrickFinder(
              games,
              null,
              new TrickMaker(nobody.engine, new HumanLens(nobody.engine, null), 10),
              () -> 0.5);
      List<Trick> nine =
          finder.nine(20, List.of(), new StudyEngine.Job()).get(20, TimeUnit.SECONDS);
      List<Trick> own = nine.stream().filter(Trick::own).toList();
      assertEquals(List.of("f1:60", "f1:40"), own.stream().map(Trick::id).toList());
      Trick trick = own.get(0);
      assertFalse(trick.isHonest());
      assertEquals(5, trick.cost(), 0.01);
      assertEquals(Set.of("T1", "S1"), names(trick));
      assertEquals(trick.punished().get(0), StudyQuery.name(trick.bait(), 19, 19));
      assertEquals("T1", trick.punished().get(1));
      assertEquals("huanle_88", trick.puzzle().game().info().whitePlayer());
      assertTrue(
          trick
              .puzzle()
              .position()
              .isLegal(trick.bait(), trick.puzzle().isBlackToMove() ? GoPosition.BLACK : 2));

      Map<String, Integer> last = new HashMap<>(Map.of("f1:60", 4));
      List<Answer> answers = List.of(offered(trick, 1));
      assertEquals(TrickFinder.lastOffered(answers).keySet(), last.keySet());
      List<Trick> later = finder.nine(20, answers, new StudyEngine.Job()).get();
      assertEquals(List.of("f1:40"), later.stream().filter(Trick::own).map(Trick::id).toList());
    }
  }

  private static Set<String> names(Trick trick) {
    Set<String> names = new HashSet<>();
    for (int point : trick.puzzle().right()) names.add(StudyQuery.name(point, 19, 19));
    return names;
  }

  @Test
  void theOffersThatComeWithTheAppAreSound() {
    List<Trick> shipped = TrickFinder.shipped();
    Set<String> ids = new HashSet<>();
    for (Trick trick : shipped) {
      assertTrue(ids.add(trick.id()), trick.id() + " is there twice");
      GoPosition position = trick.puzzle().position();
      byte colour = trick.puzzle().isBlackToMove() ? GoPosition.BLACK : GoPosition.WHITE;
      assertTrue(position.isLegal(trick.bait(), colour), trick.id());
      for (int right : trick.puzzle().right()) {
        assertTrue(position.isLegal(right, colour), trick.id());
      }
      if (trick.isHonest()) continue;
      assertTrue(trick.cost() >= TrickMaker.COST, trick.id());
      assertEquals(StudyQuery.name(trick.bait(), 19, 19), trick.punished().get(0), trick.id());
    }
  }

  @Test
  void theBaitIsTheWrongMoveThatPlayersLikeBest() throws Exception {
    // Everything is equally likely on this board, so nothing is natural enough for a bait.
    FakeKataGo kataGo = new FakeKataGo(q -> new FakeKataGo.Says(0, 0, List.of("C7"), List.of(1.0)));
    kataGo.likes = Map.of("C7", 0.5, "D6", 0.3, "A9", 0.1);
    TrickMaker maker = new TrickMaker(kataGo.engine, new HumanLens(kataGo.engine, null), 10);
    kataGo.only = Map.of("D6", -5.0, "A9", -20.0);
    Trick made =
        maker
            .trick(TailFightTest.trick(1, false).puzzle(), StudyRank.dan(1), new StudyEngine.Job())
            .get()
            .orElseThrow();
    assertEquals("D6", StudyQuery.name(made.bait(), 9, 9));
    assertEquals(6, made.cost(), 1e-9);
    assertEquals("D6", made.punished().get(0));
    Trick honest =
        maker
            .honest(TailFightTest.trick(1, false).puzzle(), StudyRank.dan(1), new StudyEngine.Job())
            .get()
            .orElseThrow();
    assertTrue(honest.isHonest());
  }
}
