package featurecat.lizzie.gui;

import featurecat.lizzie.explorer.GameMetadata;
import featurecat.lizzie.explorer.OpeningDatabase;
import featurecat.lizzie.explorer.OpeningImporter;
import featurecat.lizzie.progress.WatchedFolders;
import featurecat.lizzie.rating.GameRater;
import featurecat.lizzie.rating.PlayerNames;
import featurecat.lizzie.rating.PlayerRatings;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * The player's games as the page of games lists them, where they come from, and what came in last.
 *
 * @param rows newest first, those without a date at the end
 * @param accounts the player's Fox names whose games are here
 * @param arrival what came in last, or null
 */
record ProgressGames(
    List<Row> rows, List<Account> accounts, List<WatchedFolders.Folder> folders, Arrival arrival) {

  /** Names offered as the player's own in games that do not know them. */
  static final int NAMES = 6;

  /**
   * A Fox name of the player.
   *
   * @param added whether the player said so, and can take it back
   */
  record Account(String name, boolean added) {}

  /**
   * One game.
   *
   * @param day null when nobody knows when it was played
   * @param side 1 when the player had Black, -1 White, 0 when it is not known as theirs
   * @param rank the opponent's
   * @param outcome 1 won, -1 lost, 0 neither
   * @param source where it came from: a file's name, or "fox:account:id"
   * @param why the reason it cannot be graded, or null
   */
  record Row(
      int id,
      LocalDate day,
      int side,
      String black,
      String white,
      String rank,
      int outcome,
      String result,
      String source,
      boolean graded,
      GameRater.Unrated why) {

    /** The other player, "" when the record does not name them. */
    String opponent() {
      return side > 0 ? white : side < 0 ? black : "";
    }

    /** Whether only the player can say which side was theirs, as the record does not name both. */
    boolean nameless() {
      return black.isEmpty() || white.isEmpty();
    }

    /** Whether they have not said so yet. */
    boolean asks() {
      return side == 0 && nameless();
    }
  }

  /**
   * Games that came in together.
   *
   * @param there games that were here already
   * @param older games that were here already and are the player's since they said who they are
   * @param games the new ones, in the order of {@link ProgressGames#rows}
   * @param undo whether they can be taken out again as they came
   * @param names whom the player may be, when none of the games is known as theirs
   */
  record Arrival(
      int added,
      int there,
      int failed,
      int older,
      List<Row> games,
      boolean undo,
      List<String> names) {

    Set<Integer> ids() {
      return games.stream().map(Row::id).collect(Collectors.toSet());
    }
  }

  /** How many games have no date. */
  long undated() {
    return rows.stream().filter(r -> r.day() == null).count();
  }

  /**
   * What the page shows.
   *
   * @param came the last arrival as it was counted, or null
   */
  static ProgressGames of(
      ProgressShelf shelf, String player, WatchedFolders folders, String names, Came came) {
    String me = shelf.id(player);
    List<Account> accounts =
        shelf.accounts(player).stream()
            .map(a -> new Account(a, !same(a, player) && PlayerNames.joins(names, a)))
            .toList();
    Arrival arrival = came == null || me.isEmpty() ? null : arrival(shelf, me, came);
    return new ProgressGames(rows(shelf, shelf.of(player), me), accounts, folders.all(), arrival);
  }

  private static boolean same(String a, String b) {
    return a.strip().equalsIgnoreCase(b.strip());
  }

  private static List<Row> rows(
      ProgressShelf shelf, List<OpeningDatabase.GameRef> games, String me) {
    List<Row> rows = new ArrayList<>();
    List<Row> undated = new ArrayList<>();
    for (OpeningDatabase.GameRef g : games) {
      Row row = row(shelf, g, me);
      (row.day() == null ? undated : rows).add(row);
    }
    rows.sort(Comparator.comparing(Row::day).reversed());
    rows.addAll(undated);
    return List.copyOf(rows);
  }

  private static Row row(ProgressShelf shelf, OpeningDatabase.GameRef g, String me) {
    GameMetadata m = g.metadata();
    int side = !shelf.plays(g, me) ? 0 : shelf.id(m.blackPlayer()).equals(me) ? 1 : -1;
    int outcome = PlayerRatings.outcome(m.result());
    boolean graded = shelf.rating(g.id()) != null;
    return new Row(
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
   * @param older see {@link Arrival}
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

  private static Arrival arrival(ProgressShelf shelf, String me, Came came) {
    List<OpeningDatabase.GameRef> games =
        shelf.games().stream().filter(g -> came.ids().contains(g.id())).toList();
    List<Row> rows = rows(shelf, games, me);
    // a colour that was answered for a game without names says nothing about the names in others
    boolean asked = !came.settled() && rows.stream().allMatch(r -> r.side() == 0 || r.nameless());
    List<OpeningDatabase.GameRef> named =
        games.stream()
            .filter(
                g -> !g.metadata().blackPlayer().isEmpty() && !g.metadata().whitePlayer().isEmpty())
            .toList();
    List<String> names =
        asked
            ? shelf.names(named).stream().limit(NAMES).map(ProgressFeed.Name::name).toList()
            : List.of();
    return new Arrival(
        came.added(), came.there(), came.failed(), came.older(), rows, came.undo(), names);
  }
}
