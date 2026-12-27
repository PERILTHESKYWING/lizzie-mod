package featurecat.lizzie.boss;

import featurecat.lizzie.explorer.GoPosition;
import featurecat.lizzie.study.StudyEngine;
import featurecat.lizzie.study.StudyQuery;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import org.json.JSONArray;
import org.json.JSONObject;

/** An engine that says what a test wants, and the thread of a stage that hears it. */
final class FakeKataGo implements StudyEngine.Link {
  /**
   * An answer, from the side to move.
   *
   * @param life the ownership of every point
   */
  record Says(double lead, double life, List<String> moves, List<Double> leads) {}

  private final Function<StudyQuery, Says> mind;
  private final BlockingQueue<Runnable> hands = new LinkedBlockingQueue<>();
  final List<JSONObject> asked = new ArrayList<>();
  final StudyEngine engine = new StudyEngine(() -> this);

  /** How often people play each move; every move the same when it is empty. */
  Map<String, Double> likes = Map.of();

  /** The leads of moves that are searched alone. */
  Map<String, Double> only = Map.of();

  FakeKataGo(Function<StudyQuery, Says> mind) {
    this.mind = mind;
  }

  void hands(Runnable work) {
    hands.add(work);
  }

  /** Runs what the answers bring until {@code done}. */
  void until(java.util.function.BooleanSupplier done) throws InterruptedException {
    while (!done.getAsBoolean()) {
      Runnable next = hands.poll(5, TimeUnit.SECONDS);
      if (next == null) throw new AssertionError("nothing happens any more");
      next.run();
    }
  }

  @Override
  public synchronized JSONObject request(JSONObject json, Duration timeout) {
    asked.add(json);
    StudyQuery query = StudyQuery.of(json);
    Says says = mind.apply(query);
    for (String move : only.keySet()) {
      if (!String.valueOf(json.opt("allowMoves")).contains('"' + move + '"')) continue;
      says = new Says(only.get(move), 0, List.of(move), List.of(only.get(move)));
    }
    GoPosition position = query.position();
    int size = position.width() * position.height();
    JSONArray ownership = new JSONArray();
    JSONArray human = new JSONArray();
    for (int p = 0; p < size; p++) {
      ownership.put(says.life());
      double liked =
          likes.getOrDefault(StudyQuery.name(p, position.width(), position.height()), 0.0);
      if (likes.isEmpty()) liked = 1.0 / size;
      human.put(position.get(p) == GoPosition.EMPTY ? liked : -1);
    }
    human.put(0.0);
    JSONArray infos = new JSONArray();
    for (int i = 0; i < says.moves().size(); i++) {
      infos.put(
          new JSONObject()
              .put("move", says.moves().get(i))
              .put("visits", 20)
              .put("scoreLead", says.leads().get(i))
              .put("winrate", odds(says.leads().get(i)))
              .put("pv", new JSONArray().put(says.moves().get(i))));
    }
    return new JSONObject()
        .put(
            "rootInfo",
            new JSONObject()
                .put("visits", json.getInt("maxVisits"))
                .put("winrate", odds(says.lead()))
                .put("scoreLead", says.lead()))
        .put("moveInfos", infos)
        .put("ownership", ownership)
        .put("humanPolicy", human);
  }

  static double odds(double lead) {
    return 1 / (1 + Math.exp(-lead / 5));
  }

  @Override
  public void close() {}
}
