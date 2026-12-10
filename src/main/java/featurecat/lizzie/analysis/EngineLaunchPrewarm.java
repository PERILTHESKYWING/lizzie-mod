package featurecat.lizzie.analysis;

import featurecat.lizzie.analysis.remote.RemoteComputeConfig;
import featurecat.lizzie.logging.LogCategories;
import featurecat.lizzie.util.EngineThreadPolicy;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.Function;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Starts the engine that start-up is going to load while the main window is still being built, so
 * that KataGo loads its network in parallel instead of after the window is shown.
 *
 * <p>Every local engine launch is remembered (command, working folder and the environment changes
 * LizzieYzy made), keyed by the engine command from the settings. On the next start {@link
 * #prewarm} launches the remembered process for the engine that will be loaded by itself. When
 * {@link Leelaz} reaches its own launch it calls {@link #startOrAdopt}: if what it is about to
 * start is exactly what was pre-started, and that process is still running, it takes it over;
 * otherwise the pre-started process is ended first and the engine starts as before. A pre-started
 * process nobody takes over is ended after {@link #EXPIRE_MILLIS} and when the app exits.
 *
 * <p>Encrypted, SSH and remote engine commands are never remembered or pre-started.
 */
public final class EngineLaunchPrewarm {
  private static final Logger LOG = LoggerFactory.getLogger(LogCategories.ENGINE);
  static final String FILE_NAME = "engine-launch.json";
  static final long EXPIRE_MILLIS = 30_000;
  static final int MAX_ENTRIES = 8;

  /** What a launch is: argv, working folder and the environment changes against this process. */
  record LaunchSpec(
      List<String> command, String directory, Map<String, String> setEnv, List<String> unsetEnv) {
    LaunchSpec {
      command = List.copyOf(command);
      directory = directory == null ? "" : directory;
      setEnv = new TreeMap<>(setEnv);
      unsetEnv = unsetEnv.stream().sorted().toList();
    }

    static LaunchSpec of(ProcessBuilder builder, Map<String, String> baseEnv) {
      Map<String, String> env = builder.environment();
      Map<String, String> set = new TreeMap<>();
      for (Map.Entry<String, String> e : env.entrySet()) {
        if (!Objects.equals(baseEnv.get(e.getKey()), e.getValue()))
          set.put(e.getKey(), e.getValue());
      }
      List<String> unset = new ArrayList<>();
      for (String key : baseEnv.keySet()) {
        if (!env.containsKey(key)) unset.add(key);
      }
      File dir = builder.directory();
      return new LaunchSpec(
          builder.command(), dir == null ? "" : dir.getAbsolutePath(), set, unset);
    }

    ProcessBuilder toBuilder() {
      ProcessBuilder builder = new ProcessBuilder(command);
      if (!directory.isEmpty()) builder.directory(new File(directory));
      Map<String, String> env = builder.environment();
      env.putAll(setEnv);
      for (String key : unsetEnv) env.remove(key);
      builder.redirectErrorStream(false);
      return builder;
    }

    JSONObject toJson(String source) {
      JSONObject json = new JSONObject();
      json.put("source", source);
      json.put("command", new JSONArray(command));
      json.put("directory", directory);
      json.put("setEnv", new JSONObject(setEnv));
      json.put("unsetEnv", new JSONArray(unsetEnv));
      return json;
    }

    static LaunchSpec fromJson(JSONObject json) {
      List<String> command = new ArrayList<>();
      JSONArray parts = json.getJSONArray("command");
      for (int i = 0; i < parts.length(); i++) command.add(parts.getString(i));
      Map<String, String> set = new TreeMap<>();
      JSONObject env = json.optJSONObject("setEnv");
      if (env != null) for (String key : env.keySet()) set.put(key, env.getString(key));
      List<String> unset = new ArrayList<>();
      JSONArray removed = json.optJSONArray("unsetEnv");
      if (removed != null)
        for (int i = 0; i < removed.length(); i++) unset.add(removed.getString(i));
      return new LaunchSpec(command, json.optString("directory", ""), set, unset);
    }
  }

  interface Starter {
    Process start(ProcessBuilder builder) throws IOException;
  }

  interface Scheduler {
    void schedule(long delayMillis, Runnable action);
  }

  /**
   * Launches only, nothing remembered: what tests and tools that never call {@link #install} get.
   */
  private static volatile EngineLaunchPrewarm shared =
      new EngineLaunchPrewarm(null, System.getenv(), ProcessBuilder::start, (d, a) -> {}, false);

  /**
   * Turns remembering and pre-starting on for this app session, with the launches kept in {@code
   * workDirectory}, and starts engines with unzipped network copies ({@link UnpackedNetworkCache}).
   * Called once by start-up; until then engines just start.
   */
  public static synchronized EngineLaunchPrewarm install(Path workDirectory) {
    if (shared.store == null && workDirectory != null) {
      shared =
          new EngineLaunchPrewarm(
              workDirectory.resolve(FILE_NAME),
              System.getenv(),
              ProcessBuilder::start,
              (delay, action) ->
                  CompletableFuture.delayedExecutor(delay, TimeUnit.MILLISECONDS).execute(action),
              true,
              UnpackedNetworkCache.install(workDirectory)::apply);
    }
    return shared;
  }

  private final Path store;
  private final Map<String, String> baseEnv;
  private final Starter starter;
  private final Scheduler scheduler;
  private final Function<ProcessBuilder, Consumer<Process>> beforeStart;
  private String prewarmedSource;
  private LaunchSpec prewarmedSpec;
  private Process prewarmed;
  private List<String> prewarmedCommand;
  private Consumer<Process> prewarmedStarted;

  EngineLaunchPrewarm(
      Path store,
      Map<String, String> baseEnv,
      Starter starter,
      Scheduler scheduler,
      boolean endOnExit) {
    this(store, baseEnv, starter, scheduler, endOnExit, builder -> process -> {});
  }

  /**
   * {@code beforeStart} may change a launch just before its process starts (pre-started or not) and
   * returns what is told about the process once the engine owns it, or when a matching pre-started
   * one ended by itself first. Launches are remembered and matched as the settings produced them.
   */
  EngineLaunchPrewarm(
      Path store,
      Map<String, String> baseEnv,
      Starter starter,
      Scheduler scheduler,
      boolean endOnExit,
      Function<ProcessBuilder, Consumer<Process>> beforeStart) {
    this.store = store;
    this.baseEnv = baseEnv;
    this.starter = starter;
    this.scheduler = scheduler;
    this.beforeStart = beforeStart;
    if (endOnExit) {
      Runtime.getRuntime()
          .addShutdownHook(new Thread(() -> discard("app exit"), "engine-prewarm-exit"));
    }
  }

  public static EngineLaunchPrewarm shared() {
    return shared;
  }

  /** Whether launches of this settings command may be remembered and pre-started. */
  static boolean eligible(String source) {
    if (source == null || source.isBlank()) return false;
    return !source.trim().startsWith("encryption||")
        && !EngineThreadPolicy.isExternalSshCommand(source)
        && !RemoteComputeConfig.isRemoteComputeEngineCommand(source);
  }

  /**
   * Pre-starts the remembered launch of {@code source}, the engine start-up is about to load, in
   * the background. Does nothing when it was never launched here or its program is gone.
   */
  public void prewarm(String source) {
    if (store == null || !eligible(source)) return;
    Thread thread = new Thread(() -> prewarmNow(source), "engine-prewarm");
    thread.setDaemon(true);
    thread.start();
  }

  synchronized boolean prewarmNow(String source) {
    if (prewarmed != null || !eligible(source)) return false;
    LaunchSpec spec = load().get(source);
    if (spec == null || spec.command.isEmpty()) return false;
    Path program = Path.of(spec.command.get(0));
    if (program.isAbsolute() && !Files.isRegularFile(program)) return false;
    try {
      ProcessBuilder builder = spec.toBuilder();
      Consumer<Process> started = beforeStart.apply(builder);
      Process process = starter.start(builder);
      prewarmed = process;
      prewarmedSource = source;
      prewarmedSpec = spec;
      prewarmedCommand = List.copyOf(builder.command());
      prewarmedStarted = started;
      LOG.info("engine prewarm started");
      scheduler.schedule(EXPIRE_MILLIS, () -> expire(process));
      return true;
    } catch (IOException | RuntimeException e) {
      LOG.info("engine prewarm could not start", e);
      return false;
    }
  }

  public Process startOrAdopt(String source, ProcessBuilder builder, boolean remember)
      throws IOException {
    return startOrAdopt(source, builder, remember, launch -> {});
  }

  /**
   * Starts {@code builder}, or takes over the pre-started process when it is the same launch and
   * still running. A pre-started process for this command that does not match is ended first, so
   * two engines never load at the same time. When {@code remember} is true the launch is stored for
   * the next start. {@code capture} sees the launch as it really starts (or started, when taken
   * over), just before the process is created.
   */
  public Process startOrAdopt(
      String source, ProcessBuilder builder, boolean remember, Consumer<ProcessBuilder> capture)
      throws IOException {
    LaunchSpec spec = LaunchSpec.of(builder, baseEnv);
    Process adopted = null;
    Consumer<Process> started = null;
    synchronized (this) {
      if (prewarmed != null && Objects.equals(prewarmedSource, source)) {
        if (spec.equals(prewarmedSpec) && prewarmed.isAlive()) {
          adopted = prewarmed;
          started = prewarmedStarted;
          builder.command(prewarmedCommand);
          LOG.info("engine prewarm adopted");
        } else {
          if (spec.equals(prewarmedSpec)) prewarmedStarted.accept(prewarmed); // ended by itself
          endProcess(prewarmed, "launch changed");
        }
        prewarmed = null;
        prewarmedSource = null;
        prewarmedSpec = null;
        prewarmedCommand = null;
        prewarmedStarted = null;
      }
    }
    if (adopted == null) started = beforeStart.apply(builder);
    capture.accept(builder);
    Process process = adopted != null ? adopted : starter.start(builder);
    started.accept(process);
    if (remember && eligible(source)) remember(source, spec);
    return process;
  }

  private synchronized void expire(Process process) {
    if (prewarmed == process) discard("not taken over in time");
  }

  synchronized void discard(String reason) {
    if (prewarmed == null) return;
    endProcess(prewarmed, reason);
    prewarmed = null;
    prewarmedSource = null;
    prewarmedSpec = null;
    prewarmedCommand = null;
    prewarmedStarted = null;
  }

  private static void endProcess(Process process, String reason) {
    LOG.info("engine prewarm ended: {}", reason);
    process.destroy();
    try {
      if (!process.waitFor(3, TimeUnit.SECONDS)) process.destroyForcibly();
    } catch (InterruptedException e) {
      process.destroyForcibly();
      Thread.currentThread().interrupt();
    }
  }

  synchronized boolean hasPrewarmed() {
    return prewarmed != null;
  }

  synchronized void remember(String source, LaunchSpec spec) {
    if (store == null) return;
    Map<String, LaunchSpec> entries = load();
    if (spec.equals(entries.get(source))) return;
    entries.remove(source);
    entries.put(source, spec);
    while (entries.size() > MAX_ENTRIES) entries.remove(entries.keySet().iterator().next());
    JSONArray array = new JSONArray();
    entries.forEach((key, value) -> array.put(value.toJson(key)));
    JSONObject root = new JSONObject();
    root.put("version", 1);
    root.put("entries", array);
    try {
      Files.createDirectories(store.toAbsolutePath().getParent());
      Path tmp = store.resolveSibling(store.getFileName() + ".tmp");
      Files.writeString(tmp, root.toString(1), StandardCharsets.UTF_8);
      Files.move(tmp, store, StandardCopyOption.REPLACE_EXISTING);
    } catch (IOException | RuntimeException e) {
      LOG.info("engine launch could not be remembered", e);
    }
  }

  /** The remembered launches, oldest first. */
  synchronized Map<String, LaunchSpec> load() {
    Map<String, LaunchSpec> entries = new LinkedHashMap<>();
    if (store == null || !Files.isRegularFile(store)) return entries;
    try {
      JSONObject root = new JSONObject(Files.readString(store, StandardCharsets.UTF_8));
      JSONArray array = root.optJSONArray("entries");
      if (array == null) return entries;
      for (int i = 0; i < array.length(); i++) {
        JSONObject entry = array.getJSONObject(i);
        String source = entry.optString("source", "");
        if (eligible(source)) entries.put(source, LaunchSpec.fromJson(entry));
      }
    } catch (IOException | JSONException e) {
      LOG.info("remembered engine launches could not be read", e);
    }
    return entries;
  }
}
