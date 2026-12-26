package featurecat.lizzie.analysis;

import featurecat.lizzie.opponent.Lookahead;
import featurecat.lizzie.rules.Board;
import featurecat.lizzie.rules.BoardHistoryNode;
import featurecat.lizzie.training.HumanSlPlaySettings;
import featurecat.lizzie.training.PositionReview;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import org.json.JSONObject;

/**
 * A turn of the AI in a coaching game, as the desktop's {@code OpponentTurn} plays it: the same
 * choice, with answers that come later instead of being waited for.
 */
public final class PhoneOpponent {
  /** The questions of a turn. */
  public interface Engine {
    CompletableFuture<JSONObject> search(BoardHistoryNode position);

    /** Looks at the position after {@code move}; null when there is no time for that. */
    CompletableFuture<JSONObject> ahead(BoardHistoryNode position, String move);
  }

  private final Engine engine;
  private final HumanSlPlaySettings play;

  public PhoneOpponent(Engine engine, HumanSlPlaySettings play) {
    this.engine = engine;
    this.play = play;
  }

  public CompletableFuture<Optional<HumanMoveChoice>> choose(BoardHistoryNode position) {
    return engine.search(position).thenCompose(answer -> choose(answer, position));
  }

  private CompletableFuture<Optional<HumanMoveChoice>> choose(
      JSONObject answer, BoardHistoryNode position) {
    boolean mayPass = OpponentPick.mayPass(position);
    double draw = Math.random();
    /* a style asks for what it wants to see; the choice is made again once that is known */
    Asked asked = new Asked();
    Optional<HumanMoveChoice> choice = pick(answer, position, mayPass, asked, draw);
    if (asked.moves.isEmpty()) return CompletableFuture.completedFuture(choice);
    Map<String, PositionReview> seen = new HashMap<>();
    List<CompletableFuture<Void>> all = new ArrayList<>();
    for (String move : asked.moves) {
      CompletableFuture<JSONObject> ahead = engine.ahead(position, move);
      if (ahead == null) return CompletableFuture.completedFuture(choice);
      all.add(
          ahead.handle(
              (said, failure) -> {
                if (failure == null) seen.put(move, review(said, null));
                return null;
              }));
    }
    CompletableFuture<Void> known = CompletableFuture.completedFuture(null);
    for (CompletableFuture<Void> one : all) known = known.thenCombine(one, (a, b) -> null);
    return known.thenApply(done -> pick(answer, position, mayPass, moves -> seen, draw));
  }

  private Optional<HumanMoveChoice> pick(
      JSONObject answer,
      BoardHistoryNode position,
      boolean mayPass,
      Lookahead lookahead,
      double draw) {
    return new OpponentPick(answer, position, play).choose(mayPass, lookahead, () -> draw);
  }

  /** What KataGo's {@code answer} says about a position, the {@code position} itself if known. */
  public static PositionReview review(JSONObject answer, BoardHistoryNode position) {
    return HumanSlAnswers.review(
        answer,
        position == null ? null : position.getData().stones,
        Board.boardWidth,
        Board.boardHeight);
  }

  private static final class Asked implements Lookahead {
    private List<String> moves = List.of();

    @Override
    public Map<String, PositionReview> after(List<String> wanted) {
      moves = List.copyOf(wanted);
      return Map.of();
    }
  }
}
