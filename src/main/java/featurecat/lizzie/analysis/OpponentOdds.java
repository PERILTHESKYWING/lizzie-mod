package featurecat.lizzie.analysis;

import featurecat.lizzie.opponent.Lookahead;
import featurecat.lizzie.opponent.MoveOption;
import featurecat.lizzie.opponent.OpponentBoard;
import featurecat.lizzie.opponent.OpponentStyle;
import featurecat.lizzie.opponent.StyleWeights;
import featurecat.lizzie.opponent.Turn;
import featurecat.lizzie.rules.Stone;
import featurecat.lizzie.training.HumanSlPlaySettings;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * How likely an opponent of the AI Coach is to play each move of a position, from KataGo's answer
 * to a search with its settings: what {@link OpponentPick} draws from, and what tells how much the
 * opponent loses a move without playing it.
 */
public final class OpponentOdds {
  private final JSONObject response;
  private final int width;
  private final int height;
  private final Stone[] stones;
  private final boolean blackToPlay;
  private final int moveNumber;

  /**
   * @param stones the position column by column
   * @param moveNumber how many moves were played before
   */
  public OpponentOdds(
      JSONObject response,
      int width,
      int height,
      Stone[] stones,
      boolean blackToPlay,
      int moveNumber) {
    this.response = response;
    this.width = width;
    this.height = height;
    this.stones = stones;
    this.blackToPlay = blackToPlay;
    this.moveNumber = moveNumber;
  }

  /**
   * The odds of every move but a pass, which add up to 1; empty when the answer says nothing about
   * people's moves. The lambda, the temperatures and the style of {@code play} may be others than
   * those of the search.
   */
  public Map<String, Double> of(HumanSlPlaySettings play) {
    Map<String, Double> odds = new LinkedHashMap<String, Double>();
    Object policy = HumanSlAnswers.humanPolicy(response);
    if (policy == null) {
      return odds;
    }
    HumanSlChosenMove.Weights weights =
        weights(
            play,
            HumanSlAnswers.policyMoves(policy, width, height, stones, false),
            false,
            Lookahead.NONE);
    double[] drawn = HumanSlChosenMove.odds(weights.values(), play, moveNumber, width, height);
    for (int i = 0; i < drawn.length; i++) {
      if (drawn[i] > 0.0) {
        odds.put(weights.moves().get(i), drawn[i]);
      }
    }
    return odds;
  }

  /** The weights the move is drawn by, before the temperature. */
  HumanSlChosenMove.Weights weights(
      HumanSlPlaySettings play,
      List<HumanLikeMoveSelector.Candidate> human,
      boolean allowPass,
      Lookahead lookahead) {
    JSONArray moveInfos = response.optJSONArray("moveInfos");
    HumanSlChosenMove.Weights weights =
        HumanSlChosenMove.weights(moveInfos, human, play.at(moveNumber + 1), allowPass);
    return new HumanSlChosenMove.Weights(
        weights.moves(), inStyle(weights, moveInfos, human, play.style(), lookahead));
  }

  /** The weights after the style has had its say on every move but a pass. */
  private double[] inStyle(
      HumanSlChosenMove.Weights weights,
      JSONArray moveInfos,
      List<HumanLikeMoveSelector.Candidate> human,
      OpponentStyle style,
      Lookahead lookahead) {
    Map<String, JSONObject> infos = new HashMap<String, JSONObject>();
    double best = Double.NaN;
    for (int i = 0; moveInfos != null && i < moveInfos.length(); i++) {
      JSONObject info = moveInfos.optJSONObject(i);
      if (info != null) {
        infos.put(info.optString("move", "").trim().toUpperCase(Locale.ROOT), info);
        if (info.optInt("order", i) == 0) {
          best = info.optDouble("scoreLead", Double.NaN);
        }
      }
    }
    Map<String, Double> shares = new HashMap<String, Double>();
    double all = human.stream().mapToDouble(move -> move.probability).sum();
    for (HumanLikeMoveSelector.Candidate move : human) {
      shares.merge(
          move.move.trim().toUpperCase(Locale.ROOT),
          all > 0.0 ? move.probability / all : 0.0,
          Double::sum);
    }
    List<MoveOption> options = new ArrayList<MoveOption>();
    List<Integer> places = new ArrayList<Integer>();
    for (int i = 0; i < weights.moves().size(); i++) {
      String move = weights.moves().get(i);
      if (!"pass".equals(move)) {
        places.add(i);
        options.add(option(move, shares.getOrDefault(move, 0.0), infos.get(move), best));
      }
    }
    Turn turn =
        new Turn(
            new OpponentBoard(width, height, stones, blackToPlay, moveNumber),
            options,
            best,
            lookahead);
    double[] odds = places.stream().mapToDouble(place -> weights.values()[place]).toArray();
    double[] changed = StyleWeights.apply(style, turn, odds);
    double[] styled = weights.values().clone();
    for (int i = 0; i < changed.length; i++) {
      styled[places.get(i)] = changed[i];
    }
    return styled;
  }

  private static MoveOption option(String move, double share, JSONObject info, double best) {
    double lead = info == null ? Double.NaN : info.optDouble("scoreLead", Double.NaN);
    return new MoveOption(
        move,
        share,
        info == null ? 0 : info.optInt("visits", 0),
        lead,
        info == null ? Double.NaN : info.optDouble("scoreStdev", Double.NaN),
        Math.max(0.0, best - lead));
  }
}
