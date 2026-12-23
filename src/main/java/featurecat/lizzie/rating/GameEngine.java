package featurecat.lizzie.rating;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.LinkedBlockingQueue;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * A KataGo analysis engine ({@code katago analysis}) asked about whole games: one query names every
 * turn of a game, and the engine searches the turns side by side and answers each on its own line.
 * Games can be sent while earlier ones are still being searched.
 */
public final class GameEngine implements AutoCloseable {
  /** A line-based connection to the engine (a process in the app, a fake in tests). */
  public interface Link {
    void send(String line) throws IOException;

    /** The next line, or null when the engine is gone. */
    String receive() throws IOException;

    /** What the engine last wrote to its error stream, for the message when it stops. */
    default String lastWords() {
      return "";
    }

    void close();
  }

  /** The engine refused a game (an illegal move, say); it is still running. */
  public static final class Rejected extends IOException {
    Rejected(String message) {
      super(message);
    }
  }

  private final Link link;
  private final Object sending = new Object();
  // guarded by itself: the games asked about and not yet answered, by id
  private final Map<String, Pending> pending = new HashMap<>();
  private long nextId;
  private Thread reader;
  private String goneWhy;

  public GameEngine(Link link) {
    this.link = link;
  }

  /** Starts {@code command} (for example {@code katago analysis -config ... -model ...}). */
  public static GameEngine start(List<String> command) throws IOException {
    Process process = new ProcessBuilder(command).start();
    BufferedWriter in =
        new BufferedWriter(
            new OutputStreamWriter(process.getOutputStream(), StandardCharsets.UTF_8));
    // Answers are read all the time on their own thread: if they waited in a full pipe, the
    // engine would stop reading queries and both sides would block.
    BlockingQueue<Optional<String>> lines = new LinkedBlockingQueue<>();
    daemon(
        "rating-engine-out",
        () -> {
          try (BufferedReader out =
              new BufferedReader(
                  new InputStreamReader(process.getInputStream(), StandardCharsets.UTF_8))) {
            for (String line = out.readLine(); line != null; line = out.readLine()) {
              lines.add(Optional.of(line));
            }
          } catch (IOException e) {
            // the engine went away; the end marker below tells the caller
          } finally {
            lines.add(Optional.empty());
          }
        });
    Deque<String> errors = new ArrayDeque<>();
    daemon(
        "rating-engine-err",
        () -> {
          try (BufferedReader err =
              new BufferedReader(
                  new InputStreamReader(process.getErrorStream(), StandardCharsets.UTF_8))) {
            for (String line = err.readLine(); line != null; line = err.readLine()) {
              synchronized (errors) {
                errors.addLast(line);
                if (errors.size() > 5) errors.removeFirst();
              }
            }
          } catch (IOException e) {
            // nothing more to keep
          }
        });
    return new GameEngine(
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
              if (line.isEmpty()) lines.add(line);
              return line.orElse(null);
            } catch (InterruptedException e) {
              Thread.currentThread().interrupt();
              throw new IOException("Interrupted while waiting for KataGo", e);
            }
          }

          @Override
          public String lastWords() {
            synchronized (errors) {
              return String.join("\n", errors);
            }
          }

          @Override
          public void close() {
            process.destroy();
          }
        });
  }

  private static Thread daemon(String name, Runnable body) {
    Thread t = new Thread(body, name);
    t.setDaemon(true);
    t.start();
    return t;
  }

  /** One game asked about: its turns as they come in. */
  private static final class Pending {
    final JSONObject[] turns;
    final CompletableFuture<JSONObject[]> done = new CompletableFuture<>();
    final Runnable answered;
    int missing;

    Pending(int lastTurn, Runnable answered) {
      turns = new JSONObject[lastTurn + 1];
      missing = turns.length;
      this.answered = answered;
    }
  }

  /**
   * Sends {@code query} (its id is replaced) and returns at once: several games can be in the
   * engine at the same time, so it always has turns to search while the caller rates the last game.
   * The answers to turns 0 to {@code lastTurn} come with the result, indexed by turn number; it
   * fails with {@link Rejected} when the engine refuses the game and with an {@link IOException}
   * when the engine stops. Answers are read on a thread of their own.
   */
  public Future<JSONObject[]> submit(JSONObject query, int lastTurn) throws IOException {
    return submit(query, lastTurn, () -> {});
  }

  /**
   * @param answered told of every turn that comes in, on the thread that reads the answers
   */
  public Future<JSONObject[]> submit(JSONObject query, int lastTurn, Runnable answered)
      throws IOException {
    synchronized (sending) {
      Pending p = new Pending(lastTurn, answered);
      String id;
      synchronized (pending) {
        if (goneWhy != null) throw new IOException(goneWhy);
        id = "r" + nextId++;
        pending.put(id, p);
        if (reader == null) reader = daemon("rating-engine-answers", this::readAnswers);
      }
      query.put("id", id);
      try {
        link.send(query.toString());
      } catch (IOException e) {
        synchronized (pending) {
          pending.remove(id);
        }
        throw e;
      }
      return p.done;
    }
  }

  /** {@link #submit} and wait for the answers. */
  public JSONObject[] analyze(JSONObject query, int lastTurn) throws IOException {
    return await(submit(query, lastTurn));
  }

  /** Waits for a game sent with {@link #submit}. */
  public static JSONObject[] await(Future<JSONObject[]> answers) throws IOException {
    try {
      return answers.get();
    } catch (ExecutionException e) {
      if (e.getCause() instanceof IOException io) throw io;
      throw new IOException(e.getCause());
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      throw new IOException("Interrupted while waiting for KataGo", e);
    }
  }

  private void readAnswers() {
    try {
      for (String line = link.receive(); line != null; line = link.receive()) {
        if (line.startsWith("{")) deliver(line);
      }
    } catch (IOException | RuntimeException e) {
      // the engine went away; everyone still waiting hears it below
    }
    String words = link.lastWords();
    List<Pending> waiting;
    synchronized (pending) {
      goneWhy = "KataGo stopped" + (words.isBlank() ? "" : ": " + words);
      waiting = new ArrayList<>(pending.values());
      pending.clear();
    }
    for (Pending p : waiting) p.done.completeExceptionally(new IOException(goneWhy));
  }

  private void deliver(String line) {
    JSONObject answer;
    try {
      answer = new JSONObject(line);
    } catch (JSONException e) {
      return;
    }
    String id = answer.optString("id");
    Pending p;
    boolean whole = false;
    synchronized (pending) {
      p = pending.get(id);
      if (p == null) return;
      if (answer.has("error")) {
        pending.remove(id);
      } else if (!answer.has("turnNumber")) {
        return; // a warning about the query
      } else {
        int turn = answer.getInt("turnNumber");
        if (turn < 0 || turn >= p.turns.length || p.turns[turn] != null) return;
        p.turns[turn] = answer;
        whole = --p.missing == 0;
        if (whole) pending.remove(id);
      }
    }
    if (answer.has("error")) {
      p.done.completeExceptionally(new Rejected("KataGo: " + answer.optString("error")));
      return;
    }
    p.answered.run();
    if (whole) p.done.complete(p.turns);
  }

  @Override
  public void close() {
    link.close();
  }
}
