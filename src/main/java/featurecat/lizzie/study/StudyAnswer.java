package featurecat.lizzie.study;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * KataGo's answer to a {@link StudyQuery}, all from the side of the player to move: win rates from
 * 0 to 1, leads in points, and ownership from -1 (the opponent's) to 1.
 *
 * @param moves the searched moves, best first
 * @param ownership who will own each point, row by row from the top left; empty when not asked for
 * @param policy how likely the network plays each point, with pass last and -1 for illegal points;
 *     empty when not asked for
 * @param human the same for the human network
 * @param humanWinrate how likely players of the asked rank win from here, as the human network sees
 *     it; NaN when it was not asked
 */
public record StudyAnswer(
    int visits,
    double winrate,
    double lead,
    List<Move> moves,
    double[] ownership,
    double[] policy,
    double[] human,
    double humanWinrate) {

  /**
   * @param line the moves the engine expects from this one on, itself first
   */
  public record Move(
      String move, int visits, double winrate, double lead, double prior, List<String> line) {
    public Move {
      line = List.copyOf(line);
    }
  }

  public StudyAnswer {
    moves = List.copyOf(moves);
  }

  public StudyAnswer(
      int visits,
      double winrate,
      double lead,
      List<Move> moves,
      double[] ownership,
      double[] policy,
      double[] human) {
    this(visits, winrate, lead, moves, ownership, policy, human, Double.NaN);
  }

  static StudyAnswer parse(JSONObject answer) {
    JSONObject root = answer.getJSONObject("rootInfo");
    List<Move> moves = new ArrayList<>();
    JSONArray infos = answer.optJSONArray("moveInfos");
    for (int i = 0; infos != null && i < infos.length(); i++) {
      JSONObject info = infos.getJSONObject(i);
      List<String> line = new ArrayList<>();
      JSONArray pv = info.optJSONArray("pv");
      for (int k = 0; pv != null && k < pv.length(); k++) line.add(pv.getString(k));
      moves.add(
          new Move(
              info.getString("move").toUpperCase(Locale.ROOT).replace("PASS", "pass"),
              info.optInt("visits"),
              info.optDouble("winrate"),
              info.has("scoreLead")
                  ? info.optDouble("scoreLead")
                  : info.optDouble("scoreMean", Double.NaN),
              info.optDouble("prior", 0),
              line));
    }
    return new StudyAnswer(
        root.optInt("visits"),
        root.optDouble("winrate"),
        root.optDouble("scoreLead", Double.NaN),
        moves,
        numbers(answer.optJSONArray("ownership")),
        numbers(answer.optJSONArray("policy")),
        numbers(answer.optJSONArray("humanPolicy")),
        root.optDouble("humanWinrate", Double.NaN));
  }

  private static double[] numbers(JSONArray array) {
    if (array == null) return new double[0];
    double[] out = new double[array.length()];
    for (int i = 0; i < out.length; i++) out[i] = array.optDouble(i, 0);
    return out;
  }

  /** This answer with the moves of {@code other}, a search of the same position, after its own. */
  public StudyAnswer and(StudyAnswer other) {
    List<Move> all = new ArrayList<>(moves);
    all.addAll(other.moves);
    return new StudyAnswer(visits, winrate, lead, all, ownership, policy, human, humanWinrate);
  }

  public Optional<Move> best() {
    return moves.isEmpty() ? Optional.empty() : Optional.of(moves.get(0));
  }

  public Optional<Move> move(String name) {
    return moves.stream().filter(m -> m.move().equalsIgnoreCase(name)).findFirst();
  }

  /** The lead with the best move; the search's average until it has one. */
  public double bestLead() {
    return best().map(Move::lead).orElse(lead);
  }

  public double bestWinrate() {
    return best().map(Move::winrate).orElse(winrate);
  }
}
