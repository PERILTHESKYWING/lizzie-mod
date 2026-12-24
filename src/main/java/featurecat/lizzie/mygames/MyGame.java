package featurecat.lizzie.mygames;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * A finished online game of the player.
 *
 * @param account the name it was looked up by
 * @param id the server's id
 * @param date when it was played, or null
 * @param black whether the player had Black
 * @param opponent the other player's name
 * @param rank the other player's rank, or ""
 * @param moves how many moves it has
 * @param mistakes the player's mistakes in the order played; empty before it is analysed
 * @param opened whether the player has looked at it
 */
public record MyGame(
    String account,
    String id,
    LocalDate date,
    boolean black,
    String opponent,
    String rank,
    Result result,
    int moves,
    State state,
    List<Mistake> mistakes,
    boolean opened) {

  /** How it ended for the player. */
  public enum Result {
    WON,
    LOST,
    DRAW
  }

  public enum State {
    /** Downloaded, but not analysed yet. */
    WAITING,
    READY,
    /** Played before the player was followed: not analysed, but it shows their habits. */
    OLDER,
    /** Nothing to study: too short, another board size, or not this player's. */
    SKIPPED
  }

  /**
   * A move that gave points away while the game was open.
   *
   * @param number the move's number in the game
   * @param lost the points it gave away
   */
  public record Mistake(int number, String move, double lost) {}

  /** A short round of training takes this many mistakes. */
  static final int ROUND = 5;

  public MyGame {
    mistakes = List.copyOf(mistakes);
  }

  /** The biggest mistakes, as many as a short round takes, in the order played. */
  public List<Mistake> biggest() {
    return mistakes.stream()
        .sorted(Comparator.comparingDouble(m -> -m.lost()))
        .limit(ROUND)
        .sorted(Comparator.comparingInt(Mistake::number))
        .toList();
  }

  MyGame analysed(List<Mistake> found) {
    return new MyGame(
        account, id, date, black, opponent, rank, result, moves, State.READY, found, opened);
  }

  /** The game when it is only there to learn habits from. */
  MyGame older() {
    if (state != State.WAITING) return this;
    return new MyGame(
        account, id, date, black, opponent, rank, result, moves, State.OLDER, mistakes, opened);
  }

  MyGame looked() {
    return new MyGame(
        account, id, date, black, opponent, rank, result, moves, state, mistakes, true);
  }

  JSONObject json() {
    JSONArray list = new JSONArray();
    for (Mistake m : mistakes) {
      list.put(new JSONArray().put(m.number()).put(m.move()).put(Math.round(m.lost() * 10) / 10.0));
    }
    return new JSONObject()
        .put("account", account)
        .put("id", id)
        .put("date", date == null ? "" : date.toString())
        .put("black", black)
        .put("opponent", opponent)
        .put("rank", rank)
        .put("result", result.name())
        .put("moves", moves)
        .put("state", state.name())
        .put("mistakes", list)
        .put("opened", opened);
  }

  static MyGame read(JSONObject json) {
    List<Mistake> mistakes = new ArrayList<>();
    JSONArray list = json.getJSONArray("mistakes");
    for (int i = 0; i < list.length(); i++) {
      JSONArray m = list.getJSONArray(i);
      mistakes.add(new Mistake(m.getInt(0), m.getString(1), m.getDouble(2)));
    }
    String date = json.getString("date");
    return new MyGame(
        json.getString("account"),
        json.getString("id"),
        date.isEmpty() ? null : LocalDate.parse(date),
        json.getBoolean("black"),
        json.getString("opponent"),
        json.getString("rank"),
        Result.valueOf(json.getString("result")),
        json.getInt("moves"),
        State.valueOf(json.getString("state")),
        mistakes,
        json.getBoolean("opened"));
  }
}
