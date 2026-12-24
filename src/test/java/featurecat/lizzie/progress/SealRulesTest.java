package featurecat.lizzie.progress;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.rating.GameStory;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SealRulesTest {
  private static final LocalDate DAY = LocalDate.of(2026, 12, 1);

  @TempDir Path folder;

  private static MyGame game(
      int id,
      double level,
      double sd,
      int outcome,
      double opponent,
      GameStory story,
      String result) {
    return new MyGame(
        id,
        DAY.plusDays(id),
        "other",
        opponent,
        opponent,
        10,
        true,
        outcome,
        result,
        level,
        level,
        level,
        sd,
        10,
        Games.rating(level, opponent, story));
  }

  private static Set<Seal> earned(MyGame... games) {
    return SealRules.of(List.of(games), List.of(), 0).keySet();
  }

  @Test
  void aDanSealWaitsUntilTheLevelIsSettled() {
    List<MyGame> games = new ArrayList<>();
    for (int i = 0; i < 4; i++) games.add(game(i, 3.4, 0.9, -1, 3, null, "W+R"));
    assertTrue(SealRules.of(games, List.of(), 0).isEmpty());
    games.add(game(4, 3.4, 1.4, -1, 3, null, "W+R"));
    assertTrue(SealRules.of(games, List.of(), 0).isEmpty());
    games.add(game(5, 3.4, 0.9, -1, 3, null, "W+R"));
    assertEquals(
        Set.of(Seal.DAN_1, Seal.DAN_2, Seal.DAN_3), SealRules.of(games, List.of(), 0).keySet());
  }

  @Test
  void aDanSealWaitsUntilTheLevelStaysThere() {
    List<MyGame> games = new ArrayList<>();
    for (int i = 0; i < 12; i++) games.add(game(i, i % 4 == 3 ? 0.8 : 1.2, 0.5, -1, 1, null, "R"));
    assertFalse(SealRules.of(games, List.of(), 0).containsKey(Seal.DAN_1));
    games.add(game(12, 1.2, 0.5, -1, 1, null, "R"));
    games.add(game(13, 1.2, 0.5, -1, 1, null, "R"));
    games.add(game(14, 1.2, 0.5, -1, 1, null, "R"));
    games.add(game(15, 1.1, 0.5, -1, 1, null, "R"));
    assertFalse(SealRules.of(games, List.of(), 0).containsKey(Seal.DAN_1));
    games.add(game(16, 1.2, 0.5, -1, 1, null, "R"));
    assertTrue(SealRules.of(games, List.of(), 0).containsKey(Seal.DAN_1));
    assertFalse(SealRules.of(games, List.of(), 0.5).containsKey(Seal.DAN_1), "may read high");
  }

  @Test
  void beatingStrongerPlayers() {
    assertEquals(Set.of(Seal.STRONGER), earned(game(0, 3, 0.9, 1, 4.2, null, "B+R")));
    assertEquals(Set.of(Seal.STRONGER, Seal.DRAGON), earned(game(0, 3, 0.9, 1, 6, null, "B+R")));
    assertTrue(earned(game(0, 3, 0.9, -1, 6, null, "W+R")).isEmpty());
  }

  @Test
  void theStoryOfAGame() {
    double[] w = new double[151];
    double[] l = new double[150];
    java.util.Arrays.fill(w, 0.6);
    w[80] = 0.06;
    java.util.Arrays.fill(l, 1);
    l[80] = 12;
    assertTrue(earned(game(0, 3, 0.9, 1, 3, GameStory.of(w, l), "B+3.5")).contains(Seal.COMEBACK));
    GameStory clean = Games.story(150, 0.7, 1);
    assertEquals(Set.of(Seal.CLEAN, Seal.WIRE), earned(game(0, 3, 0.9, 1, 3, clean, "B+3.5")));
    assertTrue(earned(game(0, 3, 0.9, -1, 3, clean, "W+3.5")).isEmpty());
    assertFalse(
        earned(game(0, 3, 0.9, 1, 3, Games.story(150, 0.4, 1), "B+3.5")).contains(Seal.WIRE));
  }

  @Test
  void halfAPoint() {
    assertTrue(SealRules.half("B+0.5"));
    assertTrue(SealRules.half("W+0.50"));
    assertTrue(SealRules.half("b+.5"));
    assertTrue(SealRules.half("W+0.25"));
    assertFalse(SealRules.half("B+10.5"));
    assertFalse(SealRules.half("B+R"));
    assertFalse(SealRules.half(null));
  }

  @Test
  void rowsOfWinsAndDays() {
    List<MyGame> games = new ArrayList<>();
    for (int i = 0; i < 7; i++) games.add(game(i, 0, 0.9, i == 3 ? -1 : 1, 0, null, ""));
    Map<Seal, SealRules.Earned> found = SealRules.of(games, List.of(), 0);
    assertEquals(2, found.get(Seal.WINS_3).gameId());
    assertFalse(found.containsKey(Seal.WINS_5));
    assertEquals(DAY.plusDays(6), found.get(Seal.DAYS_7).day());
  }

  @Test
  void aStampStaysAndIsNewOnlyOnce() {
    MyGame win = game(0, 3, 0.9, 1, 4.2, null, "B+R");
    SealBook book = SealBook.open(folder);
    assertEquals(1, book.stamp("me", SealRules.of(List.of(win), List.of(), 0)).size());
    SealBook again = SealBook.open(folder);
    assertEquals(0, again.stamp("me", SealRules.of(List.of(win), List.of(), 0)).size());
    // the game is gone, the seal is not
    again.stamp("me", Map.of());
    assertEquals(DAY, again.stamps().get(Seal.STRONGER).day());
    again.stamp("you", Map.of());
    assertTrue(again.stamps().isEmpty());
  }
}
