package featurecat.lizzie.ghost;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * What {@link GhostTrial} found out about one position.
 *
 * @param game the game's id
 * @param move the number of the move in it, from 1
 * @param player the points the player's move cost
 * @param ghost the points the ghost's move costs on average, at each of {@link GhostMatch.LAMBDAS}
 * @param guessed whether the player's move is the first choice of the ghost, which does not know
 *     the game, at each of them
 * @param usual whether it is the first choice of anyone of the rank
 */
record GhostSample(
    String game, int move, double player, double[] ghost, boolean[] guessed, boolean usual) {
  JSONObject json() {
    JSONArray costs = new JSONArray();
    StringBuilder right = new StringBuilder();
    for (double each : ghost) costs.put(rounded(each));
    for (boolean each : guessed) right.append(each ? '1' : '0');
    return new JSONObject()
        .put("game", game)
        .put("move", move)
        .put("player", rounded(player))
        .put("ghost", costs)
        .put("guessed", right.toString())
        .put("usual", usual);
  }

  static GhostSample read(JSONObject json) {
    JSONArray costs = json.getJSONArray("ghost");
    double[] ghost = new double[costs.length()];
    String right = json.getString("guessed");
    if (ghost.length != GhostMatch.LAMBDAS.length || right.length() != ghost.length) {
      throw new JSONException("measured at other lambdas");
    }
    boolean[] guessed = new boolean[ghost.length];
    for (int i = 0; i < ghost.length; i++) {
      ghost[i] = costs.getDouble(i);
      guessed[i] = right.charAt(i) == '1';
    }
    return new GhostSample(
        json.getString("game"),
        json.getInt("move"),
        json.getDouble("player"),
        ghost,
        guessed,
        json.optBoolean("usual"));
  }

  private static double rounded(double value) {
    return Math.rint(value * 1000) / 1000;
  }
}
