package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import featurecat.lizzie.rating.Unrated;
import java.time.LocalDate;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;

class PocketGamesTest {
  private static final ProgressGames.Row DATED =
      new ProgressGames.Row(
          7,
          LocalDate.of(2025, 3, 4),
          -1,
          "\u68cb\u7ae5",
          "me",
          "3d",
          1,
          "W+R",
          "fox:me:7",
          true,
          null);
  private static final ProgressGames.Row BARE =
      new ProgressGames.Row(8, null, 0, "", "", "", 0, "", "a.sgf", false, Unrated.NOT_19);

  @Test
  void thePhoneShowsWhatTheComputerPacked() {
    ProgressGames.Arrival came =
        new ProgressGames.Arrival(1, 2, 3, 4, List.of(BARE), true, List.of("me", "Bo"));
    ProgressGames all =
        new ProgressGames(
            List.of(DATED, BARE),
            List.of(new ProgressGames.Account("me", true)),
            List.of(new ProgressGames.Folder("D:/kifus", "kifus", false)),
            came);
    assertEquals(all, sent(all));
    ProgressGames none = new ProgressGames(List.of(), List.of(), List.of(), null);
    assertEquals(none, sent(none));
    for (ScoutState.Doing doing : ScoutState.Doing.values()) {
      ScoutState state = new ScoutState(true, 2, 3, 9, doing, "Bo");
      assertEquals(state, PocketGames.scout(new JSONArray(PocketGames.pack(state).toString())));
    }
  }

  private static ProgressGames sent(ProgressGames games) {
    return PocketGames.open(new JSONObject(PocketGames.pack(games).toString()));
  }
}
