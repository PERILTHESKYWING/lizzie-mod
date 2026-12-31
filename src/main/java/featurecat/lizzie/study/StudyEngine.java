package featurecat.lizzie.study;

import java.time.Duration;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Function;
import org.json.JSONObject;

/**
 * The analysis engine every study feature shares: KataGo with the human network next to its own. It
 * starts at the first question, answers several at once, and stops after a while without questions
 * so it does not hold the graphics card. The engine on the board is never touched.
 */
public final class StudyEngine implements AutoCloseable {
  /** KataGo makes no sense of a question, such as a record with a move that is not allowed. */
  public static final class Refused extends java.io.IOException {
    private static final long serialVersionUID = 1L;

    Refused(String why) {
      super("KataGo: " + why);
    }
  }

  /** A running engine. */
  public interface Link extends AutoCloseable {
    JSONObject request(JSONObject query, Duration timeout) throws Exception;

    @Override
    void close();
  }

  /** Starts the engine; its exception's message is shown to the player. */
  @FunctionalInterface
  public interface Starter {
    Link start() throws Exception;
  }

  /** The questions of one feature, dropped together when it closes or moves on. */
  public static class Job {
    private volatile boolean cancelled;

    public void cancel() {
      cancelled = true;
    }

    public boolean isCancelled() {
      return cancelled;
    }
  }

  static final int AT_ONCE = 12;
  private static final Duration TIMEOUT = Duration.ofMinutes(3);
  private static final Duration IDLE = Duration.ofMinutes(4);

  private final Starter starter;
  private final Duration idle;
  private final AtomicLong nextId = new AtomicLong();
  private final ExecutorService askers = Executors.newFixedThreadPool(AT_ONCE, daemon("study"));
  private final ScheduledExecutorService keeper =
      Executors.newSingleThreadScheduledExecutor(daemon("study-idle"));

  /** Held while the engine starts, so asking never waits for it. */
  private final Object starting = new Object();

  // guarded by this
  private Link link;
  private long answers;
  private int waiting;
  private ScheduledFuture<?> stop;
  private boolean closed;

  public StudyEngine(Starter starter) {
    this(starter, IDLE);
  }

  StudyEngine(Starter starter, Duration idle) {
    this.starter = starter;
    this.idle = idle;
  }

  private static java.util.concurrent.ThreadFactory daemon(String name) {
    return r -> {
      Thread t = new Thread(r, name);
      t.setDaemon(true);
      return t;
    };
  }

  /**
   * A search of {@code position} that says how far the other moves are behind the best one. Where
   * that one is so much better that nothing else was tried, the others are searched without it.
   */
  public CompletableFuture<StudyAnswer> compare(StudyQuery position, int visits, Job job) {
    return ask(position.visits(visits), job)
        .thenCompose(
            answer -> {
              boolean compared = answer.moves().stream().skip(1).anyMatch(m -> m.visits() > 1);
              if (compared || answer.moves().isEmpty()) {
                return CompletableFuture.completedFuture(answer);
              }
              String best = answer.moves().get(0).move();
              return ask(position.without(best).visits(Math.max(10, visits / 4)), job)
                  .thenApply(answer::and);
            });
  }

  /**
   * Asks {@code query}. The answer comes on one of this engine's threads; it fails with the
   * engine's own message when the engine cannot start or refuses, and with a {@link
   * CancellationException} when {@code job} was cancelled first.
   */
  public CompletableFuture<StudyAnswer> ask(StudyQuery query, Job job) {
    return ask(query, job, StudyAnswer::parse);
  }

  /** As {@link #ask(StudyQuery, Job)}, with KataGo's answer as it came. */
  public CompletableFuture<JSONObject> askRaw(StudyQuery query, Job job) {
    return ask(query, job, reply -> reply);
  }

  private <T> CompletableFuture<T> ask(StudyQuery query, Job job, Function<JSONObject, T> reader) {
    CompletableFuture<T> done = new CompletableFuture<>();
    synchronized (this) {
      if (closed) {
        done.cancel(false);
        return done;
      }
      waiting++;
      if (stop != null) stop.cancel(false);
      stop = null;
      askers.execute(() -> answer(query, job, reader, done));
    }
    return done;
  }

  private <T> void answer(
      StudyQuery query, Job job, Function<JSONObject, T> reader, CompletableFuture<T> done) {
    T answer = null;
    Throwable failure = null;
    Link running = null;
    long before = 0;
    try {
      if (job.isCancelled()) throw new CancellationException();
      running = running();
      before = answers();
      if (job.isCancelled()) throw new CancellationException();
      JSONObject reply =
          running.request(query.json().put("id", "study-" + nextId.incrementAndGet()), TIMEOUT);
      answered();
      if (reply.has("error")) throw new Refused(reply.optString("error"));
      if (job.isCancelled()) throw new CancellationException();
      answer = reader.apply(reply);
    } catch (TimeoutException e) {
      failure = e;
      dropIfDead(running, before);
    } catch (Exception e) {
      failure = e;
    } finally {
      settled();
    }
    if (failure == null) done.complete(answer);
    else done.completeExceptionally(failure);
  }

  private Link running() throws Exception {
    synchronized (starting) {
      synchronized (this) {
        if (closed) throw new CancellationException();
        if (link != null) return link;
      }
      Link started = starter.start();
      synchronized (this) {
        if (!closed) return link = started;
      }
      started.close();
      throw new CancellationException();
    }
  }

  private synchronized long answers() {
    return answers;
  }

  private synchronized void answered() {
    answers++;
  }

  /**
   * KataGo can break without ending. An engine that answered nobody in all the time one question
   * waited is taken for such a one, and the next question starts another.
   */
  private void dropIfDead(Link asked, long before) {
    synchronized (this) {
      if (link != asked || answers != before) return;
      link = null;
    }
    asked.close();
  }

  private synchronized void settled() {
    if (--waiting == 0 && !closed && link != null) {
      stop = keeper.schedule(this::stopIdle, idle.toMillis(), TimeUnit.MILLISECONDS);
    }
  }

  private void stopIdle() {
    Link idleLink;
    synchronized (this) {
      if (waiting > 0 || link == null) return;
      idleLink = link;
      link = null;
    }
    idleLink.close();
  }

  /** Lets the next question start the engine anew, such as with a network downloaded since. */
  public void restart() {
    Link running;
    synchronized (this) {
      running = link;
      link = null;
    }
    if (running != null) running.close();
  }

  synchronized boolean isRunning() {
    return link != null;
  }

  @Override
  public void close() {
    Link running;
    synchronized (this) {
      if (closed) return;
      closed = true;
      running = link;
      link = null;
    }
    askers.shutdownNow();
    keeper.shutdownNow();
    if (running != null) running.close();
  }
}
