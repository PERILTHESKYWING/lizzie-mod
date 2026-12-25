package featurecat.lizzie.progress;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.rating.PlayerDirectory;
import featurecat.lizzie.rating.PlayerRatings;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ProgressTest {
  private static final LocalDate TODAY = LocalDate.of(2026, 12, 23);

  @TempDir Path folder;

  /** A club of 14 players; "Lin" climbs from 2 to 5 dan over the year. */
  private static List<PlayerRatings.Game> club() {
    Random random = new Random(11);
    List<PlayerRatings.Game> games = new ArrayList<>();
    for (int i = 0; i < 160; i++) {
      LocalDate day = TODAY.minusDays(330 - 2L * i);
      double lin = 2 + 3.0 * i / 159;
      int other = i % 13;
      double theirs = 2 + 0.3 * other;
      boolean black = i % 2 == 0;
      double mine = Games.noisy(random, lin);
      double his = Games.noisy(random, theirs);
      boolean won = random.nextDouble() < 1 / (1 + Math.exp(-0.75 * (lin - theirs)));
      games.add(
          Games.game(
              i,
              day,
              black ? "Lin 3d" : "Club " + other,
              black ? "Club " + other : "Lin (4d)",
              black ? mine : his,
              black ? his : mine,
              won == black ? "B+R" : "W+R"));
      if (i % 3 == 0) {
        games.add(
            Games.game(
                1000 + i,
                day,
                "Club " + (i % 13),
                "Club " + ((i + 5) % 13),
                Games.noisy(random, 2 + 0.3 * (i % 13)),
                Games.noisy(random, 2 + 0.3 * ((i + 5) % 13)),
                "B+R"));
      }
    }
    return games;
  }

  @Test
  void thePlayerStrengthWindowShowsTheSameLevels() {
    PlayerDirectory names = PlayerDirectory.of(List.of(), List.of());
    Progress p = new Progress.Library(club(), names).of("lin", TODAY, folder);
    PlayerRatings.Player lin = PlayerRatings.of(club(), names).players().get(0);
    assertEquals("lin", lin.id());
    assertEquals(p.level(), lin.strength(), 1e-12);
    assertEquals(p.sd(), lin.margin(), 1e-12);
    for (int i = 0; i < p.games().size(); i++) {
      assertEquals(p.games().get(i).id(), lin.games().get(i).game().id());
      assertEquals(p.games().get(i).shown(), lin.games().get(i).shown(), 1e-12);
    }
    PlayerRatings.Performance last = lin.games().get(lin.games().size() - 1);
    assertEquals(lin.strength(), last.level(), 1e-12);
  }

  @Test
  void putsEverythingTogether() {
    Progress.Library library =
        new Progress.Library(club(), PlayerDirectory.of(List.of(), List.of()));
    Progress.Candidate first = library.players().get(0);
    assertEquals("lin", first.id());
    assertEquals(160, first.games());
    Progress p = library.of("lin", TODAY, folder);
    assertEquals(160, p.games().size());
    assertTrue(p.level() > 3.8 && p.level() < 6, "level " + p.level());
    assertTrue(p.track().sd() < 0.9);
    // ten or so games before the last day: weeks were played, the table is full
    assertEquals(LeagueWeek.TABLE, p.table(p.week()).size());
    assertTrue(p.weeks().size() >= 2);
    assertTrue(p.stamps().containsKey(Seal.GAMES_100));
    assertTrue(p.stamps().containsKey(Seal.DAN_3));
    assertEquals(p.stamps().size(), p.fresh().size());
    assertEquals(0, library.of("lin", TODAY, folder).fresh().size());
    // the wall is in order and holds the player once
    assertEquals(1, p.wall().stream().filter(Progress.Plate::me).count());
    for (int i = 1; i < p.wall().size(); i++) {
      assertTrue(p.wall().get(i - 1).level() >= p.wall().get(i).level());
    }
    assertNull(library.of("nobody", TODAY, folder));
  }

  @Test
  void aMonthInWords() {
    Progress p =
        new Progress.Library(club(), PlayerDirectory.of(List.of(), List.of()))
            .of("lin", TODAY, folder);
    YearMonth month = p.months().get(0);
    Month m = p.month(month);
    assertEquals(m.games().size(), m.won() + m.lost());
    assertTrue(m.days() == m.games().size());
    assertTrue(Double.isFinite(m.change()));
    for (MyGame g : m.games()) assertTrue(g.shown() <= m.best().shown());
    // one month of a player who gains a quarter of a rank a month is not proof of anything
    assertTrue(m.changeSd() > 0.1);
  }

  @Test
  void averagesKnowHowManyGamesTheyStandOn() {
    Progress p =
        new Progress.Library(club(), PlayerDirectory.of(List.of(), List.of()))
            .of("lin", TODAY, folder);
    List<Averages.Bar> colour = Averages.of(Averages.Split.COLOUR, p.games());
    assertEquals(160, colour.get(0).games() + colour.get(1).games());
    assertTrue(colour.get(0).enough());
    assertTrue(colour.get(0).error() > 0.1 && colour.get(0).error() < 0.5);
    // no game here kept its moves
    assertEquals(0, Averages.of(Averages.Split.STAGE, p.games()).get(0).games());
    assertTrue(Averages.since(p.games(), TODAY.minusDays(30)).size() < 16);
  }

  @Test
  void inASmallLibraryThePeopleMetLastHangOnTheWall() {
    List<PlayerRatings.Game> games = new ArrayList<>();
    for (int i = 0; i < 60; i++) {
      games.add(Games.game(i, TODAY.minusDays(60 - i), "me", "p" + i, 3, 3, "B+R"));
    }
    Progress p =
        new Progress.Library(games, PlayerDirectory.of(List.of(), List.of()))
            .of("me", TODAY, folder);
    assertEquals(Progress.PLATES, p.wall().size());
    assertEquals(1, p.wall().stream().filter(Progress.Plate::me).count());
    assertTrue(p.wall().stream().anyMatch(w -> w.name().equals("p59")));
    assertTrue(p.wall().stream().noneMatch(w -> w.name().equals("p3")));
  }

  /** Half of the games are won, all by players of the same rank: none of them is the stronger. */
  @Test
  void anOpponentIsNotStrongerForHavingWon() {
    List<PlayerRatings.Game> games = new ArrayList<>();
    for (int i = 0; i < 80; i++) {
      boolean won = i % 2 == 0;
      games.add(
          Games.ranked(
              i,
              TODAY.minusDays(80 - i),
              "p" + i,
              "3d",
              won ? "B+R" : "W+R",
              Games.story(200, won ? 0.95 : 0.05, 1)));
    }
    Progress p =
        new Progress.Library(games, PlayerDirectory.of(List.of(), List.of()))
            .of("me", TODAY, folder);
    List<Averages.Bar> whom = Averages.of(Averages.Split.OPPONENT, p.games());
    assertEquals(80, whom.get(1).games(), "all of them count as equal");
    assertEquals(40, p.peers().get(Averages.Group.HELD).games(), "winners and losers are peers");
  }

  /** Without any rank a kyu player's grades look like 2 dan: that is not worth a dan's seal. */
  @Test
  void noDanSealOnGradesAloneWhenAKyuPlayerCouldHaveThem() {
    List<PlayerRatings.Game> silent = new ArrayList<>();
    List<PlayerRatings.Game> ranked = new ArrayList<>();
    for (int i = 0; i < 60; i++) {
      LocalDate day = TODAY.minusDays(60 - i);
      String result = i % 2 == 0 ? "B+R" : "W+R";
      silent.add(Games.game(i, day, "me", "p" + i, 2.9, 2.9, result));
      ranked.add(Games.ranked(i, day, "p" + i, "3d", result, null));
    }
    PlayerDirectory nobody = PlayerDirectory.of(List.of(), List.of());
    Progress p = new Progress.Library(silent, nobody).of("me", TODAY, folder.resolve("a"));
    assertFalse(p.ranked());
    assertTrue(p.level() > 2 && p.sd() > 1.5, p.level() + " " + p.sd());
    assertFalse(p.stamps().containsKey(Seal.DAN_1));
    Progress q = new Progress.Library(ranked, nobody).of("me", TODAY, folder.resolve("b"));
    assertTrue(q.ranked());
    assertTrue(q.stamps().containsKey(Seal.DAN_1), "sure to about " + q.sd());
  }
}
