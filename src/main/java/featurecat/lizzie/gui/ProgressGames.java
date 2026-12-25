package featurecat.lizzie.gui;

import featurecat.lizzie.explorer.GameMetadata;
import featurecat.lizzie.explorer.OpeningDatabase;
import featurecat.lizzie.explorer.OpeningImporter;
import featurecat.lizzie.progress.WatchedFolders;
import featurecat.lizzie.rating.GameRater;
import featurecat.lizzie.rating.PlayerRatings;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * The player's games as the page of games lists them, where they come from, and what came in last.
 *
 * @param rows newest first, those without a date at the end
 * @param accounts the player's Fox names whose games are here
 * @param arrival what came in last, or null
 */
record ProgressGames(
    List<Row> rows, List<String> accounts, List<WatchedFolders.Folder> folders, Arrival arrival) {

  /** Names offered as the player's own in games that do not know them. */
  static final int NAMES = 6;

  /**
   * One game.
   *
   * @param day null when nobody knows when it was played
   * @param outcome 1 won, -1 lost, 0 neither
   * @param source where it came from: a file's name, or "fox:account:id"
   * @param why the reason it cannot be graded, or null
   */
  record Row(
      int id,
      LocalDate day,
      boolean black,
      String opponent,
      String rank,
      int outcome,
      String result,
      String source,
      boolean graded,
      GameRater.Unrated why) {}

  /**
   * Games that came in together.
   *
   * @param there games that were here already
   * @param undo whether they can be taken out again as they came
   * @param names whom the player may be, when none of the games is known as theirs
   * @param nameless the first game that does not say who one of the players was, or null
   */
  record Arrival(
      int added,
      int there,
      int failed,
      Set<Integer> ids,
      boolean undo,
      List<String> names,
      Nameless nameless) {}

  /**
   * A game in which the player has to say which side was theirs.
   *
   * @param source where it came from
   * @param left how many there are of the kind, this one included
   */
  record Nameless(int id, String source, int left) {}

  /** How many games have no date. */
  long undated() {
    return rows.stream().filter(r -> r.day() == null).count();
  }

  /**
   * What the page shows.
   *
   * @param came the last arrival as it was counted, or null
   * @param settled the games and, as 0, the names that were asked about and settled
   */
  static ProgressGames of(
      ProgressShelf shelf, String player, WatchedFolders folders, Came came, Set<Integer> settled) {
    String me = shelf.id(player);
    List<Row> rows = new ArrayList<>();
    List<Row> undated = new ArrayList<>();
    for (OpeningDatabase.GameRef g : shelf.of(player)) {
      Row row = row(shelf, g, me);
      (row.day() == null ? undated : rows).add(row);
    }
    rows.addAll(undated);
    Arrival arrival = came == null || me.isEmpty() ? null : arrival(shelf, me, came, settled);
    return new ProgressGames(List.copyOf(rows), shelf.accounts(player), folders.all(), arrival);
  }

  private static Row row(ProgressShelf shelf, OpeningDatabase.GameRef g, String me) {
    GameMetadata m = g.metadata();
    boolean black = shelf.id(m.blackPlayer()).equals(me);
    int outcome = PlayerRatings.outcome(m.result());
    boolean graded = shelf.rating(g.id()) != null;
    return new Row(
        g.id(),
        ProgressShelf.day(m),
        black,
        black ? m.whitePlayer() : m.blackPlayer(),
        black ? m.whiteRank() : m.blackRank(),
        black ? outcome : -outcome,
        m.result(),
        m.source(),
        graded,
        graded ? null : shelf.why(g));
  }

  /**
   * An arrival as it was counted.
   *
   * @param ids the games that are new
   */
  record Came(int added, int there, int failed, Set<Integer> ids, boolean undo) {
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
      return new Came(added, there, failed, Set.copyOf(ids), true);
    }

    /** Nobody asked for them: only the new ones are worth a word, and they would come again. */
    Came byItself() {
      return new Came(added, 0, 0, ids, false);
    }
  }

  private static Arrival arrival(ProgressShelf shelf, String me, Came came, Set<Integer> settled) {
    boolean mine = false;
    List<OpeningDatabase.GameRef> named = new ArrayList<>();
    Nameless first = null;
    int nameless = 0;
    for (OpeningDatabase.GameRef g : shelf.games()) {
      if (!came.ids().contains(g.id())) continue;
      if (shelf.plays(g, me)) {
        mine = true;
        continue;
      }
      GameMetadata m = g.metadata();
      if (!m.blackPlayer().isEmpty() && !m.whitePlayer().isEmpty()) {
        named.add(g);
      } else if (!settled.contains(g.id())) {
        nameless++;
        if (first == null) first = new Nameless(g.id(), m.source(), 0);
      }
    }
    List<String> names =
        mine || settled.contains(0)
            ? List.of()
            : shelf.names(named).stream().limit(NAMES).map(ProgressFeed.Name::name).toList();
    return new Arrival(
        came.added(),
        came.there(),
        came.failed(),
        came.ids(),
        came.undo(),
        names,
        first == null ? null : new Nameless(first.id(), first.source(), nameless));
  }
}
