package featurecat.lizzie.tsumego;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.json.JSONObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Keeps hunting for big problems in the background while the app runs: mines shapes, checks them
 * with KataGo, and saves every problem found as an SGF file in its folder. One low-priority thread
 * owns the engine; {@link #start} and {@link #stop} may be called from any thread.
 *
 * <p>The folder holds {@code new/} (not opened yet), {@code seen/} (handed out), {@code stats.json}
 * (counts so far, for tuning on the user's machine) and {@code running} while the user wants the
 * hunt to come back when the app starts again.
 */
public final class HuntLibrary {
  private static final Logger LOG = LoggerFactory.getLogger(HuntLibrary.class);

  /** Games played per batch of mining. */
  static final int GAMES_PER_BATCH = 128;

  /**
   * Smallest room (empty points inside the wall) a sample must offer: of XIAO's 627 101weiqi 5d+
   * boards, 530 have one colour shut in, 193 of them with 15 or more empty points inside, 41 with
   * 20 or more; 18 keeps about the biggest sixth.
   */
  static final int MIN_ROOM = 18;

  /** File in the folder that says the hunt should resume when the app starts. */
  public static final String RESUME_MARK = "running";

  /** What the background thread reports. */
  public interface Listener {
    void progress(TrapHunt.Stats stats, int found, String error);
  }

  /** Starts the engine (a {@code katago analysis} process). */
  public interface EngineStarter {
    KataGoJudge start() throws IOException;
  }

  private final Path folder;
  private final EngineStarter starter;
  private final Function<TrapHunt.Found, String> writer;
  private final TrapHunt.Settings settings;
  private volatile Thread worker;
  private volatile boolean stopping;
  private volatile List<byte[]> samples = new ArrayList<>();
  private volatile boolean keepNearMisses;
  private List<byte[]> wallsFrom;
  private List<ShapeMiner.Start> walls;
  private final TrapHunt.Stats stats = new TrapHunt.Stats();

  public HuntLibrary(
      Path folder,
      EngineStarter starter,
      Function<TrapHunt.Found, String> writer,
      TrapHunt.Settings settings) {
    this.folder = folder;
    this.starter = starter;
    this.writer = writer;
    this.settings = settings;
  }

  /**
   * Sample problems whose walls the miner reuses; without any it plays in the creator's own
   * sketches. A running hunt switches to them at its next batch.
   */
  public void setSamples(List<byte[]> samples) {
    this.samples = new ArrayList<>(samples);
  }

  /**
   * Also saves the problems dropped only for a short main line, in {@code near/}, for checking that
   * rule (headless runs).
   */
  public void keepNearMisses(boolean keep) {
    keepNearMisses = keep;
  }

  /** Whether the hunt should start again by itself when the app starts. */
  public boolean resumeWanted() {
    return Files.exists(folder.resolve(RESUME_MARK));
  }

  /** Remembers whether the hunt should start again by itself when the app starts. */
  public void setResumeWanted(boolean wanted) {
    Path mark = folder.resolve(RESUME_MARK);
    try {
      if (wanted) {
        Files.createDirectories(folder);
        if (!Files.exists(mark)) {
          Files.createFile(mark);
        }
      } else {
        Files.deleteIfExists(mark);
      }
    } catch (IOException e) {
      LOG.warn("Could not update {}", mark, e);
    }
  }

  /** The walls of the samples set last (worker thread only). */
  List<ShapeMiner.Start> currentWalls(Random random) {
    List<byte[]> now = samples;
    if (now != wallsFrom) {
      wallsFrom = now;
      walls = ShapeMiner.walls(now, MIN_ROOM);
      if (walls.isEmpty()) {
        walls = sketchedWalls(random);
      }
    }
    return walls;
  }

  public boolean running() {
    return worker != null;
  }

  /** Starts hunting unless already running. */
  public synchronized void start(Listener listener) {
    if (worker != null) {
      return;
    }
    stopping = false;
    Thread t = new Thread(() -> run(listener), "tsumego-hunt");
    t.setDaemon(true);
    t.setPriority(Thread.MIN_PRIORITY);
    worker = t;
    t.start();
  }

  /** Asks the thread to stop after the current batch step; the engine is closed then. */
  public synchronized void stop() {
    stopping = true;
    Thread t = worker;
    if (t != null) {
      t.interrupt();
    }
  }

  /** Problems not opened yet, oldest first. */
  public List<Path> fresh() {
    Path dir = folder.resolve("new");
    if (!Files.isDirectory(dir)) {
      return new ArrayList<>();
    }
    try (Stream<Path> files = Files.list(dir)) {
      return files
          .filter(p -> p.getFileName().toString().endsWith(".sgf"))
          .sorted()
          .collect(Collectors.toList());
    } catch (IOException e) {
      LOG.warn("Could not list {}", dir, e);
      return new ArrayList<>();
    }
  }

  /** Moves the oldest new problem to {@code seen/} and returns its new path, or null. */
  public Path takeNext() throws IOException {
    List<Path> fresh = fresh();
    if (fresh.isEmpty()) {
      return null;
    }
    Path seen = folder.resolve("seen");
    Files.createDirectories(seen);
    Path target = seen.resolve(fresh.get(0).getFileName());
    return Files.move(fresh.get(0), target);
  }

  /** Walls of the creator's own corner sketches, for when no samples are loaded. */
  static List<ShapeMiner.Start> sketchedWalls(Random random) {
    List<byte[]> sketches = new ArrayList<>();
    for (int i = 0; i < 5000 && sketches.size() < 300; i++) {
      byte[] s =
          CornerSeed.next(
              random, random.nextBoolean() ? TsumegoPosition.BLACK : TsumegoPosition.WHITE);
      if (s != null) {
        sketches.add(s);
      }
    }
    return ShapeMiner.walls(sketches, 8);
  }

  private void run(Listener listener) {
    String error = null;
    int found = 0;
    try (KataGoJudge engine = starter.start()) {
      Random random = new Random();
      ShapeMiner miner = new ShapeMiner(engine, random);
      TrapHunt hunt = new TrapHunt(engine, settings, random);
      if (keepNearMisses) {
        hunt.onNearMiss(
            f -> {
              try {
                save(f, "near");
              } catch (IOException e) {
                LOG.warn("Could not save a near miss", e);
              }
            });
      }
      listener.progress(stats.copy(), found, null);
      while (!stopping) {
        List<ShapeMiner.Position> positions = miner.mine(currentWalls(random), GAMES_PER_BATCH);
        if (stopping) {
          break;
        }
        for (TrapHunt.Found f : hunt.hunt(positions, stats)) {
          save(f, "new");
          found++;
        }
        saveStats();
        listener.progress(stats.copy(), found, null);
      }
    } catch (IOException e) {
      if (!stopping) {
        LOG.warn("Tsumego hunt stopped", e);
        error = e.getLocalizedMessage();
      }
    } catch (RuntimeException e) {
      LOG.warn("Tsumego hunt failed", e);
      error = e.toString();
    } finally {
      synchronized (this) {
        worker = null;
      }
      listener.progress(stats.copy(), found, error == null ? "" : error);
    }
  }

  private synchronized void save(TrapHunt.Found f, String where) throws IOException {
    Path dir = folder.resolve(where);
    Files.createDirectories(dir);
    String name = "hunt-" + System.currentTimeMillis();
    Path file = dir.resolve(name + ".sgf");
    for (int i = 2; Files.exists(file); i++) {
      file = dir.resolve(name + "-" + i + ".sgf");
    }
    Files.write(file, writer.apply(f).getBytes(StandardCharsets.UTF_8));
  }

  private void saveStats() {
    JSONObject o =
        new JSONObject()
            .put("positions", stats.positions)
            .put("traps", stats.traps)
            .put("unsettled", stats.unsettled)
            .put("hiddenAnswer", stats.hiddenAnswer)
            .put("unique", stats.unique)
            .put("uniqueAfterEdits", stats.uniqueAfterEdits)
            .put("confirmed", stats.confirmed)
            .put("visits", settings.visits);
    try {
      Files.createDirectories(folder);
      Files.write(folder.resolve("stats.json"), o.toString(2).getBytes(StandardCharsets.UTF_8));
    } catch (IOException e) {
      LOG.warn("Could not save the hunt's counts in {}", folder, e);
    }
  }
}
