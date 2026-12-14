package featurecat.lizzie.tsumego;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;
import java.util.function.LongConsumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Problems made ahead of time, kept as SGF files in a folder so they survive a restart: a click
 * takes a ready one at once, and a low-priority background thread makes the next ones. When none is
 * ready, {@link #makeNow} makes one on several threads and the first to finish wins.
 */
public final class ProblemPool {
  private static final Logger LOG = LoggerFactory.getLogger(ProblemPool.class);

  /** Stack for solver threads: the proof search recurses once per move of a line. */
  static final long SOLVER_STACK = 64L << 20;

  /** Makes one problem as SGF; null when {@code cancelled} turned true first. */
  public interface Maker {
    String make(BooleanSupplier cancelled, LongConsumer attemptDone);
  }

  private final Path dir;
  private final int target;
  private final Maker maker;
  private final AtomicBoolean closed = new AtomicBoolean();
  private final AtomicLong names = new AtomicLong(System.currentTimeMillis());
  private Thread filler;

  /**
   * @param dir folder for the ready problems (made when needed)
   * @param target how many ready problems the background thread keeps
   */
  public ProblemPool(Path dir, int target, Maker maker) {
    this.dir = dir;
    this.target = target;
    this.maker = maker;
  }

  /** How many problems are ready. */
  public synchronized int ready() {
    return files().size();
  }

  /** A ready problem's SGF, taken out of the pool; null when none is ready. */
  public synchronized String take() {
    for (Path f : files()) {
      try {
        String sgf = new String(Files.readAllBytes(f), StandardCharsets.UTF_8);
        Files.deleteIfExists(f);
        if (!sgf.trim().isEmpty()) {
          return sgf;
        }
      } catch (IOException e) {
        LOG.warn("Could not read the ready tsumego {}", f, e);
        try {
          Files.deleteIfExists(f);
        } catch (IOException ignored) {
          // Leave it; the next take tries the next file.
        }
      }
    }
    return null;
  }

  /** Starts the background thread unless it runs already; it stops once the pool is full. */
  public synchronized void refill() {
    if (closed.get() || (filler != null && filler.isAlive())) {
      return;
    }
    filler = new Thread(null, this::fill, "tsumego-pool", SOLVER_STACK);
    filler.setDaemon(true);
    filler.setPriority(Thread.MIN_PRIORITY);
    filler.start();
  }

  /** Stops the background thread soon. */
  public void close() {
    closed.set(true);
  }

  /** Waits up to {@code millis} for the background thread to end (for tests). */
  void awaitFiller(long millis) throws InterruptedException {
    Thread t;
    synchronized (this) {
      t = filler;
    }
    if (t != null) {
      t.join(millis);
    }
  }

  private void fill() {
    while (!closed.get() && ready() < target) {
      String sgf;
      try {
        sgf = maker.make(closed::get, n -> {});
      } catch (RuntimeException | StackOverflowError | OutOfMemoryError e) {
        LOG.warn("Making a tsumego in the background failed", e);
        return;
      }
      if (sgf != null) {
        add(sgf);
      }
    }
  }

  /** Puts a problem into the pool. */
  public synchronized void add(String sgf) {
    try {
      Files.createDirectories(dir);
      String name = "p" + names.incrementAndGet();
      Path tmp = dir.resolve(name + ".tmp");
      Files.write(tmp, sgf.getBytes(StandardCharsets.UTF_8));
      Files.move(tmp, dir.resolve(name + ".sgf"), StandardCopyOption.ATOMIC_MOVE);
    } catch (IOException e) {
      LOG.warn("Could not keep a ready tsumego in {}", dir, e);
    }
  }

  /**
   * Makes one problem now on {@code threads} threads; the first to finish wins and stops the
   * others. Blocks; null when {@code cancelled} turned true first. {@code attemptDone} is called
   * from the worker threads.
   */
  public String makeNow(int threads, BooleanSupplier cancelled, LongConsumer attemptDone)
      throws InterruptedException {
    AtomicReference<String> result = new AtomicReference<>();
    AtomicLong attempts = new AtomicLong();
    BooleanSupplier stop = () -> result.get() != null || cancelled.getAsBoolean();
    List<Thread> workers = new ArrayList<>();
    for (int i = 0; i < Math.max(1, threads); i++) {
      Thread t =
          new Thread(
              null,
              () -> {
                try {
                  String sgf =
                      maker.make(stop, n -> attemptDone.accept(attempts.incrementAndGet()));
                  if (sgf != null) {
                    result.compareAndSet(null, sgf);
                  }
                } catch (RuntimeException | StackOverflowError | OutOfMemoryError e) {
                  LOG.warn("Making a tsumego failed", e);
                }
              },
              "tsumego-maker-" + i,
              SOLVER_STACK);
      t.setDaemon(true);
      workers.add(t);
      t.start();
    }
    try {
      for (Thread t : workers) {
        t.join();
      }
    } catch (InterruptedException e) {
      result.compareAndSet(null, "");
      throw e;
    }
    String sgf = result.get();
    return sgf == null || sgf.isEmpty() ? null : sgf;
  }

  private List<Path> files() {
    List<Path> out = new ArrayList<>();
    if (!Files.isDirectory(dir)) {
      return out;
    }
    try (DirectoryStream<Path> stream = Files.newDirectoryStream(dir, "*.sgf")) {
      for (Path f : stream) {
        out.add(f);
      }
    } catch (IOException e) {
      LOG.warn("Could not list the ready tsumego in {}", dir, e);
    }
    Collections.sort(out);
    return out;
  }
}
