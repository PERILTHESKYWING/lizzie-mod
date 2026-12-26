package featurecat.lizzie.explorer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class GameDatesTest {
  private static final LocalDate TODAY = LocalDate.of(2026, 12, 25);

  private static String of(String recorded, String path) {
    return GameDates.of(recorded, path, GameDates.order(List.of(path), TODAY, "GB"), TODAY, null);
  }

  @ParameterizedTest
  @CsvSource(
      delimiter = '|',
      value = {
        "2025-03-04 Bob.sgf | 2025-03-04",
        "Bob 2025.3.4.sgf | 2025-03-04",
        "2025_03_04_153000.sgf | 2025-03-04",
        "2025/03/04.sgf | 2025-03-04",
        "20250304.sgf | 2025-03-04",
        "game20250304-2.sgf | 2025-03-04",
        "20250304153000.sgf | 2025-03-04",
        "2025-03-04T15-30.sgf | 2025-03-04",
        "2025年3月4日 对小王.sgf | 2025-03-04",
        "２０２５年３月４日.sgf | 2025-03-04",
        "二〇二五年三月十四日.sgf | 2025-03-14",
        "二零二五年十二月三十一日.sgf | 2025-12-31",
        "2025년 3월 4일.sgf | 2025-03-04",
        "25年3月4日.sgf | 2025-03-04",
        "令和7年3月4日.sgf | 2025-03-04",
        "民國114年3月4日.sgf | 2025-03-04",
        "4 March 2025 club.sgf | 2025-03-04",
        "Mar 4th, 2025.sgf | 2025-03-04",
        "Mar-04-25 Bob.sgf | 2025-03-04",
        "2025Mar04.sgf | 2025-03-04",
        "4Mar2025.sgf | 2025-03-04",
        "04-03-2025.sgf | 2025-03-04",
        "4.3.2025 Bob.sgf | 2025-03-04",
        "03-14-2025.sgf | 2025-03-14",
        "14032025.sgf | 2025-03-14",
        "2568-03-04.sgf | 2025-03-04",
        "250314 Bob.sgf | 2025-03-14",
        "1846-09-11 ear-reddening.sgf | 1846-09-11",
        "1798020521030014342.sgf | 2026-12-23",
        "2025/3/4/bob-me.sgf | 2025-03-04",
        "2025-03/04 vs Bob.sgf | 2025-03-04",
        "2025年/3月/4日 Bob.sgf | 2025-03-04",
        "2025/March/4 Bob.sgf | 2025-03-04",
        "2025 club/3月4日 Bob.sgf | 2025-03-04",
        "2025 club/Mar 4 Bob.sgf | 2025-03-04",
        "2025 club/0314 Bob.sgf | 2025-03-14",
        "2025/3-14 Bob.sgf | 2025-03-14",
        "2025/Bob 03-14.sgf | 2025-03-14",
        "2025 03 04 Bob.sgf | 2025-03-04",
        "04 03 2025 Bob.sgf | 2025-03-04",
        "2025 - 3 - 4 Bob.sgf | 2025-03-04",
        "2025-03/04.sgf | 2025-03-04",
        "2025-03 Bob.sgf | 2025-03",
        "2025/03/Bob.sgf | 2025-03",
        "Club final 2025.sgf | 2025",
        "kifu.zip!2025-03-04 Bob.sgf#3 | 2025-03-04",
      })
  void theNameOfAFileSaysWhenTheGameWasPlayed(String path, String day) {
    assertEquals(day, of("", path));
  }

  @ParameterizedTest
  @CsvSource(
      value = {
        "Bob vs Alice.sgf",
        "Bob B+7.5.sgf",
        "game 12 round 3.sgf",
        "komi 6.5 board 19x19.sgf",
        "2025-13-45.sgf",
        "V350858106 vs a5331242700.sgf",
        "Mark 12 of 20.sgf",
        "''"
      })
  void otherFiguresAreNoDate(String path) {
    assertEquals("", of("", path).replaceAll("^2025$", ""));
  }

  @ParameterizedTest
  @CsvSource(
      delimiter = '|',
      value = {
        "Club League 2024 2-1 win.sgf | 2024",
        "Nationals 2024 3-1.sgf | 2024",
        "2024/2-1 win.sgf | 2024",
        "2024/3-0 胜.sgf | 2024",
        "2024/game 12-13.sgf | 2024",
        "2024/board 1213.sgf | 2024",
        "KGS 2019 1 2.sgf | 2019",
        "game 1 2 2019.sgf | 2019",
        "me vs jan 9 19x19.sgf | ''",
        "me vs jan 9 19路.sgf | ''",
      })
  void aScoreARoundAndABoardAreNoDay(String path, String left) {
    assertEquals(left, of("", path));
    assertEquals("2024-05-17", of("2024-05-17", path), "and never put a real date aside");
  }

  @Test
  void aYearOrAMonthInTheRecordIsNotContradicted() {
    assertEquals("1846", of("1846", "Shusaku/2019/1-2 Shusaku.sgf"));
    assertEquals("1846-09", of("1846-09", "2019-01-05/Shusaku.sgf"));
    assertEquals("about 1840", of("about 1840", "Shusaku 2019-01-05.sgf"));
    assertEquals("1846-09-11", of("1846-09", "1846-09-11 Shusaku.sgf"));
    assertEquals("2024-06-01", of("2026", "2024-06-01 Bob.sgf"), "typed in later");
  }

  @Test
  void aDayThatHasNotComeIsNoDay() {
    assertEquals("", of("", "20281224.sgf"));
    assertEquals("2026-12-25", of("", "2026-12-25.sgf"));
  }

  @Test
  void aDayInTheRecordStaysUnlessTheNameSaysAnEarlierOne() {
    assertEquals("2025-03-04", of("2025-03-04", "Bob.sgf"));
    assertEquals("2025-03-04 20:15", of("2025-03-04 20:15", "Bob.sgf"), "as it was written");
    assertEquals("2025-03-04", of("2025/3/4", "Bob.sgf"));
    assertEquals("2025-03-04", of("March 4, 2025", "Bob.sgf"));
    // typed in long after it was played
    assertEquals("2024-06-01", of("2026-12-20", "2024-06-01 Bob.sgf"));
    // saved again later
    assertEquals("2024-06-01", of("2024-06-01", "Bob 2026-12-20.sgf"));
    // midnight in another time zone
    assertEquals("2024-06-02", of("2024-06-02", "2024-06-01 Bob.sgf"));
    // these figures could be anything
    assertEquals("2026-12-20", of("2026-12-20", "Bob 240601.sgf"));
    assertEquals("2026-12-20", of("2026-12-20", "Mar-04-25 Bob.sgf"));
    // a folder is named after something else as often as not
    assertEquals("2026-12-20", of("2026-12-20", "2024-06-01/Bob.sgf"));
  }

  @Test
  void halfADateGivesWayToAWholeOne() {
    assertEquals("2025-03-04", of("2025", "Bob 2025-03-04.sgf"));
    assertEquals("2025-03", of("2025-03", "Bob.sgf"));
    assertEquals("about 1840", of("about 1840", "Bob.sgf"));
  }

  @Test
  void theOtherNamesSettleWhichFigureIsTheMonth() {
    assertEquals(
        GameDates.Order.MDY,
        GameDates.order(List.of("03-04-2025.sgf", "03-28-2025.sgf"), TODAY, "SG"));
    assertEquals(
        GameDates.Order.DMY,
        GameDates.order(List.of("03-04-2025.sgf", "28-03-2025.sgf"), TODAY, "US"));
    assertEquals(
        GameDates.Order.YMD, GameDates.order(List.of("25-03-04", "25-03-31"), TODAY, "GB"));
    assertEquals(GameDates.Order.MDY, GameDates.order(List.of("03-04-2025"), TODAY, "US"));
    assertEquals(
        "2025-03-04", GameDates.of("", "03-04-2025.sgf", GameDates.Order.MDY, TODAY, null));
    assertEquals(
        "2025-04-03",
        GameDates.of("", "03-04-2025.sgf", GameDates.Order.YMD, TODAY, null),
        "the day comes first when the year is last");
  }

  @Test
  void sixFiguresBeginWithTheYearUnlessTheOthersSayOtherwise() {
    assertEquals(GameDates.Order.YMD, GameDates.order(List.of("250314"), TODAY, "US"));
    assertEquals(GameDates.Order.DMY, GameDates.order(List.of("140325", "280325"), TODAY, "SG"));
  }

  @Test
  void aDayWithoutAYearIsTheLastOneBeforeTheFileWasWritten() {
    assertEquals(
        "2025-12-30",
        GameDates.of("", "12月30日.sgf", GameDates.Order.YMD, TODAY, LocalDate.of(2026, 1, 2)));
    assertEquals("", of("", "12月30日.sgf"));
  }

  @Test
  void aPlayerCanTypeADayInAnyWay() {
    assertEquals(LocalDate.of(2025, 3, 4), GameDates.typed("4/3/25", GameDates.Order.DMY, TODAY));
    assertEquals(LocalDate.of(2026, 3, 4), GameDates.typed("mar 4", GameDates.Order.DMY, TODAY));
    assertEquals(LocalDate.of(2026, 3, 4), GameDates.typed("2026 3 4", GameDates.Order.DMY, TODAY));
    assertNull(GameDates.typed("soon", GameDates.Order.DMY, TODAY));
  }
}
