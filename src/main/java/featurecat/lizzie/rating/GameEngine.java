package featurecat.lizzie.rating;

import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.LinkedBlockingQueue;
import org.json.JSONObject;

/**
 * A KataGo analysis engine ({@code katago analysis}) asked about whole games: one query names every
 * turn of a game, and the engine searches the turns side by side and answers each on its own line.
 * One caller at a time.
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
  private long nextId;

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

  private static void daemon(String name, Runnable body) {
    Thread t = new Thread(body, name);
    t.setDaemon(true);
    t.start();
  }

  /**
   * Sends {@code query} (its id is replaced) and waits for the answers to turns 0 to {@code
   * lastTurn}.
   *
   * @return each turn's answer, indexed by turn number
   * @throws Rejected when the engine refuses the game
   * @throws IOException when the engine stops
   */
  public JSONObject[] analyze(JSONObject query, int lastTurn) throws IOException {
    String id = "r" + nextId++;
    query.put("id", id);
    link.send(query.toString());
    JSONObject[] turns = new JSONObject[lastTurn + 1];
    int missing = turns.length;
    while (missing > 0) {
      String line = link.receive();
      if (line == null) {
        String words = link.lastWords();
        throw new IOException("KataGo stopped" + (words.isBlank() ? "" : ": " + words));
      }
      if (!line.startsWith("{")) continue;
      JSONObject answer = new JSONObject(line);
      if (!id.equals(answer.optString("id"))) continue;
      if (answer.has("error")) throw new Rejected("KataGo: " + answer.optString("error"));
      if (!answer.has("turnNumber")) continue; // a warning about the query
      int turn = answer.getInt("turnNumber");
      if (turn >= 0 && turn <= lastTurn && turns[turn] == null) {
        turns[turn] = answer;
        missing--;
      }
    }
    return turns;
  }

  @Override
  public void close() {
    link.close();
  }
}
