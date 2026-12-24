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
import featurecat.lizzie.training.PositionReview;
import java.io.IOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.TimeoutException;
import java.util.function.DoubleSupplier;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * One turn of the AI in a coaching game: a search with the level's settings, the odds that players
 * of its rank play each move (see {@link HumanSlChosenMove}), what its style thinks of them, and
 * one draw.
 */
final class OpponentTurn {
  /** The engine questions of a turn; {@code HumanSlAnalysisRunner} answers them. */
  interface Engine {
    String newId(String purpose);

    JSONObject ask(JSONObject request, Duration timeout) throws IOException, TimeoutException;

    /** Asks at once; an answer that did not come in time is null. */
    List<JSONObject> askAll(List<JSONObject> requests, Duration timeout) throws IOException;
  }

  /** When the human policy is mostly pass, the game is over for players of that rank. */
  static final double HUMAN_PASS_SHARE = 0.5;

  /** Visits for each position a style looks ahead to. */
  static final int LOOKAHEAD_VISITS = 60;

  /** An engine that took longer than this share of the turn is too slow for questions. */
  private static final double LOOKAHEAD_AFTER = 0.3;

  private final Engine engine;
  private final BoardHistoryNode position;
  private final HumanSlPlaySettings play;

  OpponentTurn(Engine engine, BoardHistoryNode position, HumanSlPlaySettings play) {
    this.engine = engine;
    this.position = position;
    this.play = play;
  }

  /**
   * @param allowPass whether the game is far enough along to pass
   * @param random uniform in [0, 1)
   * @return the move, or empty when the engine has no human odds or no move is left
   */
  Optional<HumanMoveChoice> choose(boolean allowPass, Duration timeout, DoubleSupplier random)
      throws IOException, TimeoutException {
    long startedNanos = System.nanoTime();
    JSONObject response = engine.ask(searchRequest(engine.newId("play"), position, play), timeout);
    Object policy = HumanSlAnalysisRunner.extractHumanPolicy(response);
    if (policy == null) {
      return Optional.empty();
    }
    BoardData data = position.getData();
    int width = Board.boardWidth;
    int height = Board.boardHeight;
    double topShare =
        HumanPolicySampler.topShare(
            HumanSlAnalysisRunner.policyMoves(policy, width, height, data.stones, false));
    List<HumanLikeMoveSelector.Candidate> moves =
        HumanSlAnalysisRunner.policyMoves(policy, width, height, data.stones, allowPass);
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
    Duration left = timeout.minusNanos(System.nanoTime() - startedNanos);
    boolean time = left.toNanos() > (1.0 - LOOKAHEAD_AFTER) * timeout.toNanos();
    double[] styled =
        inStyle(weights, moveInfos, moves, time ? lookahead(left.dividedBy(2)) : Lookahead.NONE);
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
        infos.put(info.optString("move", "").trim().toUpperCase(java.util.Locale.ROOT), info);
        if (info.optInt("order", i) == 0) {
          best = info.optDouble("scoreLead", Double.NaN);
        }
      }
    }
    Map<String, Double> shares = new HashMap<String, Double>();
    double all = human.stream().mapToDouble(move -> move.probability).sum();
    for (HumanLikeMoveSelector.Candidate move : human) {
      shares.merge(
          move.move.trim().toUpperCase(java.util.Locale.ROOT),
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

  private Lookahead lookahead(Duration timeout) {
    return moves -> {
      List<JSONObject> requests = new ArrayList<JSONObject>();
      for (String move : moves) {
        requests.add(afterRequest(engine.newId("ahead"), move));
      }
      Map<String, PositionReview> reviews = new HashMap<String, PositionReview>();
      try {
        List<JSONObject> answers = engine.askAll(requests, timeout);
        for (int i = 0; i < moves.size(); i++) {
          if (answers.get(i) != null) {
            reviews.put(
                moves.get(i),
                HumanSlAnalysisRunner.parseReview(
                    answers.get(i), null, Board.boardWidth, Board.boardHeight));
          }
        }
      } catch (IOException e) {
        // The engine is gone; the turn goes on with what is known, and the next request reports it.
        return reviews;
      }
      return reviews;
    };
  }

  /** An analysis query that searches with every setting of the level. */
  static JSONObject searchRequest(String id, BoardHistoryNode position, HumanSlPlaySettings play) {
    JSONObject request =
        AnalysisRequestBuilder.buildRequest(id, position, play.maxVisits(), false, false, false);
    request.put("includePolicy", true);
    JSONObject settings = request.getJSONObject("overrideSettings");
    play.searchOverrides().forEach(settings::put);
    return request;
  }

  /** The position after {@code move}, searched for the player with the odds of their rank. */
  private JSONObject afterRequest(String id, String move) {
    JSONObject request =
        AnalysisRequestBuilder.buildRequest(id, position, LOOKAHEAD_VISITS, false, false, false);
    request.put("includePolicy", true);
    JSONArray moves = new JSONArray(request.getJSONArray("moves"));
    moves.put(new JSONArray().put(position.getData().blackToPlay ? "B" : "W").put(move));
    request.put("moves", moves);
    request.put("analyzeTurns", new JSONArray().put(moves.length()));
    JSONObject settings = request.getJSONObject("overrideSettings");
    settings.put("humanSLProfile", play.profile());
    settings.put("ignorePreRootHistory", false);
    settings.put("humanSLRootExploreProbWeightless", 0.5);
    settings.put("humanSLCpuctPermanent", 2.0);
    return request;
  }
}
