package featurecat.lizzie.gui;

import featurecat.lizzie.rating.Unrated;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * What the page of games shows, packed on the computer and unpacked on the player's phone, see
 * {@link featurecat.lizzie.progress.Pocket}.
 */
final class PocketGames {
  private PocketGames() {}

  static JSONObject pack(ProgressGames games) {
    JSONArray accounts = new JSONArray();
    for (ProgressGames.Account a : games.accounts()) {
      accounts.put(new JSONArray().put(a.name()).put(a.added()));
    }
    JSONArray folders = new JSONArray();
    for (ProgressGames.Folder f : games.folders()) {
      folders.put(new JSONArray().put(f.path()).put(f.name()).put(f.there()));
    }
    JSONObject packed =
        new JSONObject()
            .put("rows", rows(games.rows()))
            .put("accounts", accounts)
            .put("folders", folders);
    ProgressGames.Arrival a = games.arrival();
    if (a == null) return packed;
    return packed.put(
        "arrival",
        new JSONObject()
            .put("added", a.added())
            .put("there", a.there())
            .put("failed", a.failed())
            .put("older", a.older())
            .put("games", rows(a.games()))
            .put("undo", a.undo())
            .put("names", new JSONArray(a.names())));
  }

  private static JSONArray rows(List<ProgressGames.Row> rows) {
    JSONArray all = new JSONArray();
    for (ProgressGames.Row r : rows) {
      all.put(
          new JSONArray()
              .put(r.id())
              .put(r.day() == null ? "" : r.day().toString())
              .put(r.side())
              .put(r.black())
              .put(r.white())
              .put(r.rank())
              .put(r.outcome())
              .put(r.result())
              .put(r.source())
              .put(r.graded())
              .put(r.why() == null ? "" : r.why().name()));
    }
    return all;
  }

  static ProgressGames open(JSONObject o) {
    List<ProgressGames.Account> accounts = new ArrayList<>();
    for (JSONArray a : lists(o.getJSONArray("accounts"))) {
      accounts.add(new ProgressGames.Account(a.getString(0), a.getBoolean(1)));
    }
    List<ProgressGames.Folder> folders = new ArrayList<>();
    for (JSONArray f : lists(o.getJSONArray("folders"))) {
      folders.add(new ProgressGames.Folder(f.getString(0), f.getString(1), f.getBoolean(2)));
    }
    JSONObject a = o.optJSONObject("arrival");
    ProgressGames.Arrival arrival = null;
    if (a != null) {
      List<String> names = new ArrayList<>();
      for (int i = 0; i < a.getJSONArray("names").length(); i++) {
        names.add(a.getJSONArray("names").getString(i));
      }
      arrival =
          new ProgressGames.Arrival(
              a.getInt("added"),
              a.getInt("there"),
              a.getInt("failed"),
              a.getInt("older"),
              games(a.getJSONArray("games")),
              a.getBoolean("undo"),
              names);
    }
    return new ProgressGames(games(o.getJSONArray("rows")), accounts, folders, arrival);
  }

  private static List<ProgressGames.Row> games(JSONArray packed) {
    List<ProgressGames.Row> rows = new ArrayList<>();
    for (JSONArray r : lists(packed)) {
      String day = r.getString(1);
      String why = r.getString(10);
      rows.add(
          new ProgressGames.Row(
              r.getInt(0),
              day.isEmpty() ? null : LocalDate.parse(day),
              r.getInt(2),
              r.getString(3),
              r.getString(4),
              r.getString(5),
              r.getInt(6),
              r.getString(7),
              r.getString(8),
              r.getBoolean(9),
              why.isEmpty() ? null : Unrated.valueOf(why)));
    }
    return rows;
  }

  private static List<JSONArray> lists(JSONArray of) {
    List<JSONArray> all = new ArrayList<>();
    for (int i = 0; i < of.length(); i++) all.add(of.getJSONArray(i));
    return all;
  }

  static JSONArray pack(ScoutState s) {
    return new JSONArray()
        .put(s.on())
        .put(s.depth())
        .put(s.known())
        .put(s.all())
        .put(s.doing().name())
        .put(s.detail());
  }

  static ScoutState scout(JSONArray a) {
    return new ScoutState(
        a.getBoolean(0),
        a.getInt(1),
        a.getInt(2),
        a.getInt(3),
        ScoutState.Doing.valueOf(a.getString(4)),
        a.getString(5));
  }
}
