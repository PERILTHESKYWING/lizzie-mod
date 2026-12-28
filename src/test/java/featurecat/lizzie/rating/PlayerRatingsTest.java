package featurecat.lizzie.rating;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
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
    return game(id, date, black, "", white, "", result, b, w);
  }

  private static PlayerRatings.Game game(
      int id,
      String date,
      String black,
      String blackRank,
      String white,
      String whiteRank,
      String result,
      double b,
      double w) {
    return new PlayerRatings.Game(
        id,
        date,
        black,
        white,
        blackRank,
        whiteRank,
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
    assertTrue(xm.strength() > 3.5 && xm.strength() < 6.5, "level " + xm.strength());
    assertTrue(xm.margin() > 0.5, "three games leave room for doubt: " + xm.margin());
    assertEquals(1, xm.wins());
    assertEquals(2, xm.losses());
    // newest last, whatever the date format
    assertEquals(List.of(1, 3, 2), xm.games().stream().map(p -> p.game().id()).toList());
    assertEquals("Opp A", xm.games().get(0).opponent());
    assertTrue(xm.games().get(0).black());
    PlayerRatings.Player oppA = table.players().get(1);
    assertEquals("Opp A", oppA.name());
    assertTrue(oppA.strength() < xm.strength());
    assertEquals(3, table.players().size());
  }

  @Test
  void aKyuPlayersGamesDoNotMakeThemADanPlayer() {
    // the grading model knows dan players only: it grades a 5 kyu's games at about 2 dan
    List<PlayerRatings.Game> games = new ArrayList<>();
    for (int i = 0; i < 20; i++) {
      double mine = i % 2 == 0 ? 1.4 : 2.6;
      String day = "2025-02-" + (i < 9 ? "0" : "") + (i + 1);
      String won = i % 4 < 2 ? "B+R" : "W+R";
      games.add(game(i, day, "Me", "5k", "Them" + i, "5k", won, mine, 4 - mine));
    }
    PlayerRatings.Player me =
        PlayerRatings.of(games, PlayerDirectory.of(List.of(), List.of())).players().get(0);

    assertEquals(20, me.games().size());
    assertTrue(me.strength() > -6 && me.strength() < -1, "level " + me.strength());
    assertTrue(me.low() < me.strength() && me.strength() < me.high());
  }

  @Test
  void looksTenGamesBackOnceThereAreFifteen() {
    List<PlayerRatings.Game> games = new ArrayList<>();
    LocalDate start = LocalDate.of(2023, 1, 1);
    for (int i = 0; i < 24; i++) {
      String day = start.plusMonths(i).toString();
      games.add(game(i, day, "Me", "Them", "", i < 14 ? 3 : 8, 5));
    }
    PlayerDirectory names = PlayerDirectory.of(List.of(), List.of());

    PlayerRatings.Player me = PlayerRatings.of(games, names).players().get(0);
    assertEquals(me.games().get(13).level(), me.earlier(), 1e-12);
    assertTrue(me.earlier() < me.strength() - 0.5, me.earlier() + " to " + me.strength());

    PlayerRatings.Player young = PlayerRatings.of(games.subList(0, 14), names).players().get(0);
    assertTrue(Double.isNaN(young.earlier()));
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
    assertEquals(1, PlayerRatings.outcome("黑中盤勝"));
    assertEquals(1, PlayerRatings.outcome("黒中押し勝ち"));
    assertEquals(-1, PlayerRatings.outcome("白2目半勝"));
    assertEquals(-1, PlayerRatings.outcome("백 불계승"));
    assertEquals(0, PlayerRatings.outcome("Draw"));
    assertEquals(0, PlayerRatings.outcome(""));
    assertEquals("20250304", PlayerRatings.dateKey("2025-03-04"));
    assertEquals("20250304", PlayerRatings.dateKey("2025/3/4 20:15"));
    assertEquals("20250304", PlayerRatings.dateKey("20250304"));
    assertEquals("2025", PlayerRatings.dateKey("2025"));
    assertEquals("", PlayerRatings.dateKey("unknown"));
  }
}
