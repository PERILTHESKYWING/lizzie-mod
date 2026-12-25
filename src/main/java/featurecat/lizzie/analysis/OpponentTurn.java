package featurecat.lizzie.analysis;

import featurecat.lizzie.opponent.Lookahead;
import featurecat.lizzie.rules.Board;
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
 * One turn of the AI in a coaching game: a search with the level's settings, then the choice of
 * {@link OpponentPick}, which may ask what the player would face after a move.
 */
final class OpponentTurn {
  /** The engine questions of a turn; {@code HumanSlAnalysisRunner} answers them. */
  interface Engine {
    String newId(String purpose);

    JSONObject ask(JSONObject request, Duration timeout) throws IOException, TimeoutException;

    /** Asks at once; an answer that did not come in time is null. */
    List<JSONObject> askAll(List<JSONObject> requests, Duration timeout) throws IOException;
  }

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
    Duration left = timeout.minusNanos(System.nanoTime() - startedNanos);
    boolean time = left.toNanos() > (1.0 - LOOKAHEAD_AFTER) * timeout.toNanos();
    return new OpponentPick(response, position, play)
        .choose(allowPass, time ? lookahead(left.dividedBy(2)) : Lookahead.NONE, random);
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
                HumanSlAnswers.review(answers.get(i), null, Board.boardWidth, Board.boardHeight));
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
