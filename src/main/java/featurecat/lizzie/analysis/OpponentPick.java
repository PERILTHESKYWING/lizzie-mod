package featurecat.lizzie.analysis;

import featurecat.lizzie.opponent.Lookahead;
import featurecat.lizzie.opponent.MoveOption;
import featurecat.lizzie.opponent.OpponentBoard;
import featurecat.lizzie.opponent.StyleWeights;
import featurecat.lizzie.opponent.Turn;
import featurecat.lizzie.rules.Board;
import featurecat.lizzie.rules.BoardData;
import featurecat.lizzie.rules.BoardHistoryNode;
import featurecat.lizzie.training.HumanSlPlaySettings;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.DoubleSupplier;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * The AI's move in a coaching game, from the search of its turn: the odds that players of its rank
 * play each move (see {@link HumanSlChosenMove}), what its style thinks of them, and one draw. It
 * asks nobody anything, so the phone app makes the same choice from the answer it has.
 */
final class OpponentPick {
  /** When the human policy is mostly pass, the game is over for players of that rank. */
  static final double HUMAN_PASS_SHARE = 0.5;

  /**
   * KataGo's human configs only resign once 40% of the board was played; passing earlier than that
   * is not considered either, unless the opponent just passed.
   */
  static final double PASS_BOARD_SHARE = 0.4;

  private final JSONObject response;
  private final BoardHistoryNode position;
  private final HumanSlPlaySettings play;

  /**
   * @param response KataGo's answer to a search of {@code position} with the settings of {@code
   *     play}
   */
  OpponentPick(JSONObject response, BoardHistoryNode position, HumanSlPlaySettings play) {
    this.response = response;
    this.position = position;
    this.play = play;
  }

  /** KataGo may pass once 40% of the board was played, or right after the opponent passed. */
  static boolean mayPass(BoardHistoryNode position) {
    if (position == null || position.getData() == null) {
      return false;
    }
    BoardData data = position.getData();
    return data.isPassNode()
        || data.moveNumber >= PASS_BOARD_SHARE * Board.boardWidth * Board.boardHeight;
  }

  /**
   * @param allowPass whether the game is far enough along to pass
   * @param random uniform in [0, 1)
   * @return the move, or empty when the answer has no human odds or no move is left
   */
  Optional<HumanMoveChoice> choose(boolean allowPass, Lookahead lookahead, DoubleSupplier random) {
    Object policy = HumanSlAnswers.humanPolicy(response);
    if (policy == null) {
      return Optional.empty();
    }
    BoardData data = position.getData();
    int width = Board.boardWidth;
    int height = Board.boardHeight;
    double topShare =
        HumanPolicySampler.topShare(
            HumanSlAnswers.policyMoves(policy, width, height, data.stones, false));
    List<HumanLikeMoveSelector.Candidate> moves =
        HumanSlAnswers.policyMoves(policy, width, height, data.stones, allowPass);
    SearchView view = SearchView.of(response);
    if (allowPass && view.passEnds(position)) {
      return Optional.of(view.choice("pass", topShare));
    }
    if (allowPass
        && view.topMove() != null
        && HumanPolicySampler.passShare(moves) >= HUMAN_PASS_SHARE) {
      // Players of this rank would pass, but KataGo still sees a point that matters, such as a
      // dame or a needed connection. What is left of the human policy here is noise.
      return Optional.of(view.choice(view.topMove(), topShare));
    }
    JSONArray moveInfos = response.optJSONArray("moveInfos");
    HumanSlChosenMove.Weights weights =
        HumanSlChosenMove.weights(moveInfos, moves, play, allowPass);
    double[] styled = inStyle(weights, moveInfos, moves, lookahead);
    String move =
        HumanSlChosenMove.draw(
            weights.moves(), styled, play, data.moveNumber, width, height, random.getAsDouble());
    return Optional.ofNullable(move).map(chosen -> view.choice(chosen, topShare));
  }

  /** The weights after the style has had its say on every move but a pass. */
  private double[] inStyle(
      HumanSlChosenMove.Weights weights,
      JSONArray moveInfos,
      List<HumanLikeMoveSelector.Candidate> human,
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
    BoardData data = position.getData();
    Turn turn =
        new Turn(
            new OpponentBoard(
                Board.boardWidth,
                Board.boardHeight,
                data.stones,
                data.blackToPlay,
                data.moveNumber),
            options,
            best,
            lookahead);
    double[] odds = places.stream().mapToDouble(place -> weights.values()[place]).toArray();
    double[] changed = StyleWeights.apply(play.style(), turn, odds);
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
