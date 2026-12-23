package featurecat.lizzie.progress;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LeagueBookTest {
  private static final LocalDate WEDNESDAY = LocalDate.of(2026, 12, 23);

  @TempDir Path folder;

  private static List<Rival> rivals(int count, int points) {
    List<Rival> all = new ArrayList<>();
    for (int i = 0; i < count; i++) {
      List<Rival.Game> games = new ArrayList<>();
      for (int k = 0; k < 20; k++) games.add(new Rival.Game(points, k % 2 == 0, "x"));
      all.add(new Rival("r" + i, "Rival " + i, 3 + 0.1 * i, games));
    }
    return all;
  }

  private static List<MyGame> week(LocalDate monday, int games, double shown) {
    List<MyGame> mine = new ArrayList<>();
    for (int i = 0; i < games; i++) {
      mine.add(
          Games.mine((int) monday.toEpochDay() * 10 + i, monday.plusDays(i % 3), 3, shown, 1, ""));
    }
    return mine;
  }

  @Test
  void aNewPlayersRecentWeeksAreALadderAlready() {
    List<MyGame> mine = new ArrayList<>();
    LocalDate monday = LocalDate.of(2026, 12, 21);
    for (int back = 4; back >= 0; back--) mine.addAll(week(monday.minusWeeks(back), 5, 6));
    List<LeagueBook.Result> weeks =
        LeagueBook.open(folder).upTo(WEDNESDAY, "me", 3, mine, rivals(20, 10), true);
    assertEquals(5, weeks.size());
    assertEquals(League.HUMBLE, weeks.get(0).week().league());
    assertTrue(weeks.get(0).up());
    assertEquals(League.THINKER, weeks.get(4).week().league());
    assertEquals(monday, weeks.get(4).week().monday());
  }

  @Test
  void nobodyMovesUpWithoutPlayingOrDownEver() {
    LocalDate monday = LocalDate.of(2026, 12, 21);
    List<MyGame> mine = new ArrayList<>(week(monday.minusWeeks(2), 5, 6));
    mine.addAll(week(monday.minusWeeks(1), 1, 0));
    List<LeagueBook.Result> weeks =
        LeagueBook.open(folder).upTo(WEDNESDAY, "me", 3, mine, rivals(20, 10), true);
    assertEquals(3, weeks.size());
    assertTrue(weeks.get(0).up());
    assertFalse(weeks.get(1).up());
    assertEquals(League.PLAIN, weeks.get(1).week().league());
    assertEquals(League.PLAIN, weeks.get(2).week().league());
    assertFalse(weeks.get(2).up());
  }

  @Test
  void tablesAreKeptAndALateGameStillCounts() throws Exception {
    LocalDate monday = LocalDate.of(2026, 12, 21);
    List<MyGame> mine = new ArrayList<>(week(monday, 1, 3));
    LeagueBook.Result before =
        LeagueBook.open(folder).upTo(WEDNESDAY, "me", 3, mine, rivals(20, 10), true).get(0);
    assertTrue(Files.isRegularFile(folder.resolve(LeagueBook.FILE)));
    mine.addAll(week(monday, 5, 7));
    // other players now: the table must not change
    LeagueBook.Result after =
        LeagueBook.open(folder).upTo(WEDNESDAY, "me", 3, mine, rivals(9, 26), true).get(0);
    assertEquals(before.week().seats(), after.week().seats());
    assertTrue(after.points() > before.points());
  }

  @Test
  void onlyTheBestFiveGamesCount() {
    LocalDate monday = LocalDate.of(2026, 12, 21);
    LeagueWeek week = LeagueWeek.deal(monday, League.HUMBLE, 3, rivals(20, 10), List.of(), 1);
    LeagueWeek.Line five = me(week.table("me", 3, week(monday, 5, 3), WEDNESDAY));
    LeagueWeek.Line nine = me(week.table("me", 3, week(monday, 9, 3), WEDNESDAY));
    assertEquals(5 * (Points.EVEN + Points.WIN), five.points());
    assertEquals(five.points(), nine.points());
    assertEquals(9, nine.games());
  }

  @Test
  void aSmallLibraryGetsStandIns() {
    LeagueWeek week =
        LeagueWeek.deal(
            LocalDate.of(2026, 12, 21), League.HUMBLE, 3, rivals(2, 10), List.of(), 7);
    assertEquals(LeagueWeek.TABLE - 1, week.seats().size());
    assertEquals(7, week.seats().stream().filter(s -> s.name().isEmpty()).count());
    assertEquals(LeagueWeek.fromJson(week.toJson()), week);
  }

  @Test
  void aPlayerAloneInTheLibraryMeetsTheirOwnEarlierWeeks() {
    LocalDate monday = LocalDate.of(2026, 12, 21);
    List<MyGame> mine = new ArrayList<>();
    for (int back = 12; back > 0; back--) mine.addAll(week(monday.minusWeeks(back), 4, 3));
    mine.addAll(week(monday, 1, 3));

    LeagueWeek week = LeagueWeek.deal(monday, League.HUMBLE, 3, List.of(), mine, 7);

    assertFalse(week.hasStandIns());
    assertEquals(9, week.seats().stream().map(LeagueWeek.Seat::self).distinct().count());
    for (LeagueWeek.Seat s : week.seats()) {
      assertTrue(s.self().isBefore(monday));
      assertEquals(4 * (Points.EVEN + Points.WIN), s.points(monday, monday.plusDays(6)));
      // on Monday they had played as much as they had on that Monday
      assertEquals(2 * (Points.EVEN + Points.WIN), s.points(monday, monday));
    }
    assertEquals(LeagueWeek.fromJson(week.toJson()), week);
  }

  @Test
  void standInsMakeRoomOnceThereIsSomebodyReal() {
    LocalDate monday = LocalDate.of(2026, 12, 21);
    List<MyGame> mine = week(monday, 1, 3);
    LeagueWeek before =
        LeagueBook.open(folder)
            .upTo(WEDNESDAY, "me", 3, mine, rivals(2, 10), true)
            .get(0)
            .week();
    LeagueWeek after =
        LeagueBook.open(folder)
            .upTo(WEDNESDAY, "me", 3, mine, rivals(20, 10), true)
            .get(0)
            .week();
    assertTrue(before.hasStandIns());
    assertFalse(after.hasStandIns());
    for (LeagueWeek.Seat s : before.seats()) {
      if (!s.standIn()) assertTrue(after.seats().contains(s), "whoever sat there stays");
    }
  }

  @Test
  void gamesGradedLaterBringTheirWeeksIntoTheBook() {
    LocalDate monday = LocalDate.of(2026, 12, 21);
    List<MyGame> mine = new ArrayList<>(week(monday, 5, 3));
    LeagueBook.open(folder).upTo(WEDNESDAY, "me", 3, mine, rivals(20, 10), true);
    mine.addAll(0, week(monday.minusWeeks(1), 5, 6));
    mine.addAll(0, week(monday.minusWeeks(3), 5, 6));
    List<LeagueBook.Result> weeks =
        LeagueBook.open(folder).upTo(WEDNESDAY, "me", 3, mine, rivals(20, 10), true);
    assertEquals(3, weeks.size());
    assertEquals(monday.minusWeeks(3), weeks.get(0).week().monday());
    assertEquals(League.FIGHTER, weeks.get(2).week().league());
  }

  @Test
  void nothingIsWrittenDownWhileGamesAreStillGraded() {
    LocalDate monday = LocalDate.of(2026, 12, 21);
    LeagueBook.open(folder).upTo(WEDNESDAY, "me", 3, week(monday, 5, 6), rivals(20, 10), false);
    assertFalse(Files.exists(folder.resolve(LeagueBook.FILE)));
  }

  @Test
  void anotherPlayerStartsAgain() {
    LocalDate monday = LocalDate.of(2026, 12, 21);
    LeagueBook.open(folder).upTo(WEDNESDAY, "me", 3, week(monday, 5, 6), rivals(20, 10), true);
    List<LeagueBook.Result> other =
        LeagueBook.open(folder)
            .upTo(WEDNESDAY, "you", 3, week(monday.minusWeeks(1), 5, 6), rivals(20, 10), true);
    assertEquals(2, other.size());
  }

  @Test
  void aBrokenFileIsStartedAnew() throws Exception {
    Files.writeString(folder.resolve(LeagueBook.FILE), "{\"weeks\":[{\"monday\":\"x\"}]}");
    assertEquals(
        1, LeagueBook.open(folder).upTo(WEDNESDAY, "me", 3, List.of(), rivals(20, 10), true).size());
  }

  private static LeagueWeek.Line me(List<LeagueWeek.Line> table) {
    return table.stream().filter(LeagueWeek.Line::me).findFirst().orElseThrow();
  }
}
