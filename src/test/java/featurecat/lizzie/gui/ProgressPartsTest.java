package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.progress.MyGame;
import featurecat.lizzie.progress.Progress;
import featurecat.lizzie.rating.KifuGame;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.ResourceBundle;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** The small parts of the progress window: its words, its board, its memory, its search. */
class ProgressPartsTest {
  private static ProgressTexts texts(String tag) {
    return new ProgressTexts(
        ResourceBundle.getBundle("l10n.DisplayStrings", Locale.forLanguageTag(tag)));
  }

  @Test
  void levelsAndGradesReadAsPlayersSayThem() {
    ProgressTexts en = texts("en-US");
    assertEquals("3.8 dan", en.level(3.8));
    assertEquals("1.2 kyu", en.level(0.8));
    assertEquals("10.6 pro", en.level(10.6));
    assertEquals("3 dan", en.grade(ProgressTexts.gradeOf(3.8)));
    assertEquals("1 kyu", en.grade(ProgressTexts.gradeOf(0.8)));
    assertEquals("5 kyu", en.grade(ProgressTexts.gradeOf(-3.4)));
    assertEquals("Professional", en.grade(ProgressTexts.gradeOf(10.6)));
    assertEquals("4.0 段", texts("zh-CN").level(4));
    assertEquals("4.0단", texts("ko").level(4));
  }

  @Test
  void theNextGradeIsNamedFromBothSidesOfTheFirstDan() {
    ProgressTexts en = texts("en-US");
    assertEquals("2 kyu", en.grade(ProgressTexts.gradeOf(-0.5)));
    assertEquals("1 kyu", en.grade(ProgressTexts.gradeOf(0.5)));
    assertEquals("1 dan", en.grade(ProgressTexts.gradeOf(1 + 1e-6)));
    assertEquals("5 dan", en.grade(ProgressTexts.gradeOf(5 + 1e-6)));
  }

  @Test
  void aRangeSaysWhatBothSidesShareOnce() {
    ProgressTexts en = texts("en-US");
    assertEquals("5.7 \u2013 4.6 kyu", en.range(-3.7, -2.6));
    assertEquals("1.2 kyu \u2013 1.4 dan", en.range(0.8, 1.4));
    assertEquals("3.8 dan", en.range(3.8, 3.8));
  }

  @Test
  void aThaiWordIsNotBrokenBetweenAVowelAndItsLetter() {
    String word = "\u0E27\u0E31\u0E19\u0E40\u0E25\u0E48\u0E32";
    for (int room = 3; room < 7; room++) {
      for (String line : ProgressStyle.wrap(word, String::length, room)) {
        assertFalse(line.endsWith("\u0E40"), line);
      }
    }
  }

  @Test
  void quartersOfAStoneAreToldAsPoints() {
    ProgressTexts en = texts("en-US");
    assertEquals("Won by 0.5", ProgressLevelPage.verdict(en, result(1, "B+0.25")));
    assertEquals("Lost by 7.5", ProgressLevelPage.verdict(en, result(-1, "W+3.75")));
    assertEquals("Won by 3.5", ProgressLevelPage.verdict(en, result(1, "B+3.5")));
    assertEquals("Won by 12", ProgressLevelPage.verdict(en, result(1, "B+12")));
  }

  private static MyGame result(int outcome, String result) {
    return new MyGame(1, null, "Lee", 1, 1, 1, true, outcome, result, 1, 1, 1, 1, 0, null);
  }

  @Test
  void aLevelOnlyMovedWhenItIsMoreThanTheDoubt() {
    featurecat.lizzie.rating.SkillTrack sure = track(0.4);
    assertEquals(1.2, ProgressLevelPage.moved(3, 4.2, sure), 1e-9);
    assertEquals(-1.2, ProgressLevelPage.moved(4.2, 3, sure), 1e-9);
    assertEquals(0, ProgressLevelPage.moved(3, 3.3, sure));
    assertEquals(0, ProgressLevelPage.moved(3, 3.05, track(0.01)), "too little to be written");
  }

  private static featurecat.lizzie.rating.SkillTrack track(double sd) {
    return new featurecat.lizzie.rating.SkillTrack(
        List.of(new featurecat.lizzie.rating.SkillTrack.Point(1, 1, 3, 3, sd, 3, sd, 3)), 0);
  }

  @Test
  void theRaceNamesTheDayItIsMeasuredTo() {
    LocalDate friday = LocalDate.of(2026, 12, 25);
    assertEquals("Friday", texts("en-US").dayName(friday));
    assertEquals("星期五", texts("zh-CN").dayName(friday));
    assertEquals(
        "As of Friday, 460 points ahead of your best week.",
        texts("en-US").format("race.best.ahead", "460", texts("en-US").dayName(friday)));
  }

  @Test
  void aFewLettersStandAmongTheCharactersOfAName() {
    assertTrue(ProgressPlates.upright("大庄SYQ"));
    assertTrue(ProgressPlates.upright("刘子文123"));
    assertFalse(ProgressPlates.upright("Qingyun11"));
    assertFalse(ProgressPlates.upright("GoMaster棋"), "too long to stand");
  }

  @Test
  void pointsLostHangBelowZeroButAreWrittenWithoutASign() {
    assertEquals("0.54", ProgressGraphsPage.two(-0.54));
    assertEquals("0.00", ProgressGraphsPage.two(-0.0));
  }

  @Test
  void thePlateToPassIsOneThatShowsAStrongerLevel() {
    Progress.Plate strong = new Progress.Plate("a", "a", -1.2, 1, false, 0, 1, null);
    Progress.Plate equal = new Progress.Plate("b", "b", -2.49, 1, false, 0, 1, null);
    Progress.Plate me = new Progress.Plate("me", "me", -2.51, 9, true, 0, 0, null);
    assertEquals(strong, ProgressWallPage.next(List.of(strong, equal, me)));
    assertNull(ProgressWallPage.next(List.of(equal, me)), "both read 4.5 kyu");
    assertNull(ProgressWallPage.next(List.of(me, strong)));
  }

  @Test
  void placesHaveTheirEnglishEndings() {
    ProgressTexts en = texts("en-US");
    assertEquals(
        List.of("1st", "2nd", "3rd", "4th", "11th", "12th", "13th", "21st"),
        List.of(1, 2, 3, 4, 11, 12, 13, 21).stream().map(en::place).toList());
    assertEquals("第 1", texts("zh-CN").place(1));
  }

  @Test
  void theSmallBoardTakesCapturedStonesOff() {
    ProgressBoard board =
        new ProgressBoard(
            KifuGame.parse("(;SZ[9];B[ba];W[aa];B[ab];W[ee];B[ff];W[aa])")); // the corner is taken
    assertEquals(2, board.stone(2, "A9"));
    assertEquals(0, board.stone(3, "A9"), "captured");
    assertEquals(1, board.stone(3, "B9"));
    assertEquals(0, board.stone(6, "A9"), "a stone without a breath does not stand");
    assertEquals(6, board.moves());
  }

  @Test
  void whatWasSeenIsKeptForThePlayerWhoSawIt(@TempDir Path dir) {
    ProgressSeen seen = ProgressSeen.open(dir.resolve("progress"));
    assertEquals("", seen.player());
    seen.player("me");
    seen.put("level", 3.5);
    seen.put("feats", "WINS=2");
    ProgressSeen again = ProgressSeen.open(dir.resolve("progress"));
    assertEquals("me", again.player());
    assertEquals(3.5, again.number("level", 0));
    assertEquals("WINS=2", again.text("feats"));
    again.player("other");
    assertEquals(0, ProgressSeen.open(dir.resolve("progress")).number("level", 0));
  }

  @Test
  void theSearchPutsBeginningsFirstAndOffersFoxForNamesItDoesNotHave() {
    List<ProgressFeed.Name> names =
        List.of(
            new ProgressFeed.Name("a", "Good Sente", 9),
            new ProgressFeed.Name("b", "Sente", 5),
            new ProgressFeed.Name("c", "Lee", 3));
    List<ProgressStart.Line> lines = ProgressStart.lines(names, "sen");
    assertEquals(3, lines.size());
    assertEquals("Sente", lines.get(0).name().name());
    assertEquals("Good Sente", lines.get(1).name().name());
    assertEquals("sen", lines.get(2).fox());
    assertEquals(2, ProgressStart.lines(names, " SENTE ").size(), "the name is there as written");
    assertEquals(3, ProgressStart.lines(names, "").size());
  }

  @Test
  void aChineseNameDoesNotTakeTheLineOutOfItsTypeface() {
    assertEquals(
        List.of("Best win: ", "一路向北", ", 4.9 dan"), ProgressStyle.parts("Best win: 一路向北, 4.9 dan"));
    assertEquals(List.of("17 ", "局，", "11 ", "胜"), ProgressStyle.parts("17 局，11 胜"));
    assertEquals(List.of(""), ProgressStyle.parts(""));
  }

  @Test
  void linesBreakWhereTheLanguageAllowsItAndNeverRunOver() {
    assertEquals(
        List.of("one two", "three"), ProgressStyle.wrap("one two three", String::length, 8));
    for (String text :
        List.of("你在官子比同水平棋手损失更多。", "คุณเสียแต้มในช่วงปลายเกมมากกว่า", "aaaaaaaaaaaaaaaaaaaaaaaa")) {
      List<String> lines = ProgressStyle.wrap(text, String::length, 10);
      assertTrue(lines.stream().allMatch(l -> l.length() <= 10), lines.toString());
      assertEquals(text, String.join("", lines));
    }
    assertTrue(
        ProgressStyle.wrap("一二三四五六七八九，十", String::length, 9).stream()
            .noneMatch(l -> l.startsWith("，")));
  }
}
