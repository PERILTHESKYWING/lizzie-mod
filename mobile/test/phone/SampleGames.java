package featurecat.lizzie.gui;

import featurecat.lizzie.rating.Unrated;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

/** Writes what a computer answers about the page of games: with many games, and just after some came in; see open.mjs. */
public final class SampleGames {
  private SampleGames() {}

  private static ProgressGames.Row row(
      int id, LocalDate day, int side, String black, String white, Unrated why) {
    return new ProgressGames.Row(
        id,
        day,
        side,
        black,
        white,
        side == 0 || id % 2 == 0 ? "" : "3d",
        side == 0 ? 0 : id % 3 == 0 ? -1 : 1,
        id % 4 == 0 ? "" : "B+Resign",
        id % 2 == 0 ? "fox:a long name:" + id : "2025/03/A kifu with a rather long name " + id + ".sgf",
        why == null && id % 5 != 0,
        why);
  }

  private static JSONObject answer(ProgressGames games, ScoutState opponents) {
    return new JSONObject()
        .put("busy", false)
        .put("words", "")
        .put("adding", false)
        .put("opponents", PocketGames.pack(opponents))
        .put("games", PocketGames.pack(games))
        .put("mark", Integer.toHexString(games.hashCode()));
  }

  public static void main(String[] args) {
    LocalDate today = LocalDate.now();
    List<ProgressGames.Row> rows = new ArrayList<>();
    for (int i = 119; i >= 0; i--) {
      LocalDate day = i < 6 ? null : today.minusDays(2 * (119 - i));
      String other = i % 9 == 0 ? "棋童小七" : "A long name of a club " + i % 7;
      Unrated why = i % 17 == 0 ? Unrated.values()[i % Unrated.values().length] : null;
      rows.add(row(i, day, i % 2 == 0 ? 1 : -1, i % 2 == 0 ? "Lin" : other, i % 2 == 0 ? other : "Lin", why));
    }
    List<ProgressGames.Account> accounts =
        List.of(new ProgressGames.Account("lin", false), new ProgressGames.Account("A second name on Fox", true));
    List<ProgressGames.Folder> folders =
        List.of(
            new ProgressGames.Folder("D:/Go/Kifus of the club", "Kifus of the club", true),
            new ProgressGames.Folder("E:/stick", "stick", false));
    List<ProgressGames.Row> came =
        List.of(
            row(121, today, 0, "", "", null),
            row(123, null, -1, "", "Lin", Unrated.SHORT),
            row(124, today.minusDays(3), 0, "A long name of a club", "Another long name", null),
            row(125, null, 0, "棋童小七", "Bo", Unrated.NOT_19));
    JSONArray answers =
        new JSONArray()
            .put(
                answer(
                    new ProgressGames(rows, accounts, folders, null),
                    new ScoutState(true, 1, 23, 140, ScoutState.Doing.GRADING, "")))
            .put(
                answer(
                    new ProgressGames(
                        rows,
                        List.of(),
                        List.of(),
                        new ProgressGames.Arrival(
                            4, 2, 1, 0, came, true, List.of("A long name of a club", "Bo", "棋童小七"))),
                    new ScoutState(false, 0, 0, 0, ScoutState.Doing.OFF, "")));
    System.out.println(answers);
  }
}
