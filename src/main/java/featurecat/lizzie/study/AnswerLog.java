package featurecat.lizzie.study;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.json.JSONException;
import org.json.JSONObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Every answer the player ever gave in a drill, one JSON object per line and only ever added to.
 * What a drill shows about progress is counted from here, so nothing can be claimed that did not
 * happen. Read once at the start; written by one thread.
 */
public final class AnswerLog implements AutoCloseable {
  /**
   * One answer.
   *
   * @param kind which drill, such as "read"
   * @param position the position's key, the same whichever way the board is turned
   * @param answer what the player said
   * @param right what KataGo or the rules say
   * @param level how hard the question was, in the drill's own steps
   * @param off how far off it was, in the drill's own measure; 0 when it was right
   * @param network the network that judged, or "" when the rules did
   * @param visits how long it looked
   * @param game the game the position is from
   * @param millis how long the player took
   */
  public record Answer(
      Instant at,
      String kind,
      String position,
      String answer,
      String right,
      boolean ok,
      int level,
      double off,
      String network,
      int visits,
      String game,
      long millis) {

    JSONObject json() {
      return new JSONObject()
          .put("at", at.toString())
          .put("kind", kind)
          .put("position", position)
          .put("answer", answer)
          .put("right", right)
          .put("ok", ok)
          .put("level", level)
          .put("off", Double.isFinite(off) ? off : 0)
          .put("network", network)
          .put("visits", visits)
          .put("game", game)
          .put("ms", millis);
    }

    static Answer read(String line) {
      JSONObject json = new JSONObject(line);
      return new Answer(
          Instant.parse(json.getString("at")),
          json.getString("kind"),
          json.optString("position"),
          json.optString("answer"),
          json.optString("right"),
          json.getBoolean("ok"),
          json.optInt("level"),
          json.optDouble("off", 0),
          json.optString("network"),
          json.optInt("visits"),
          json.optString("game"),
          json.optLong("ms"));
    }
  }

  private static final Logger LOG = LoggerFactory.getLogger(AnswerLog.class);

  private final Path file;
  private final Runnable added;
  private final List<Answer> answers = new ArrayList<>();
  private final ExecutorService writer =
      Executors.newSingleThreadExecutor(
          r -> {
            Thread t = new Thread(r, "study-answers");
            t.setDaemon(true);
            return t;
          });

  public AnswerLog(Path file) {
    this(file, () -> {});
  }

  /**
   * @param added told of every new answer, on the thread that gives it
   */
  public AnswerLog(Path file, Runnable added) {
    this.file = file;
    this.added = added;
    answers.addAll(read(file));
  }

  /** The answers in {@code file}, the oldest first, for whoever only wants to look. */
  public static List<Answer> read(Path file) {
    List<Answer> answers = new ArrayList<>();
    if (!Files.exists(file)) return answers;
    try {
      for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
        if (line.isBlank()) continue;
        try {
          answers.add(Answer.read(line));
        } catch (JSONException | java.time.DateTimeException e) {
          LOG.warn("Skipped an answer that cannot be read", e); // such as a line cut off by a crash
        }
      }
    } catch (IOException e) {
      LOG.warn("The answers in {} could not be read", file, e);
    }
    return answers;
  }

  public synchronized void add(Answer answer) {
    answers.add(answer);
    added.run();
    if (writer.isShutdown()) return;
    writer.execute(
        () -> {
          try {
            Files.createDirectories(file.toAbsolutePath().getParent());
            Files.writeString(
                file,
                answer.json() + "\n",
                StandardCharsets.UTF_8,
                StandardOpenOption.CREATE,
                StandardOpenOption.APPEND);
          } catch (IOException e) {
            LOG.warn("An answer could not be saved", e);
          }
        });
  }

  /** The answers of one drill, the oldest first. */
  public synchronized List<Answer> of(String kind) {
    return answers.stream().filter(a -> a.kind().equals(kind)).toList();
  }

  public synchronized List<Answer> all() {
    return List.copyOf(answers);
  }

  /** Waits a moment for what is still being written. */
  @Override
  public void close() {
    writer.shutdown();
    try {
      writer.awaitTermination(2, TimeUnit.SECONDS);
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
    }
  }
}
