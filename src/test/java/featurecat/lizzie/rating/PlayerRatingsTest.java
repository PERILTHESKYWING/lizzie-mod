package featurecat.lizzie.rating;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class PlayerRatingsTest {
  private static GameRating.Side side(double rank) {
    return new GameRating.Side(rank, 80, 0.4, 0.7, 1.5, 0.08);
  }

  private static final GameRating.Side AI = new GameRating.Side(12, 80, 0.9, 0.95, 0.1, 0.0);

  private static PlayerRatings.Game game(
      int id, String date, String black, String white, String result, double b, double w) {
    return new PlayerRatings.Game(
        id,
        date,
        black,
        white,
        "",
        "",
        result,
        false,
        new GameRating("d" + id, 160, 160, 200, "", side(b), side(w)));
  }

  @Test
  void poolsEachPlayersGamesWhicheverColourAndNameTheyPlayed() {
    PlayerDirectory names = PlayerDirectory.of(List.of("小明 = xm2010"), List.of());
    List<PlayerRatings.Game> games =
        List.of(
            game(1, "2025-01-02", "小明", "Opp A", "B+R", 5.0, 3.0),
            game(2, "2025-01-05", "Opp B", "xm2010", "B+3.5", 7.0, 6.0),
            game(3, "2025/1/3", "小明 5段", "Opp A", "W+R", 4.0, 3.5));

    PlayerRatings.Table table = PlayerRatings.of(games, names);

    PlayerRatings.Player xm = table.players().get(0);
    assertEquals("小明", xm.name());
    assertEquals(List.of("小明", "xm2010", "小明 5段"), xm.names());
    assertEquals(3, xm.games().size());
    assertEquals(5.0, xm.strength(), 1e-9);
    assertEquals(1, xm.wins());
    assertEquals(2, xm.losses());
    // newest last, whatever the date format
    assertEquals(List.of(1, 3, 2), xm.games().stream().map(p -> p.game().id()).toList());
    assertEquals("Opp A", xm.games().get(0).opponent());
    assertTrue(xm.games().get(0).black());
    PlayerRatings.Player oppA = table.players().get(1);
    assertEquals("Opp A", oppA.name());
    assertEquals(3.25, oppA.strength(), 1e-9);
    assertEquals(3, table.players().size());
  }

  @Test
  void setsTheBestAndWorstTenthAsideFromTenGames() {
    List<PlayerRatings.Game> games = new ArrayList<>();
    for (int i = 0; i < 10; i++) {
      double level = i == 0 ? -1 : i == 9 ? 12 : 5;
      games.add(game(i, "2025-02-" + (10 + i), "Me", "Them" + i, "B+R", level, 3));
    }
    PlayerRatings.Player me =
        PlayerRatings.of(games, PlayerDirectory.of(List.of(), List.of())).players().get(0);

    assertEquals(5.0, me.strength(), 1e-9);
    assertEquals(10, me.games().size());
    assertEquals(5.0, me.low(), 1e-9);
    assertEquals(5.0, me.high(), 1e-9);
    assertTrue(Double.isNaN(me.recent()));
    assertTrue(me.margin() > 0);
  }

  @Test
  void recentFormIsTheLastTenGamesOnceThereAreFifteen() {
    List<PlayerRatings.Game> games = new ArrayList<>();
    for (int i = 0; i < 15; i++) {
      games.add(game(i, "2025-03-" + (10 + i), "Me", "Them", "B+R", i < 5 ? 2 : 6, 3));
    }
    PlayerRatings.Player me =
        PlayerRatings.of(games, PlayerDirectory.of(List.of(), List.of())).players().get(0);

    assertEquals(6.0, me.recent(), 1e-9);
  }

  @Test
  void leavesOutPlaceholdersSidesTooShortToJudgeAndGamesAgainstOneself() {
    List<PlayerRatings.Game> games = new ArrayList<>();
    games.add(game(1, "2025-01-01", "Black", "Me", "W+R", 5, 4));
    games.add(
        new PlayerRatings.Game(
            2,
            "2025-01-02",
            "Me",
            "Short",
            "",
            "",
            "B+R",
            false,
            new GameRating(
                "d2", 60, 60, 200, "", side(5), new GameRating.Side(4, 10, 0, 0, 0, 0))));
    games.add(game(3, "2025-01-03", "Me", "我", "B+R", 5, 4));
    PlayerDirectory names = PlayerDirectory.of(List.of("Me = 我"), List.of());

    PlayerRatings.Table table = PlayerRatings.of(games, names);

    assertEquals(1, table.players().size());
    assertEquals("Me", table.players().get(0).name());
    assertEquals(2, table.players().get(0).games().size());
    assertEquals(List.of(3), table.samePlayerGames().stream().map(PlayerRatings.Game::id).toList());
  }

  @Test
  void countsAiLikeAndPartialGames() {
    List<PlayerRatings.Game> games = new ArrayList<>();
    games.add(
        new PlayerRatings.Game(
            1,
            "2025",
            "Me",
            "X",
            "3d",
            "",
            "B+R",
            true,
            new GameRating("d1", 100, 100, 200, "", AI, side(3))));
    games.add(game(2, "2025", "Me", "X", "B+R", 5, 3));
    PlayerRatings.Player me =
        PlayerRatings.of(games, PlayerDirectory.of(List.of(), List.of())).players().get(0);

    assertEquals(1, me.aiLike());
    assertEquals(1, me.partial());
    assertEquals((0.9 + 0.4) / 2, me.firstChoice(), 1e-9);
    // the last rank a record gave, even when a later record has none
    assertEquals("3d", me.declared());
  }

  @Test
  void readsResultsAndDates() {
    assertEquals(1, PlayerRatings.outcome("B+R"));
    assertEquals(-1, PlayerRatings.outcome("w+0.5"));
    assertEquals(1, PlayerRatings.outcome("黑中盘胜"));
    assertEquals(-1, PlayerRatings.outcome("白胜3/4子"));
    assertEquals(0, PlayerRatings.outcome("Draw"));
    assertEquals(0, PlayerRatings.outcome(""));
    assertEquals("20250304", PlayerRatings.dateKey("2025-03-04"));
    assertEquals("20250304", PlayerRatings.dateKey("2025/3/4 20:15"));
    assertEquals("20250304", PlayerRatings.dateKey("20250304"));
    assertEquals("2025", PlayerRatings.dateKey("2025"));
    assertEquals("", PlayerRatings.dateKey("unknown"));
  }
}
