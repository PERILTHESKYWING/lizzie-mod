package featurecat.lizzie.practice;

import featurecat.lizzie.explorer.GoPosition;
import featurecat.lizzie.explorer.PlayedGame;
import featurecat.lizzie.explorer.PlayedGameJson;
import featurecat.lizzie.study.StudyQuery;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * A position of a real game with one right move, and how strong a player has to be to find it.
 *
 * @param game the game up to the position; nothing after it is kept
 * @param right the moves that are as good as the best one, the best first
 * @param line what KataGo expects from the best move on, that move first
 * @param gap the points every other move costs at least
 * @param rating the rating of a player who finds it half of the time
 */
public record Puzzle(
    PlayedGame game,
    List<Integer> right,
    List<String> line,
    double gap,
    int rating,
    Phase phase,
    boolean japanese) {

  /** The part of the game the position is from. */
  public enum Phase {
    OPENING,
    MIDDLE,
    END;

    static Phase of(int moves) {
      return moves < 50 ? OPENING : moves < 160 ? MIDDLE : END;
    }
  }

  public Puzzle {
    right = List.copyOf(right);
    line = List.copyOf(line);
  }

  public GoPosition position() {
    return game.after(game.length());
  }

  public boolean isBlackToMove() {
    // The game ends here, so nobody plays next: the side that did not play last does.
    return game.length() == 0 ? game.start().isBlackToMove() : !game.black()[game.length() - 1];
  }

  /** The question for KataGo about the position. */
  public StudyQuery query() {
    GoPosition position = position();
    position.setBlackToMove(isBlackToMove());
    return StudyQuery.of(position, japanese ? "japanese" : "chinese", game.komi(6.5));
  }

  public int last() {
    return game.length() == 0 ? GoPosition.PASS : game.moves()[game.length() - 1];
  }

  /** What tells this puzzle from every other. */
  public String id() {
    return game.id() + ":" + game.length();
  }

  /** The puzzle as one line of a file. */
  public JSONObject json() {
    return PlayedGameJson.write(game)
        .put("japanese", japanese)
        .put("right", new JSONArray(right))
        .put("line", new JSONArray(line))
        .put("gap", gap)
        .put("rating", rating);
  }

  /** The puzzle {@link #json} wrote. */
  public static Puzzle read(JSONObject json) {
    boolean japanese = json.optBoolean("japanese");
    PlayedGame game = PlayedGameJson.read(json, japanese ? "Japanese" : "Chinese");
    List<Integer> right = new ArrayList<>();
    for (Object point : json.getJSONArray("right")) right.add(((Number) point).intValue());
    List<String> line = new ArrayList<>();
    for (Object move : json.getJSONArray("line")) line.add((String) move);
    return new Puzzle(
        game,
        right,
        line,
        json.getDouble("gap"),
        json.getInt("rating"),
        Phase.of(game.length()),
        japanese);
  }
}
