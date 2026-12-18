package featurecat.lizzie.rating;

import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * A KataGo analysis engine that answers every turn at once: Black always plays its first choice,
 * White always plays a move that loses {@link #WHITE_LOSS} points. Waits for queries like a real
 * engine: reading blocks until there is something to read or the engine is gone.
 */
public final class FakeKataGo implements GameEngine.Link {
  static final double WHITE_LOSS = 6.0;

  private static final String GONE = "\u0000gone";

  private final BlockingQueue<String> out = new LinkedBlockingQueue<>();
  public volatile int queries;
  public volatile boolean reject;
  public volatile boolean dies;
  public volatile boolean closed;

  @Override
  public void send(String line) {
    queries++;
    JSONObject q = new JSONObject(line);
    String id = q.getString("id");
    if (dies) {
      out.add(GONE);
      return;
    }
    if (reject) {
      out.add(new JSONObject().put("id", id).put("error", "Illegal move").toString());
      return;
    }
    out.add(new JSONObject().put("id", id).put("warning", "unused field").toString());
    out.add("not json");
    JSONArray moves = q.getJSONArray("moves");
    JSONArray turns = q.getJSONArray("analyzeTurns");
    for (int i = turns.length() - 1; i >= 0; i--) { // any order
      int t = turns.getInt(i);
      boolean black = t % 2 == 0;
      String next = t < moves.length() ? moves.getJSONArray(t).getString(1) : "A1";
      JSONArray infos = new JSONArray();
      if (black) {
        infos.put(info(next, 0, 0.5, 0.0, 0.4));
        infos.put(info("A2", 1, 0.45, -2.0, 0.1));
      } else {
        infos.put(info("A2", 0, 0.55, WHITE_LOSS / 2, 0.4));
        infos.put(info(next, 1, 0.40, -WHITE_LOSS / 2, 0.1));
      }
      out.add(
          new JSONObject()
              .put("id", id)
              .put("turnNumber", t)
              .put("moveInfos", infos)
              .put("rootInfo", new JSONObject().put("visits", 48))
              .toString());
    }
  }

  private static JSONObject info(
      String move, int order, double winrate, double lead, double prior) {
    return new JSONObject()
        .put("move", move)
        .put("order", order)
        .put("visits", 20)
        .put("winrate", winrate)
        .put("lcb", winrate)
        .put("prior", prior)
        .put("scoreLead", lead)
        .put("scoreStdev", 10.0)
        .put("pv", new JSONArray().put(move));
  }

  @Override
  public String receive() {
    try {
      String line = out.take();
      if (line.equals(GONE)) {
        out.add(GONE); // for anyone reading after
        return null;
      }
      return line;
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      return null;
    }
  }

  @Override
  public String lastWords() {
    return "out of memory";
  }

  @Override
  public void close() {
    closed = true;
    out.add(GONE);
  }

  /** A whole game of {@code moves} moves on distinct points away from the A column. */
  public static String game(int moves, String black, String white, String result, String extra) {
    StringBuilder sb = new StringBuilder("(;GM[1]SZ[19]KM[7.5]RU[Chinese]");
    sb.append("PB[").append(black).append("]PW[").append(white).append("]RE[").append(result);
    sb.append("]").append(extra);
    int n = 0;
    for (int x = 2; x < 19 && n < moves; x++) {
      for (int y = 0; y < 19 && n < moves; y++, n++) {
        sb.append(';').append(n % 2 == 0 ? 'B' : 'W').append('[');
        sb.append((char) ('a' + x)).append((char) ('a' + y)).append(']');
      }
    }
    return sb.append(')').toString();
  }
}
