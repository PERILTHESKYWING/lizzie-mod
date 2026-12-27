package featurecat.lizzie.explorer;

import org.json.JSONArray;
import org.json.JSONObject;

/** A game, or the first moves of one, as one line of the files the study tools keep. */
public final class PlayedGameJson {
  private PlayedGameJson() {}

  public static JSONObject write(PlayedGame game) {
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
            .put("colours", colours.toString())
            .put("black", info.blackPlayer())
            .put("white", info.whitePlayer())
            .put("date", info.date())
            .put("komi", game.komi(6.5));
    if (stones.indexOf("X") >= 0 || stones.indexOf("O") >= 0) json.put("start", stones.toString());
    if (!start.isBlackToMove()) json.put("whiteFirst", true);
    if (!info.blackRank().isEmpty()) json.put("blackRank", info.blackRank());
    if (!info.whiteRank().isEmpty()) json.put("whiteRank", info.whiteRank());
    return json;
  }

  /**
   * @param rules what the game was counted by, such as "Chinese"
   */
  public static PlayedGame read(JSONObject json, String rules) {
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
    GameMetadata info =
        new GameMetadata(
            json.optString("black"),
            json.optString("white"),
            json.optString("blackRank"),
            json.optString("whiteRank"),
            json.optString("date"),
            "",
            "",
            "",
            "",
            width,
            height,
            rules,
            json.optDouble("komi", 6.5),
            0,
            "");
    return new PlayedGame(json.getString("game"), info, start, moves, black);
  }
}
