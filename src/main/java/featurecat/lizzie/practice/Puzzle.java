package featurecat.lizzie.practice;

import featurecat.lizzie.explorer.GameMetadata;
import featurecat.lizzie.explorer.GoPosition;
import featurecat.lizzie.explorer.PlayedGame;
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

  JSONObject json() {
    GoPosition start = game.start();
    StringBuilder stones = new StringBuilder();
    for (byte cell : start.copyCells()) {
      stones.append(cell == GoPosition.BLACK ? 'X' : cell == GoPosition.WHITE ? 'O' : '.');
    }
    StringBuilder colours = new StringBuilder();
    for (boolean black : game.black()) colours.append(black ? 'B' : 'W');
    GameMetadata info = game.info();
    JSONObject json =
        new JSONObject()
            .put("game", game.id())
            .put("width", start.width())
            .put("height", start.height())
            .put("moves", new JSONArray(game.moves()))
            .put("colours", colours)
            .put("black", info.blackPlayer())
            .put("white", info.whitePlayer())
            .put("date", info.date())
            .put("komi", game.komi(6.5))
            .put("japanese", japanese)
            .put("right", new JSONArray(right))
            .put("line", new JSONArray(line))
            .put("gap", gap)
            .put("rating", rating);
    if (stones.indexOf("X") >= 0 || stones.indexOf("O") >= 0) json.put("start", stones);
    if (!start.isBlackToMove()) json.put("whiteFirst", true);
    return json;
  }

  static Puzzle read(JSONObject json) {
    int width = json.getInt("width");
    int height = json.getInt("height");
    GoPosition start = new GoPosition(width, height);
    String stones = json.optString("start");
    for (int i = 0; i < stones.length(); i++) {
      if (stones.charAt(i) == '.') continue;
      start.setStone(i, stones.charAt(i) == 'X' ? GoPosition.BLACK : GoPosition.WHITE);
    }
    start.setBlackToMove(!json.optBoolean("whiteFirst"));
    JSONArray played = json.getJSONArray("moves");
    int[] moves = new int[played.length()];
    boolean[] black = new boolean[moves.length];
    for (int i = 0; i < moves.length; i++) {
      moves[i] = played.getInt(i);
      black[i] = json.getString("colours").charAt(i) == 'B';
    }
    boolean japanese = json.optBoolean("japanese");
    GameMetadata info =
        new GameMetadata(
            json.optString("black"),
            json.optString("white"),
            "",
            "",
            json.optString("date"),
            "",
            "",
            "",
            "",
            width,
            height,
            japanese ? "Japanese" : "Chinese",
            json.optDouble("komi", 6.5),
            0,
            "");
    List<Integer> right = new ArrayList<>();
    for (Object point : json.getJSONArray("right")) right.add(((Number) point).intValue());
    List<String> line = new ArrayList<>();
    for (Object move : json.getJSONArray("line")) line.add((String) move);
    return new Puzzle(
        new PlayedGame(json.getString("game"), info, start, moves, black),
        right,
        line,
        json.getDouble("gap"),
        json.getInt("rating"),
        Phase.of(moves.length),
        japanese);
  }
}
