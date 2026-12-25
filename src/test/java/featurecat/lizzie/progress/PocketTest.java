package featurecat.lizzie.progress;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.rating.PlayerDirectory;
import featurecat.lizzie.rating.PlayerRatings;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PocketTest {
  private static final LocalDate TODAY = LocalDate.of(2026, 12, 25);

  @TempDir Path computer;
  @TempDir Path phone;

  private static List<PlayerRatings.Game> games() {
    Random random = new Random(5);
    List<PlayerRatings.Game> games = new ArrayList<>();
    for (int i = 0; i < 60; i++) {
      games.add(
          new PlayerRatings.Game(
              i,
              TODAY.minusDays(90 - i * 3 / 2).toString(),
              "Lin",
              "Club " + i % 7,
              "3d",
              "",
              i % 3 == 0 ? "W+R" : "B+2.5",
              false,
              Games.rating(
                  Games.noisy(random, 3), Games.noisy(random, 3), Games.story(200, 0.6, 1.2))));
    }
    return games;
  }

  private Progress atHome(Training.Log training) {
    return new Progress.Library(games(), PlayerDirectory.of(List.of(), List.of()))
        .of("lin", TODAY, computer, training, true);
  }

  /** Through the text the line carries. */
  private JSONObject sent(Progress p) {
    return new JSONObject(Pocket.pack(p, computer).toString());
  }

  @Test
  void thePhoneShowsWhatTheComputerShows() {
    Games.since(computer, "lin", TODAY.minusDays(20));
    Training.Log training = Games.puzzles(TODAY.minusDays(9), 9, 30);
    Progress there = atHome(training);
    Progress here = Pocket.receive(sent(there), phone, TODAY).progress(training, TODAY);
    assertEquals(there.name(), here.name());
    assertEquals(there.level(), here.level(), 1e-4);
    assertEquals(there.sd(), here.sd(), 1e-4);
    assertEquals(there.ledger(), here.ledger());
    assertEquals(there.streak(), here.streak());
    assertEquals(there.trained(), here.trained());
    assertEquals(there.ranked(), here.ranked());
    assertEquals(there.peers().keySet(), here.peers().keySet());
    assertEquals(there.games().size(), here.games().size());
    for (int i = 0; i < there.games().size(); i++) {
      MyGame a = there.games().get(i);
      MyGame b = here.games().get(i);
      assertEquals(a.day(), b.day());
      assertEquals(a.opponent(), b.opponent());
      assertEquals(a.outcome(), b.outcome());
      assertEquals(a.points(), b.points());
      assertEquals(a.shown(), b.shown(), 1e-4);
      assertEquals(a.rating(), b.rating());
    }
    assertEquals(
        there.wall().stream().map(p -> p.id() + p.then()).toList(),
        here.wall().stream().map(p -> p.id() + p.then()).toList());
    assertTrue(here.fresh().isEmpty(), "the computer has told of all of that");
  }

  @Test
  void aPlayersPageHasTheSameToSay() {
    Progress.Library library =
        new Progress.Library(games(), PlayerDirectory.of(List.of(), List.of()));
    PlayerRatings.Player there = library.table().players().get(0);
    JSONObject packed =
        new JSONObject(PocketPlayer.pack(there, library.tracks().get(there.id())).toString());
    PlayerRatings.Player here = PocketPlayer.player(packed);
    assertEquals(there.name(), here.name());
    assertEquals(there.names(), here.names());
    assertEquals(there.strength(), here.strength(), 1e-4);
    assertEquals(there.margin(), here.margin(), 1e-4);
    assertEquals(there.earlier(), here.earlier(), 1e-4);
    assertEquals(there.declared(), here.declared());
    assertEquals(there.wins(), here.wins());
    assertEquals(there.losses(), here.losses());
    assertEquals(there.games().size(), here.games().size());
    for (int i = 0; i < there.games().size(); i++) {
      PlayerRatings.Performance a = there.games().get(i);
      PlayerRatings.Performance b = here.games().get(i);
      assertEquals(a.game().id(), b.game().id());
      assertEquals(a.game().date(), b.game().date());
      assertEquals(a.opponent(), b.opponent());
      assertEquals(a.outcome(), b.outcome());
      assertEquals(a.side(), b.side());
      assertEquals(a.shown(), b.shown(), 1e-4);
      assertEquals(a.aiLike(), b.aiLike());
    }
    assertEquals(
        library.tracks().get(there.id()).level(), PocketPlayer.track(packed).level(), 1e-4);
  }

  @Test
  void trainingOnThePhoneCountsBeforeTheComputerHearsOfIt() {
    Games.since(computer, "lin", TODAY.minusDays(3));
    JSONObject packed = sent(atHome(Training.Log.NONE));
    Pocket pocket = Pocket.receive(packed, phone, TODAY);
    Progress before = pocket.progress(Training.Log.NONE, TODAY);
    Training.Log training = Games.puzzles(TODAY, 1, 30);
    Progress after = pocket.progress(training, TODAY);
    assertTrue(after.ledger().points() > before.ledger().points());
    assertTrue(after.ledger().tally(Feat.PUZZLES).earned());
    assertFalse(after.fresh().isEmpty());
    assertTrue(after.streak().today());
    // told once, also after the app was opened again
    assertTrue(Pocket.open(packed, phone).progress(training, TODAY).fresh().isEmpty());
    // the computer heard of it now and comes to the same
    assertEquals(after.ledger(), atHome(training).ledger());
  }

  @Test
  void aStepReachedOnThePhoneStaysWhenAnOlderBookArrives() {
    Games.since(computer, "lin", TODAY.minusDays(3));
    JSONObject packed = sent(atHome(Training.Log.NONE));
    Training.Log training = Games.puzzles(TODAY, 1, 30);
    Pocket.receive(packed, phone, TODAY).progress(training, TODAY);
    Progress again = Pocket.receive(packed, phone, TODAY).progress(training, TODAY);
    assertTrue(again.fresh().isEmpty());
    assertTrue(again.ledger().tally(Feat.PUZZLES).earned());
  }

  @Test
  void theBookOfTheFirstDayComesAlong() {
    Games.since(computer, "lin", TODAY.minusDays(40));
    Pocket pocket = Pocket.receive(sent(atHome(Training.Log.NONE)), phone, TODAY);
    Ledger ledger = pocket.progress(Training.Log.NONE, TODAY).ledger();
    assertEquals(TODAY.minusDays(40), ledger.since());
    assertTrue(ledger.points() > 0);
    // and is the one training goes to
    Training.Log training =
        new Training.Log(Games.puzzles(TODAY, 1, 30).answers(), ZoneOffset.UTC);
    assertFalse(Earned.by(phone, training, TODAY).isEmpty());
  }
}
