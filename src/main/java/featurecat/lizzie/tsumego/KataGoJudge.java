package featurecat.lizzie.tsumego;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import org.json.JSONArray;
import org.json.JSONObject;

/**
 * A KataGo analysis engine ({@code katago analysis}) asked about whole-board positions in batches.
 * The engine searches the queries of a batch side by side, so a batch of shapes costs little more
 * than one on a GPU. Results are always from Black's point of view.
 *
 * <p>Several threads may ask at once: their queries share the engine (at most {@link #IN_FLIGHT} in
 * it), and whichever caller is waiting reads the engine's answers and hands each to the caller that
 * asked, so a GPU is kept busy by several hunts at a time.
 */
public final class KataGoJudge implements AutoCloseable {
  /** A line-based connection to the engine (a process in the app, a fake in tests). */
  public interface Link {
    void send(String line) throws IOException;

    /** The next line, or null when the engine is gone. */
    String receive() throws IOException;

    void close();
  }

  static final String COLUMNS = "ABCDEFGHJKLMNOPQRSTUVWXYZ";
  public static final int PASS = -1;

  /** One position to search. Points are indexed {@code y * width + x}, y = 0 at the top. */
  public static final class Query {
    final byte[] stones;
    final int width;
    final int height;
    final double komi;
    final byte toMove;
    final int visits;
    int[] onlyMoves;
    int[] played = new int[0];
    boolean policy;
    String humanProfile;

    public Query(byte[] stones, int width, int height, double komi, byte toMove, int visits) {
      this.stones = stones;
      this.width = width;
      this.height = height;
      this.komi = komi;
      this.toMove = toMove;
      this.visits = visits;
    }

    /** Also returns the net's move probabilities for the side to move. */
    public Query withPolicy() {
      this.policy = true;
      return this;
    }

    /**
     * Also returns the human network's move probabilities as a player of {@code profile} (for
     * example {@code rank_5d}) would play; needs an engine started with {@code -human-model}.
     */
    public Query asHuman(String profile) {
      this.policy = true;
      this.humanProfile = profile;
      return this;
    }

    /** Restricts the first move to these points ({@link #PASS} for a pass). */
    public Query onlyFirstMoves(int... points) {
      this.onlyMoves = points;
      return this;
    }

    /**
     * Plays these moves first, alternately from {@code toMove} ({@link #PASS} for a pass); the
     * search, its first-move restriction and the policy are then for the side whose turn it is.
     */
    public Query after(int... moves) {
      this.played = moves;
      return this;
    }

    /** The side to move once the moves of {@link #after} are played. */
    byte sideToMove() {
      return played.length % 2 == 0 ? toMove : (byte) (3 - toMove);
    }
  }

  /** One searched move of an {@link Answer}. */
  public static final class Move {
    public final int point;
    public final int visits;
    public final double blackWinrate;

    /** The engine's expected line from this move on, the move itself first. */
    public final int[] pv;

    Move(int point, int visits, double blackWinrate) {
      this(point, visits, blackWinrate, new int[] {point});
    }

    Move(int point, int visits, double blackWinrate, int[] pv) {
      this.point = point;
      this.visits = visits;
      this.blackWinrate = blackWinrate;
      this.pv = pv;
    }
  }

  /**
   * What the engine found: ownership per point (+1 Black, -1 White), the searched moves, and (when
   * asked for) the policy per point with pass last (-1 for illegal points), and the human network's
   * the same way (null without a human model).
   */
  public static final class Answer {
    public final float[] ownership;
    public final double blackWinrate;
    public final List<Move> moves;
    public final float[] policy;
    public final float[] humanPolicy;

    Answer(float[] ownership, double blackWinrate, List<Move> moves, float[] policy) {
      this(ownership, blackWinrate, moves, policy, null);
    }

    Answer(
        float[] ownership,
        double blackWinrate,
        List<Move> moves,
        float[] policy,
        float[] humanPolicy) {
      this.ownership = ownership;
      this.blackWinrate = blackWinrate;
      this.moves = moves;
      this.policy = policy;
      this.humanPolicy = humanPolicy;
    }
  }

  private final Link link;

  /** Guards the fields below; a caller reading the engine does it without holding this. */
  private final Object state = new Object();

  private final Object sending = new Object();
  private long nextId;
  private int inFlight;
  private boolean reading;
  private IOException failure;
  private final Map<String, Query> pending = new HashMap<>();
  private final Map<String, Answer> arrived = new HashMap<>();

  /** Searches answered before, by query: the hunt asks about the same position again. */
  private final Map<String, Answer> answered =
      new LinkedHashMap<String, Answer>(256, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Answer> eldest) {
          return size() > CACHE;
        }
      };

  private final Map<String, String> askedAs = new HashMap<>();
  private long cacheHits;

  public KataGoJudge(Link link) {
    this.link = link;
  }

  /** Starts {@code command} (for example {@code katago analysis -config ... -model ...}). */
  public static KataGoJudge start(List<String> command) throws IOException {
    ProcessBuilder builder = new ProcessBuilder(command);
    builder.redirectError(ProcessBuilder.Redirect.DISCARD);
    Process process = builder.start();
    BufferedWriter in =
        new BufferedWriter(
            new OutputStreamWriter(process.getOutputStream(), StandardCharsets.UTF_8));
    BufferedReader out =
        new BufferedReader(new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8));
    // The engine's answers are read all the time on their own thread: if they waited in a full
    // pipe, the engine would stop reading queries and both sides would block.
    BlockingQueue<Optional<String>> lines = new LinkedBlockingQueue<>();
    Thread reader =
        new Thread(
            () -> {
              try {
                String line;
                while ((line = out.readLine()) != null) {
                  lines.add(Optional.of(line));
                }
              } catch (IOException e) {
                // the engine went away; the end marker below tells the caller
              } finally {
                lines.add(Optional.empty());
              }
            },
            "katago-judge-reader");
    reader.setDaemon(true);
    reader.start();
    return new KataGoJudge(
        new Link() {
          @Override
          public void send(String line) throws IOException {
            in.write(line);
            in.write('\n');
            in.flush();
          }

          @Override
          public String receive() throws IOException {
            try {
              Optional<String> line = lines.take();
              if (line.isEmpty()) {
                lines.add(line);
              }
              return line.orElse(null);
            } catch (InterruptedException e) {
              Thread.currentThread().interrupt();
              throw new IOException("Interrupted while waiting for KataGo", e);
            }
          }

          @Override
          public void close() {
            process.destroy();
          }
        });
  }

  /** Queries in flight at once, so that a big batch does not pile up in the engine's input. */
  static final int IN_FLIGHT = 32;

  /** Answers kept for repeated queries (a few MB). */
  static final int CACHE = 2048;

  /** Searches every query; the answers come back in the same order. */
  public List<Answer> ask(List<Query> queries) throws IOException {
    int n = queries.size();
    String[] ids = new String[n];
    String[] keys = new String[n];
    Answer[] answers = new Answer[n];
    int sent = 0;
    int got = 0;
    while (got < n) {
      List<Integer> toSend = new ArrayList<>();
      synchronized (state) {
        while (sent < n && inFlight < IN_FLIGHT) {
          keys[sent] = json(queries.get(sent), "").toString();
          Answer known = answered.get(keys[sent]);
          if (known != null) {
            answers[sent++] = known;
            got++;
            cacheHits++;
            continue;
          }
          ids[sent] = "t" + nextId++;
          pending.put(ids[sent], queries.get(sent));
          askedAs.put(ids[sent], keys[sent]);
          inFlight++;
          toSend.add(sent++);
        }
      }
      synchronized (sending) {
        for (int i : toSend) {
          link.send(json(queries.get(i), ids[i]).toString());
        }
      }
      synchronized (state) {
        for (int i = 0; i < sent; i++) {
          if (answers[i] == null && ids[i] != null && arrived.containsKey(ids[i])) {
            answers[i] = arrived.remove(ids[i]);
            got++;
          }
        }
        if (failure != null) {
          throw failure;
        }
        if (got == n) {
          break;
        }
        if (sent < n && inFlight < IN_FLIGHT) {
          // Others' answers freed places in the engine while this caller waited to send: send
          // first. Reading now could wait for an answer to nothing (all others done).
          continue;
        }
        if (reading) {
          // Another caller is reading; it wakes everyone after each answer.
          try {
            state.wait();
          } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Interrupted while waiting for KataGo", e);
          }
          continue;
        }
        reading = true;
      }
      readOne();
    }
    return Collections.unmodifiableList(java.util.Arrays.asList(answers));
  }

  /** Reads one line from the engine as the caller whose turn it is to read, and hands it over. */
  private void readOne() throws IOException {
    String line;
    try {
      line = link.receive();
    } catch (IOException e) {
      fail(e);
      throw e;
    }
    synchronized (state) {
      reading = false;
      state.notifyAll();
      if (line == null) {
        failure = new IOException("KataGo stopped answering");
        throw failure;
      }
      if (!line.startsWith("{")) {
        return;
      }
      JSONObject r = new JSONObject(line);
      if (r.has("warning") && !r.has("error")) {
        return;
      }
      String id = r.optString("id");
      Query q = pending.remove(id);
      if (q == null) {
        return;
      }
      String key = askedAs.remove(id);
      inFlight--;
      if (r.has("error")) {
        failure = new IOException("KataGo: " + r.optString("error"));
        throw failure;
      }
      Answer a = parse(r, q);
      arrived.put(id, a);
      answered.put(key, a);
    }
  }

  /** Queries answered from earlier searches so far. */
  public long cacheHits() {
    synchronized (state) {
      return cacheHits;
    }
  }

  private void fail(IOException e) {
    synchronized (state) {
      reading = false;
      if (failure == null) {
        failure = e;
      }
      state.notifyAll();
    }
  }

  static JSONObject json(Query q, String id) {
    JSONArray stones = new JSONArray();
    for (int y = 0; y < q.height; y++) {
      for (int x = 0; x < q.width; x++) {
        byte s = q.stones[y * q.width + x];
        if (s == TsumegoPosition.BLACK || s == TsumegoPosition.WHITE) {
          stones.put(new JSONArray().put(colour(s)).put(coordinate(x, y, q.height)));
        }
      }
    }
    JSONObject o = new JSONObject();
    o.put("id", id);
    o.put("initialStones", stones);
    JSONArray played = new JSONArray();
    for (int i = 0; i < q.played.length; i++) {
      int p = q.played[i];
      byte side = i % 2 == 0 ? q.toMove : (byte) (3 - q.toMove);
      played.put(
          new JSONArray()
              .put(colour(side))
              .put(p == PASS ? "pass" : coordinate(p % q.width, p / q.width, q.height)));
    }
    o.put("moves", played);
    o.put("initialPlayer", colour(q.toMove));
    o.put("rules", "chinese");
    o.put("komi", q.komi);
    o.put("boardXSize", q.width);
    o.put("boardYSize", q.height);
    o.put("maxVisits", q.visits);
    o.put("includeOwnership", true);
    if (q.policy) {
      o.put("includePolicy", true);
    }
    JSONObject settings = new JSONObject().put("reportAnalysisWinratesAs", "BLACK");
    if (q.humanProfile != null) {
      settings.put("humanSLProfile", q.humanProfile);
    }
    o.put("overrideSettings", settings);
    if (q.onlyMoves != null) {
      JSONArray moves = new JSONArray();
      for (int p : q.onlyMoves) {
        moves.put(p == PASS ? "pass" : coordinate(p % q.width, p / q.width, q.height));
      }
      o.put(
          "allowMoves",
          new JSONArray()
              .put(
                  new JSONObject()
                      .put("player", colour(q.sideToMove()))
                      .put("moves", moves)
                      .put("untilDepth", 1)));
    }
    return o;
  }

  static Answer parse(JSONObject r, Query q) {
    JSONArray own = r.optJSONArray("ownership");
    float[] ownership = new float[q.width * q.height];
    if (own != null) {
      for (int i = 0; i < ownership.length && i < own.length(); i++) {
        ownership[i] = (float) own.getDouble(i);
      }
    }
    List<Move> moves = new ArrayList<>();
    JSONArray infos = r.optJSONArray("moveInfos");
    if (infos != null) {
      for (int i = 0; i < infos.length(); i++) {
        JSONObject m = infos.getJSONObject(i);
        int point = point(m.getString("move"), q.width, q.height);
        JSONArray line = m.optJSONArray("pv");
        int[] pv = new int[line == null ? 1 : Math.max(1, line.length())];
        pv[0] = point;
        for (int k = 0; line != null && k < line.length(); k++) {
          pv[k] = point(line.getString(k), q.width, q.height);
        }
        moves.add(new Move(point, m.optInt("visits"), m.optDouble("winrate"), pv));
      }
    }
    JSONObject root = r.optJSONObject("rootInfo");
    double winrate = root == null ? 0.5 : root.optDouble("winrate", 0.5);
    return new Answer(
        ownership,
        winrate,
        Collections.unmodifiableList(moves),
        floats(r.optJSONArray("policy")),
        floats(r.optJSONArray("humanPolicy")));
  }

  private static float[] floats(JSONArray values) {
    if (values == null) {
      return null;
    }
    float[] out = new float[values.length()];
    for (int i = 0; i < out.length; i++) {
      out[i] = (float) values.getDouble(i);
    }
    return out;
  }

  static String colour(byte stone) {
    return stone == TsumegoPosition.BLACK ? "B" : "W";
  }

  static String coordinate(int x, int y, int height) {
    return "" + COLUMNS.charAt(x) + (height - y);
  }

  static int point(String move, int width, int height) {
    if (move.equalsIgnoreCase("pass")) {
      return PASS;
    }
    int x = COLUMNS.indexOf(Character.toUpperCase(move.charAt(0)));
    int y = height - Integer.parseInt(move.substring(1));
    return y * width + x;
  }

  @Override
  public void close() {
    link.close();
  }
}
