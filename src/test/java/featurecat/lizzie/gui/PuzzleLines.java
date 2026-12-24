package featurecat.lizzie.gui;

import featurecat.lizzie.explorer.PlayedGame;
import org.json.JSONArray;
import org.json.JSONObject;

/** Puzzles as they are kept on disk, made for tests from the moves of a game. */
final class PuzzleLines {
  private PuzzleLines() {}

  /** The position after {@code moves}, with the game's next move as the right one. */
  static String of(PlayedGame game, int moves, int rating) {
    JSONArray played = new JSONArray();
    StringBuilder colours = new StringBuilder();
    for (int i = 0; i < moves; i++) {
      played.put(game.moves()[i]);
      colours.append(game.black()[i] ? 'B' : 'W');
    }
    int next = game.moves()[moves];
    return new JSONObject()
        .put("game", game.id())
        .put("width", 19)
        .put("height", 19)
        .put("moves", played)
        .put("colours", colours.toString())
        .put("black", "A")
        .put("white", "B")
        .put("date", "1850-01-01")
        .put("komi", 0)
        .put("right", new JSONArray().put(next))
        .put("line", new JSONArray().put(featurecat.lizzie.study.StudyQuery.name(next, 19, 19)))
        .put("gap", 5)
        .put("rating", rating)
        .toString();
  }
}
