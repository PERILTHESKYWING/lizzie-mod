package featurecat.lizzie.progress;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import featurecat.lizzie.rating.GameStory;
import featurecat.lizzie.rating.SkillTrack;
import featurecat.lizzie.study.AnswerLog.Answer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class BookkeeperTest {
  /** A Friday. */
  private static final LocalDate FIRST = LocalDate.of(2026, 12, 25);

  @TempDir Path folder;

  static MyGame game(
      int id, LocalDate day, int outcome, double opponent, GameStory story, String result) {
    return new MyGame(
        id,
        day,
        "other" + id % 3,
        opponent,
        opponent,
        10,
        true,
        outcome,
        result,
        3,
        3,
        3,
        0.5,
        Points.of(3, 3, outcome),
        Games.rating(3, opponent, story));
  }

  /** The track of games that all show 3 dan. */
  static SkillTrack flat(List<MyGame> games) {
    List<SkillTrack.Point> points = new ArrayList<>();
    for (MyGame g : games) {
      points.add(
          new SkillTrack.Point(
              g.id(), g.day().toEpochDay(), g.before(), g.after(), g.sd(), g.after(), g.sd(), 3));
    }
    return new SkillTrack(points, 0);
  }

  private Ledger ledger(Book book, List<MyGame> games, List<Answer> answers, LocalDate today) {
    if (!games.isEmpty()) Bookkeeper.enter(book, games, flat(games), today);
    return Bookkeeper.account(book, answers, Set.of(), ZoneOffset.UTC).ledger();
  }

  @Test
  void oldGamesEarnNothingHoweverManyAreLoaded() {
    List<MyGame> games = new ArrayList<>();
    for (int i = 0; i < 900; i++) {
      games.add(game(i, FIRST.minusDays(900 - i), 1, 6, null, "B+0.5"));
    }
    List<Answer> answers = List.of(Games.answer(FIRST.minusDays(3), 0, "puzzle", "a", true, 2000));
    Book book = Book.open(folder, "me", FIRST);
    Ledger ledger = ledger(book, games, answers, FIRST);
    assertEquals(0, ledger.points());
    assertEquals(0, ledger.badges());
    assertEquals(Title.FROG, ledger.title());
    games.add(game(900, FIRST, 1, 6, null, "B+0.5"));
    ledger = ledger(book, games, answers, FIRST);
    assertEquals(1, ledger.on(FIRST).played());
    assertEquals(
        EnumSet.of(Feat.STRONGER, Feat.DRAGON, Feat.HALF_POINT),
        earned(ledger),
        "one game's own achievements and nothing for the years before");
    assertEquals(Points.EVEN + Points.WIN + 3 * 500, ledger.points());
  }

  private static Set<Feat> earned(Ledger ledger) {
    Set<Feat> earned = EnumSet.noneOf(Feat.class);
    for (Ledger.Tally t : ledger.tallies().values()) if (t.earned()) earned.add(t.feat());
    return earned;
  }

  @Test
  void aGameCountsOnceEvenWhenTheLibraryNumbersItAnew() {
    Book book = Book.open(folder, "me", FIRST);
    ledger(book, List.of(game(3, FIRST, 1, 3, null, "B+R")), List.of(), FIRST);
    book.save();
    Book again = Book.open(folder, "me", FIRST.plusDays(40));
    assertEquals(FIRST, again.since);
    Ledger ledger = ledger(again, List.of(game(33, FIRST, 1, 3, null, "B+R")), List.of(), FIRST);
    assertEquals(1, ledger.tally(Feat.PLAYED).have());
    // and stays when it is gone from the library
    ledger =
        ledger(again, List.of(game(5, FIRST.minusDays(9), 1, 3, null, "B+R")), List.of(), FIRST);
    assertEquals(1, ledger.tally(Feat.PLAYED).have());
  }

  private static MyGame record(int id, String result, int moves) {
    int outcome = result.isEmpty() ? 0 : 1;
    return new MyGame(
        id,
        FIRST,
        "Bob",
        3,
        3,
        10,
        true,
        outcome,
        result,
        3,
        3,
        3,
        0.5,
        Points.of(3, 3, outcome),
        Games.rating(3, 3, Games.story(moves, 0.6, 1)));
  }

  @Test
  void aFullerRecordOfAGameTakesItsPlaceInTheBook() {
    Book book = Book.open(folder, "me", FIRST);
    // the game on the board, then the whole one from Fox
    ledger(book, List.of(record(1, "", 120)), List.of(), FIRST);
    Ledger ledger = ledger(book, List.of(record(2, "B+R", 210)), List.of(), FIRST);
    assertEquals(1, ledger.tally(Feat.PLAYED).have());
    assertEquals(1, ledger.on(FIRST).played());
    // a second game of the day against the same player is one more, also when it is the longer one
    ledger = ledger(book, List.of(record(2, "B+R", 210), record(3, "B+R", 260)), List.of(), FIRST);
    assertEquals(2, ledger.tally(Feat.PLAYED).have());
    // and one that ended otherwise is another game
    ledger = ledger(book, List.of(record(4, "B+0.5", 280)), List.of(), FIRST);
    assertEquals(3, ledger.tally(Feat.PLAYED).have());
  }

  @Test
  void anAchievementGoesOnToItsStars() {
    Book book = Book.open(folder, "me", FIRST);
    List<MyGame> games = new ArrayList<>();
    for (int i = 0; i < 100; i++) games.add(game(i, FIRST.plusDays(i / 2), -1, 3, null, "W+R"));
    Bookkeeper.enter(book, games.subList(0, 10), flat(games.subList(0, 10)), FIRST.plusDays(4));
    Bookkeeper.Result first = Bookkeeper.account(book, List.of(), Set.of(), ZoneOffset.UTC);
    assertTrue(
        first
            .news()
            .contains(Ledger.News.of(Feat.PLAYED, 0, Feat.PLAYED.bonus(0), FIRST.plusDays(4))));
    assertEquals(0, first.ledger().tally(Feat.PLAYED).stars());
    Bookkeeper.enter(book, games, flat(games), FIRST.plusDays(49));
    Bookkeeper.Result next = Bookkeeper.account(book, List.of(), Set.of(), ZoneOffset.UTC);
    Ledger.Tally played = next.ledger().tally(Feat.PLAYED);
    assertEquals(100, played.have());
    assertEquals(1, played.stars());
    assertEquals(500, played.need());
    assertEquals(0.2, played.share(), 1e-9);
    assertEquals(FIRST.plusDays(49), played.steps().get(1).day());
    // told once
    assertTrue(Bookkeeper.account(book, List.of(), Set.of(), ZoneOffset.UTC).news().isEmpty());
  }

  @Test
  void everyStepHasItsOwnBonusOnItsOwnDay() {
    for (Feat f : Feat.values()) {
      for (int i = 1; i < Feat.STEPS; i++) {
        assertTrue(f.need(i) > f.need(i - 1), f + " " + i);
        assertTrue(f.bonus(i) > f.bonus(i - 1), f + " " + i);
      }
      assertEquals(0, f.reached(f.need(0) - 1));
      assertEquals(Feat.STEPS, f.reached(f.need(3)));
    }
  }

  @Test
  void theSamePositionEarnsAgainAfterAWeek() {
    Book book = Book.open(folder, "me", FIRST);
    List<Answer> answers = new ArrayList<>();
    for (int i = 0; i < 30; i++) answers.add(Games.answer(FIRST, i, "puzzle", "same", true, 2000));
    answers.add(Games.answer(FIRST, 40, "puzzle", "other", true, 2000));
    answers.add(Games.answer(FIRST, 41, "puzzle", "missed", false, 2000));
    answers.add(Games.answer(FIRST.plusDays(7), 0, "puzzle", "same", true, 2000));
    Ledger ledger = ledger(book, List.of(), answers, FIRST);
    assertEquals(200, ledger.on(FIRST).training());
    assertEquals(32, ledger.on(FIRST).asked());
    assertEquals(31, ledger.on(FIRST).right());
    assertEquals(100, ledger.on(FIRST.plusDays(7)).training());
    assertEquals(3, ledger.tally(Feat.PUZZLES).have());
    assertEquals(
        11,
        ledger.tally(Feat.PUZZLE_ROW).have(),
        "the first 20 only find out how strong the player is");
    // a little earlier in the evening than a week ago
    answers = new ArrayList<>(List.of(Games.answer(FIRST, 600, "grill", "g", true, 0)));
    answers.add(Games.answer(FIRST.plusDays(6), 900, "grill", "g", true, 0));
    answers.add(Games.answer(FIRST.plusDays(7), 0, "grill", "g", true, 0));
    ledger = ledger(Book.open(folder, "other", FIRST), List.of(), answers, FIRST);
    assertEquals(0, ledger.on(FIRST.plusDays(6)).training());
    assertEquals(120, ledger.on(FIRST.plusDays(7)).training());
  }

  @Test
  void everyKindOfTrainingCountsForItself() {
    Book book = Book.open(folder, "me", FIRST);
    List<Answer> answers =
        List.of(
            Games.answer(FIRST, 1, "rush", "a", true, 1800),
            Games.answer(FIRST, 2, "rush-result", "", true, 7),
            Games.answer(FIRST, 3, "read", "b", true, 5),
            Games.answer(FIRST, 4, "read", "c", true, 5),
            Games.answer(FIRST, 5, "count", "d", true, 0),
            Games.answer(FIRST, 6, "weak", "e", true, 0),
            Games.answer(FIRST, 7, "guess", "f", true, 0),
            Games.answer(FIRST, 8, "grill", "g", true, 0),
            Games.answer(FIRST, 9, "back", "g", true, 1),
            Games.answer(FIRST, 10, "ghost", "", false, 0),
            Games.answer(FIRST, 11, "ages", "h", true, 0));
    Ledger ledger = ledger(book, List.of(), answers, FIRST);
    assertEquals(25 + 70 + 70 + 60 + 60 + 30 + 120 + 150 + 300, ledger.on(FIRST).training());
    assertEquals(7, ledger.tally(Feat.RUSH).have());
    assertEquals(5, ledger.tally(Feat.READ).have());
    assertEquals(2, ledger.tally(Feat.READS).have());
    assertEquals(2, ledger.tally(Feat.JUDGE).have());
    assertEquals(0, ledger.tally(Feat.GHOST).have());
    assertEquals(1, ledger.tally(Feat.ALL_ROUND).have());
  }

  @Test
  void aFightIsWorthAGameButTheSameOneOnlyOnce() {
    Book book = Book.open(folder, "me", FIRST);
    List<Answer> answers =
        List.of(
            fight(1, "dragon", "a", false, 300),
            fight(2, "dragon", "a", true, 300),
            fight(3, "dragon", "a", true, 300),
            fight(4, "dragon", "b", false, 5),
            fight(5, "immortal", "c", true, 3000),
            Games.answer(FIRST, 6, "fox", "d", true, 1400),
            Games.answer(FIRST, 7, "fox", "d", true, 1400),
            Games.answer(FIRST, 8, "fox", "e", false, 1400));
    Ledger ledger = ledger(book, List.of(), answers, FIRST);
    assertEquals(200 + 1500 + 300 + 0 + 3500 + 100, ledger.on(FIRST).training());
    assertEquals(3, ledger.on(FIRST).asked(), "a fight is no question");
    assertEquals(2, ledger.on(FIRST).right());

    List<Answer> later = new ArrayList<>(answers);
    later.add(Games.answer(FIRST.plusDays(8), 0, "fox", "d", true, 1400));
    assertEquals(
        100, ledger(book, List.of(), later, FIRST.plusDays(8)).on(FIRST.plusDays(8)).training());
  }

  private static Answer fight(int minute, String boss, String start, boolean won, int seconds) {
    Answer a = Games.answer(FIRST, minute, "boss", start, won, 14);
    return new Answer(a.at(), a.kind(), start, boss, "", won, 14, 0, "", 0, "", 1000L * seconds);
  }

  @Test
  void theClimbStartsFromTheFirstDay() {
    List<MyGame> games = new ArrayList<>();
    for (int i = 0; i < 60; i++) {
      double level = i < 30 ? 3 : 3 + Math.min(2.2, (i - 29) * 0.2);
      LocalDate day = FIRST.plusDays(i - 30);
      games.add(
          new MyGame(
              i,
              day,
              "o",
              3,
              3,
              9,
              true,
              -1,
              "",
              level,
              level,
              level,
              0.5,
              0,
              Games.rating(3, 3, null)));
    }
    Book book = Book.open(folder, "me", FIRST);
    // games with a day that is still to come earn nothing
    assertEquals(0, ledger(book, games, List.of(), FIRST).tally(Feat.CLIMB).have());
    Ledger ledger = ledger(book, games, List.of(), FIRST.plusDays(29));
    assertEquals(2, ledger.tally(Feat.CLIMB).have());
    assertEquals(1, ledger.tally(Feat.CLIMB).stars());
  }

  @Test
  void daysInARowWeeksAndMonths() {
    Book book = Book.open(folder, "me", FIRST);
    List<Answer> answers = new ArrayList<>();
    for (int i = 0; i < 40; i++)
      answers.add(Games.answer(FIRST.plusDays(i), 0, "guess", "p" + i, true, 0));
    Ledger ledger = ledger(book, List.of(), answers, FIRST.plusDays(39));
    assertEquals(40, ledger.tally(Feat.DAYS_ROW).have());
    assertEquals(40, ledger.tally(Feat.DAYS).have());
    assertEquals(5, ledger.tally(Feat.WEEKS).have());
    assertEquals(1, ledger.tally(Feat.MONTHS).have());
    assertEquals(1, ledger.tally(Feat.NEW_YEAR).have());
    assertEquals(40, ledger.active().size());
  }

  private static Set<Feat> marks(int outcome, double opponent, GameStory story, String result) {
    return Bookkeeper.marks(game(0, FIRST, outcome, opponent, story, result));
  }

  @Test
  void beatingStrongerPlayers() {
    assertEquals(Set.of(Feat.STRONGER), marks(1, 4.2, null, "B+R"));
    assertEquals(Set.of(Feat.STRONGER, Feat.DRAGON), marks(1, 6, null, "B+R"));
    assertTrue(marks(-1, 6, null, "W+R").isEmpty());
  }

  @Test
  void theStoryOfAGame() {
    double[] w = new double[151];
    double[] l = new double[150];
    java.util.Arrays.fill(w, 0.6);
    w[80] = 0.06;
    java.util.Arrays.fill(l, 1);
    l[80] = 12;
    assertTrue(marks(1, 3, GameStory.of(w, l), "B+R").contains(Feat.COMEBACK));
    GameStory clean = Games.story(150, 0.7, 1);
    assertEquals(Set.of(Feat.CLEAN, Feat.WIRE), marks(1, 3, clean, "B+R"));
    assertTrue(marks(-1, 3, clean, "W+R").isEmpty());
    assertFalse(marks(1, 3, Games.story(150, 0.4, 1), "B+R").contains(Feat.WIRE));
    assertEquals(
        Set.of(Feat.ENDGAME, Feat.MARATHON, Feat.COUNTED),
        marks(-1, 3, Games.story(290, 0.4, 1), "W+3.5"));
  }

  @Test
  void resultsAreRead() {
    for (String half : List.of("B+0.5", "W+0.50", "b+.5", "W+0.25", "黑胜半目", "白胜1/4子")) {
      assertTrue(Bookkeeper.half(half), half);
      assertTrue(Bookkeeper.counted(half), half);
    }
    for (String no : List.of("B+10.5", "B+R", "B+T", "", "黑胜2又1/4子", "白胜3目半"))
      assertFalse(Bookkeeper.half(no), no);
    assertTrue(Bookkeeper.counted("W+12.5"));
    for (String no : List.of("B+R", "B+T", "W+Resign", "", "?")) {
      assertFalse(Bookkeeper.counted(no), no);
    }
    assertTrue(Bookkeeper.drawn("Jigo"));
    assertFalse(Bookkeeper.drawn("B+R"));
  }

  @Test
  void trainingBeforeSayingWhoOneIsMovesAlong() {
    Book nobody = Book.mine(folder, FIRST);
    List<Answer> answers = new ArrayList<>();
    for (int i = 0; i < 10; i++) answers.add(Games.answer(FIRST, i, "puzzle", "p" + i, true, 2000));
    Bookkeeper.account(nobody, answers, Set.of(), ZoneOffset.UTC);
    nobody.save();
    Book me = Book.open(folder, "me", FIRST.plusDays(5));
    assertEquals(FIRST, me.since);
    assertFalse(me.steps.get(Feat.PUZZLES).isEmpty());
    me.save();
    assertEquals("me", Book.mine(folder, FIRST.plusDays(6)).player);
    // the next one starts on their own first day
    assertEquals(FIRST.plusDays(8), Book.open(folder, "you", FIRST.plusDays(8)).since);
  }

  @Test
  void aBrokenBookIsPutAsideNotWrittenOver() throws Exception {
    Book book = Book.open(folder, "me", FIRST);
    book.save();
    Path file;
    try (var all = Files.list(folder.resolve(Book.FOLDER))) {
      file = all.findFirst().orElseThrow();
    }
    Files.writeString(file, "{\"since\":\"2026-12-25\",\"games\":[{\"key\"");
    Book.open(folder, "me", FIRST.plusDays(1)).save();
    assertTrue(
        Files.readString(file.resolveSibling(file.getFileName() + ".broken")).endsWith("\"key\""));
  }

  @Test
  void aBookThatCannotBeReadJustNowIsLeftAlone() throws Exception {
    // as when a virus scanner holds the file on Windows; reading this one is an error of the disk
    Path locked = Path.of("/proc/self/mem");
    assumeTrue(Files.exists(locked));
    Book book = Book.open(folder, "me", FIRST);
    book.save();
    Files.delete(book.file());
    Files.createSymbolicLink(book.file(), locked);
    Book held = Book.open(folder, "me", FIRST);
    ledger(held, List.of(), List.of(), FIRST);
    held.save();
    assertTrue(Files.isSymbolicLink(book.file()), "it was not written over with an empty one");
  }

  @Test
  void aGameThatDoesNotCountAfterAllTakesWhatItEarnedWithIt() {
    MyGame first = game(1, FIRST, 1, 3, null, "B+R");
    MyGame wrong = game(2, FIRST.plusDays(1), 1, 6, null, "B+0.5");
    Book book = Book.open(folder, "me", FIRST);
    Ledger before = ledger(book, List.of(first), List.of(), FIRST);
    Ledger both = ledger(book, List.of(first, wrong), List.of(), FIRST.plusDays(1));
    assertTrue(earned(both).contains(Feat.DRAGON));
    Bookkeeper.leave(book, wrong);
    Ledger after = ledger(book, List.of(first), List.of(), FIRST.plusDays(1));
    assertEquals(before.points(), after.points());
    assertEquals(earned(before), earned(after));
    Bookkeeper.leave(book, wrong);
    assertEquals(after.points(), ledger(book, List.of(first), List.of(), FIRST).points());
  }

  @Test
  void whatWasReachedWithoutAGameOutlivesIt() {
    MyGame dragon = game(1, FIRST, 1, 6, null, "B+R");
    MyGame another = game(2, FIRST, 1, 6, null, "B+R");
    Book book = Book.open(folder, "me", FIRST);
    ledger(book, List.of(dragon, another), List.of(), FIRST);
    Bookkeeper.leave(book, another);
    Ledger one = ledger(book, List.of(dragon), List.of(), FIRST);
    assertEquals(EnumSet.of(Feat.STRONGER, Feat.DRAGON), earned(one));
  }
}
