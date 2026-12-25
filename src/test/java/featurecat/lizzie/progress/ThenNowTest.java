package featurecat.lizzie.progress;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;

class ThenNowTest {
  private static final LocalDate TODAY = LocalDate.of(2026, 12, 25);

  /** Games every other day whose loss per move falls from 2 to 1 point. */
  private static List<MyGame> games(int n) {
    Random random = new Random(4);
    List<MyGame> games = new ArrayList<>();
    for (int i = 0; i < n; i++) {
      double loss = 2 - i / (n - 1.0) + 0.1 * random.nextGaussian();
      games.add(
          BookkeeperTest.game(
              i,
              TODAY.minusDays(2L * (n - 1 - i)),
              i % 2 == 0 ? 1 : -1,
              3,
              Games.story(220, 0.5, loss),
              ""));
    }
    return games;
  }

  @Test
  void seesWhatGotBetterAndWhatOnlyLooksIt() {
    List<MyGame> games = games(100);
    ThenNow t = ThenNow.of(games, BookkeeperTest.flat(games), TODAY.minusMonths(3));
    assertEquals(ThenNow.GAMES, t.games());
    assertFalse(t.then().isAfter(TODAY.minusMonths(3)));
    assertEquals(ThenNow.Measure.values().length, t.rows().size());
    for (ThenNow.Row r : t.rows()) {
      boolean loss = r.measure().isLoss();
      assertEquals(loss, r.certain(), r.toString());
      if (loss) assertTrue(r.better() && r.then() - r.now() > 0.2, r.toString());
    }
  }

  @Test
  void aShortPastIsComparedAsFarAsItGoes() {
    List<MyGame> games = games(24);
    ThenNow t = ThenNow.of(games, BookkeeperTest.flat(games), TODAY.minusYears(1));
    assertEquals(12, t.games());
    assertEquals(games.get(11).day(), t.then());
    assertNull(ThenNow.of(games(9), BookkeeperTest.flat(games(9)), TODAY.minusYears(1)));
    List<MyGame> week = games(10);
    assertNull(ThenNow.of(week, BookkeeperTest.flat(week), TODAY), "days apart, not months");
  }

  @Test
  void theLineOfALossFollowsTheGames() {
    List<MyGame> games = games(100);
    List<Trend.Dot> dots = Trend.of(Trend.Loss.MIDDLE, games);
    assertEquals(100, dots.size());
    assertTrue(dots.get(5).smooth() > 1.7 && dots.get(95).smooth() < 1.3);
    double jumps = 0;
    double steps = 0;
    for (int i = 1; i < 100; i++) {
      jumps += Math.abs(dots.get(i).value() - dots.get(i - 1).value());
      steps += Math.abs(dots.get(i).smooth() - dots.get(i - 1).smooth());
    }
    assertTrue(steps < jumps / 4);
    assertTrue(Trend.of(Trend.Loss.ALL, List.of(Games.mine(1, TODAY, 3, 3, 1, ""))).isEmpty());
    assertEquals(1, Trend.turn(dots), "less is lost");
    List<Trend.Dot> back = new ArrayList<>(dots);
    java.util.Collections.reverse(back);
    assertEquals(-1, Trend.turn(back));
    assertEquals(0, Trend.turn(dots.subList(0, 9)), "too few to tell");
    List<Trend.Dot> twice = new ArrayList<>(dots.subList(0, 20));
    twice.addAll(dots.subList(0, 20));
    assertEquals(0, Trend.turn(twice), "the same games again");
  }
}
