package featurecat.lizzie.gui;

import featurecat.lizzie.explorer.GameMetadata;
import featurecat.lizzie.explorer.OpeningDatabase;
import featurecat.lizzie.explorer.OpeningImporter;
import featurecat.lizzie.progress.WatchedFolders;
import featurecat.lizzie.rating.PlayerNames;
import featurecat.lizzie.rating.PlayerRatings;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Finds what the page of games shows on the {@link ProgressShelf}. */
final class GamesOnShelf {
  private GamesOnShelf() {}

  /**
   * What the page shows.
   *
   * @param came the last arrival as it was counted, or null
   */
  static ProgressGames all(
      ProgressShelf shelf, String player, WatchedFolders folders, String names, Came came) {
    String me = shelf.id(player);
    List<ProgressGames.Account> accounts =
        shelf.accounts(player).stream()
            .map(a -> new ProgressGames.Account(a, !same(a, player) && PlayerNames.joins(names, a)))
            .toList();
    ProgressGames.Arrival arrival = came == null || me.isEmpty() ? null : arrival(shelf, me, came);
    List<ProgressGames.Folder> watched =
        folders.all().stream()
            .map(f -> new ProgressGames.Folder(f.path().toString(), f.name(), f.there()))
            .toList();
    return new ProgressGames(rows(shelf, shelf.of(player), me), accounts, watched, arrival);
  }

  private static boolean same(String a, String b) {
    return a.strip().equalsIgnoreCase(b.strip());
  }

  private static List<ProgressGames.Row> rows(
      ProgressShelf shelf, List<OpeningDatabase.GameRef> games, String me) {
    List<ProgressGames.Row> rows = new ArrayList<>();
    List<ProgressGames.Row> undated = new ArrayList<>();
    for (OpeningDatabase.GameRef g : games) {
      ProgressGames.Row row = row(shelf, g, me);
      (row.day() == null ? undated : rows).add(row);
    }
    rows.sort(Comparator.comparing(ProgressGames.Row::day).reversed());
    rows.addAll(undated);
    return List.copyOf(rows);
  }

  private static ProgressGames.Row row(ProgressShelf shelf, OpeningDatabase.GameRef g, String me) {
    GameMetadata m = g.metadata();
    int side = !shelf.plays(g, me) ? 0 : shelf.id(m.blackPlayer()).equals(me) ? 1 : -1;
    int outcome = PlayerRatings.outcome(m.result());
    boolean graded = shelf.rating(g.id()) != null;
    return new ProgressGames.Row(
        g.id(),
        ProgressShelf.day(m),
        side,
        m.blackPlayer(),
        m.whitePlayer(),
        side > 0 ? m.whiteRank() : side < 0 ? m.blackRank() : "",
        side * outcome,
        m.result(),
        m.source(),
        graded,
        graded ? null : shelf.why(g));
  }

  /**
   * An arrival as it was counted.
   *
   * @param ids the games that are new
   * @param older see {@link ProgressGames.Arrival}
   * @param settled whether the player said that they are none of the names
   */
  record Came(
      int added,
      int there,
      int failed,
      Set<Integer> ids,
      boolean undo,
      int older,
      boolean settled) {
    static Came of(Collection<OpeningImporter.Report> reports) {
      int added = 0;
      int there = 0;
      int failed = 0;
      Set<Integer> ids = new HashSet<>();
      for (OpeningImporter.Report r : reports) {
        added += r.gamesAdded();
        there += r.duplicates();
        failed += r.failedGames();
        ids.addAll(r.ids());
      }
      return new Came(added, there, failed, Set.copyOf(ids), true, 0, false);
    }

    /** Nobody asked for them: only the new ones are worth a word, and they would come again. */
    Came byItself() {
      return new Came(added, 0, 0, ids, false, 0, false);
    }

    /** None of the names is the player's. */
    Came noneOfThem() {
      return new Came(added, there, failed, ids, undo, older, true);
    }

    /** With one of the names, this many games from before became the player's, too. */
    Came andOlder(int more) {
      return new Came(added, there, failed, ids, undo, older + more, settled);
    }
  }

  private static ProgressGames.Arrival arrival(ProgressShelf shelf, String me, Came came) {
    List<OpeningDatabase.GameRef> games =
        shelf.games().stream().filter(g -> came.ids().contains(g.id())).toList();
    List<ProgressGames.Row> rows = rows(shelf, games, me);
    // a colour that was answered for a game without names says nothing about the names in others
    boolean asked = !came.settled() && rows.stream().allMatch(r -> r.side() == 0 || r.nameless());
    List<OpeningDatabase.GameRef> named =
        games.stream()
            .filter(
                g -> !g.metadata().blackPlayer().isEmpty() && !g.metadata().whitePlayer().isEmpty())
            .toList();
    List<String> names =
        asked
            ? shelf.names(named).stream()
                .limit(ProgressGames.NAMES)
                .map(ProgressFeed.Name::name)
                .toList()
            : List.of();
    return new ProgressGames.Arrival(
        came.added(), came.there(), came.failed(), came.older(), rows, came.undo(), names);
  }
}
