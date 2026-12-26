package featurecat.lizzie.gui;

import featurecat.lizzie.rating.Unrated;
import java.time.LocalDate;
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
    List<Row> rows, List<Account> accounts, List<Folder> folders, Arrival arrival) {

  /** Names offered as the player's own in games that do not know them. */
  static final int NAMES = 6;

  /** What the source of a game from Fox begins with. */
  static final String FOX = "fox:";

  /**
   * A Fox name of the player.
   *
   * @param added whether the player said so, and can take it back
   */
  record Account(String name, boolean added) {}

  /**
   * A folder that is looked into for new games.
   *
   * @param there whether it can be reached: a stick may be out, a folder may have moved
   */
  record Folder(String path, String name, boolean there) {}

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
      Unrated why) {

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
}
