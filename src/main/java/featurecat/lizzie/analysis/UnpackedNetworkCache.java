package featurecat.lizzie.analysis;

import featurecat.lizzie.logging.LogCategories;
import featurecat.lizzie.util.CommandLaunchHelper;
import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.FileTime;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.function.LongSupplier;
import java.util.zip.CRC32;
import java.util.zip.GZIPInputStream;
import org.json.JSONException;
import org.json.JSONObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Keeps an unzipped copy of the KataGo networks ({@code .bin.gz}) that engines are started with,
 * and points KataGo at the copy, so it does not inflate the whole network again at every start
 * (about 0.6 s of a 3.1 s start for an 18-block network on the CPU backend; more for larger
 * networks).
 *
 * <p>A launch only uses a copy that is already complete: the first start of a network is unchanged
 * and queues the copy, which is written later on a low-priority background thread, to a temporary
 * name that is renamed when the gzip checksum passed. Before a launch uses a copy, its length and
 * CRC-32 are checked against the gzip trailer of its network (the CRC once per session, about 20 ms
 * for 100 MB), the same check KataGo makes when it unzips. A copy is named after the network's
 * path, size and time, so an updated network never uses an old copy. Launchers such as {@code .bat}
 * or {@code .sh} wrappers are left alone, since the model path may not be theirs to change. When a
 * process started with a copy ends with an error within {@link #START_FAILURE_MILLIS}, that program
 * starts with its zipped networks for the rest of the session.
 *
 * <p>Only engines whose {@code version} output names the CUDA, OpenCL or Eigen backend use copies.
 * TensorRT ties its plan cache to the SHA-256 of the network file, which differs for the unzipped
 * bytes, so a copy would make it rebuild the plan (minutes); other backends are left alone because
 * their caches are not known.
 */
public final class UnpackedNetworkCache {
  private static final Logger LOG = LoggerFactory.getLogger(LogCategories.ENGINE);
  static final String DIRECTORY = "network-cache";
  static final String BACKENDS_FILE = "backends.json";
  static final long START_DELAY_MILLIS = 30_000;
  static final int MAX_COPIES = 4;
  static final long MAX_TOTAL_BYTES = 2L * 1024 * 1024 * 1024;
  static final long SPARE_BYTES = 512L * 1024 * 1024;
  static final long START_FAILURE_MILLIS = 10_000;
  private static final Consumer<Process> NOTHING_TO_WATCH = process -> {};
  private static final Set<String> USABLE_BACKENDS = Set.of("cuda", "opencl", "eigen");

  interface VersionProbe {
    /** The output of {@code program version}, started like {@code like}; empty when it failed. */
    String versionOutput(Path program, ProcessBuilder like);
  }

  interface Scheduler {
    void schedule(long delayMillis, Runnable action);
  }

  private static volatile UnpackedNetworkCache shared =
      new UnpackedNetworkCache(null, (program, like) -> "", (delay, action) -> {}, () -> 0);

  /**
   * Turns copies on for this app session, kept under {@code workDirectory}. Called once by
   * start-up; until then engines start with their networks as configured.
   */
  public static synchronized UnpackedNetworkCache install(Path workDirectory) {
    if (shared.directory == null && workDirectory != null) {
      ExecutorService worker =
          Executors.newSingleThreadExecutor(
              runnable -> {
                Thread thread = new Thread(runnable, "network-unpack");
                thread.setDaemon(true);
                thread.setPriority(Thread.MIN_PRIORITY);
                return thread;
              });
      shared =
          new UnpackedNetworkCache(
              workDirectory.toAbsolutePath().normalize().resolve(DIRECTORY),
              UnpackedNetworkCache::runVersion,
              (delay, action) ->
                  CompletableFuture.delayedExecutor(delay, TimeUnit.MILLISECONDS, worker)
                      .execute(action),
              () -> System.nanoTime() / 1_000_000);
    }
    return shared;
  }

  public static UnpackedNetworkCache shared() {
    return shared;
  }

  private final Path directory;
  private final VersionProbe versionProbe;
  private final Scheduler scheduler;
  private final LongSupplier clockMillis;
  private final Set<Path> queued = new HashSet<>();
  private final Set<Path> verified = ConcurrentHashMap.newKeySet();
  private final Set<String> failedPrograms = ConcurrentHashMap.newKeySet();
  private final Set<String> silentPrograms = ConcurrentHashMap.newKeySet();
  private final Set<Process> watched = ConcurrentHashMap.newKeySet();

  UnpackedNetworkCache(
      Path directory, VersionProbe versionProbe, Scheduler scheduler, LongSupplier clockMillis) {
    this.directory = directory;
    this.versionProbe = versionProbe;
    this.scheduler = scheduler;
    this.clockMillis = clockMillis;
  }

  /**
   * Points the KataGo launch in {@code builder} at complete unzipped copies of its networks, and
   * queues copies that do not exist yet. Leaves every other launch alone, and never throws.
   *
   * @return where to hand the process once it started: when one started with a copy ends with an
   *     error within {@link #START_FAILURE_MILLIS}, its program starts with the zipped networks for
   *     the rest of the session, so the next start works even if the copy was the problem.
   */
  public Consumer<Process> apply(ProcessBuilder builder) {
    if (directory == null) return NOTHING_TO_WATCH;
    try {
      List<String> command = List.copyOf(builder.command());
      List<String> rewritten = rewrite(command, builder);
      if (rewritten.equals(command)) return NOTHING_TO_WATCH;
      builder.command(rewritten);
      long startedAt = clockMillis.getAsLong();
      return process -> {
        watched.add(process);
        if (process.isAlive()) process.onExit().thenAccept(p -> ended(p, command, startedAt));
        else ended(process, command, startedAt);
      };
    } catch (RuntimeException e) {
      LOG.info("unzipped network copies skipped", e);
      return NOTHING_TO_WATCH;
    }
  }

  /**
   * Says that Lizzie itself ends {@code process} now, so its exit code (an error for a killed
   * process) says nothing about the copy it was started with. Returns the process.
   */
  public Process stopping(Process process) {
    watched.remove(process);
    return process;
  }

  private void ended(Process process, List<String> command, long startedAt) {
    if (!watched.remove(process)) return;
    long after = clockMillis.getAsLong() - startedAt;
    int exit = process.exitValue();
    if (exit != 0 && after < START_FAILURE_MILLIS && failedPrograms.add(command.get(0))) {
      LOG.warn(
          "engine ended {} ms after starting with an unzipped network (exit code {}); it starts"
              + " with its zipped network for the rest of this session",
          after,
          exit);
    }
  }

  List<String> rewrite(List<String> command, ProcessBuilder builder) {
    if (command.size() < 3 || failedPrograms.contains(command.get(0))) return command;
    Path program = Path.of(command.get(0));
    String name = program.getFileName() == null ? "" : program.getFileName().toString();
    if (!name.toLowerCase(Locale.ROOT).contains("katago")
        || CommandLaunchHelper.isIndirectLauncher(command.get(0))) return command;
    Path workingDir =
        builder.directory() == null ? Path.of("").toAbsolutePath() : builder.directory().toPath();
    program = resolve(workingDir, program);
    if (!Files.isRegularFile(program)) return command;
    List<String> result = new ArrayList<>(command);
    String backend = null;
    boolean backendRead = false;
    for (int i = 1; i + 1 < result.size(); i++) {
      String flag = result.get(i);
      if (!flag.equals("-model") && !flag.equals("-human-model")) continue;
      String value = result.get(i + 1);
      if (!value.toLowerCase(Locale.ROOT).endsWith(".bin.gz")) continue;
      Path network = resolve(workingDir, Path.of(value));
      if (!Files.isRegularFile(network)) continue;
      if (!backendRead) {
        backend = knownBackend(program);
        backendRead = true;
      }
      if (backend != null && !USABLE_BACKENDS.contains(backend)) return command;
      Path copy = copyFor(network);
      String argument = copy == null ? null : argumentFor(copy, workingDir);
      if (argument == null) continue;
      if (backend != null && isComplete(copy, network)) {
        result.set(i + 1, argument);
        touch(copy);
        LOG.info("engine starts with unzipped network {} for {}", argument, network.getFileName());
      } else {
        queue(program, builder, network, copy);
      }
    }
    return result;
  }

  /**
   * How the copy is named on the command line: relative to the engine's folder, and only when the
   * text is plain ASCII, since KataGo on Windows reads its arguments in the ANSI code page and
   * could not open a path with other characters (a user folder name often has them; the relative
   * path leaves the shared part out). When the engine's folder is reached through a link, the
   * copy's absolute path is used: Linux and macOS resolve {@code ..} from the folder the link
   * points to, Windows from the link's own path. Null when it cannot be named safely.
   */
  static String argumentFor(Path copy, Path workingDir) {
    String argument;
    try {
      Path to = realPath(copy);
      Path from = workingDir.toAbsolutePath().normalize();
      try {
        argument = realPath(from).equals(from) ? from.relativize(to).toString() : to.toString();
      } catch (IllegalArgumentException e) {
        argument = to.toString(); // another drive
      }
    } catch (IOException e) {
      return null;
    }
    if (argument.isEmpty()) return null;
    for (int i = 0; i < argument.length(); i++) {
      if (argument.charAt(i) > 0x7E || argument.charAt(i) < 0x20) return null;
    }
    return argument;
  }

  /** The real path of {@code path}, or of its nearest existing folder joined with the rest. */
  static Path realPath(Path path) throws IOException {
    Path absolute = path.toAbsolutePath().normalize();
    Path existing = absolute;
    while (existing != null && !Files.exists(existing)) existing = existing.getParent();
    if (existing == null) return absolute;
    return existing.toRealPath().resolve(existing.relativize(absolute));
  }

  private static Path resolve(Path workingDir, Path path) {
    return (path.isAbsolute() ? path : workingDir.resolve(path)).toAbsolutePath().normalize();
  }

  /** Where the unzipped copy of {@code network} goes, named after its path, size and time. */
  Path copyFor(Path network) {
    try {
      network = network.toRealPath();
      String key =
          network.toString() + "|" + Files.size(network) + "|" + Files.getLastModifiedTime(network);
      String base = network.getFileName().toString();
      base =
          base.substring(0, base.length() - ".bin.gz".length()).replaceAll("[^A-Za-z0-9._-]", "_");
      if (base.length() > 80) base = base.substring(0, 80);
      return directory.resolve(base + "-" + sha256Hex(key).substring(0, 16) + ".bin");
    } catch (IOException e) {
      return null;
    }
  }

  /**
   * A copy is complete when its length and CRC-32 match the gzip trailer of its network. The CRC is
   * read once per session for each copy.
   */
  boolean isComplete(Path copy, Path network) {
    try {
      if (!Files.isRegularFile(copy)) return false;
      long[] trailer = trailer(network);
      if (trailer == null || (Files.size(copy) & 0xFFFFFFFFL) != trailer[1]) return false;
      if (verified.contains(copy)) return true;
      if (crc32(copy) != trailer[0]) return false;
      verified.add(copy);
      return true;
    } catch (IOException e) {
      return false;
    }
  }

  /** The CRC-32 and the uncompressed size modulo 2^32 from the gzip trailer, or null. */
  static long[] trailer(Path gzip) throws IOException {
    try (RandomAccessFile file = new RandomAccessFile(gzip.toFile(), "r")) {
      if (file.length() < 18) return null;
      file.seek(file.length() - 8);
      byte[] b = new byte[8];
      file.readFully(b);
      return new long[] {littleEndian(b, 0), littleEndian(b, 4)};
    }
  }

  private static long littleEndian(byte[] b, int at) {
    return (b[at] & 0xFFL)
        | (b[at + 1] & 0xFFL) << 8
        | (b[at + 2] & 0xFFL) << 16
        | (b[at + 3] & 0xFFL) << 24;
  }

  static long crc32(Path file) throws IOException {
    CRC32 crc = new CRC32();
    try (FileChannel channel = FileChannel.open(file)) {
      ByteBuffer buffer = ByteBuffer.allocateDirect(1 << 20);
      while (channel.read(buffer) > 0) {
        buffer.flip();
        crc.update(buffer);
        buffer.clear();
      }
    }
    return crc.getValue();
  }

  private static void touch(Path copy) {
    try {
      Files.setLastModifiedTime(copy, FileTime.fromMillis(System.currentTimeMillis()));
    } catch (IOException ignored) {
      // Only the pruning order depends on it.
    }
  }

  private synchronized void queue(Path program, ProcessBuilder like, Path network, Path copy) {
    if (!queued.add(copy)) return;
    ProcessBuilder probeLike = new ProcessBuilder(like.command());
    probeLike.directory(like.directory());
    probeLike.environment().clear();
    probeLike.environment().putAll(like.environment());
    scheduler.schedule(
        START_DELAY_MILLIS,
        () -> {
          try {
            String backend = knownBackend(program);
            if (backend == null) backend = probeBackend(program, probeLike);
            if (USABLE_BACKENDS.contains(backend) && !isComplete(copy, network)) {
              verified.remove(copy);
              unpack(network, copy);
              prune(copy);
            }
          } catch (IOException | RuntimeException e) {
            LOG.info("network could not be unzipped for faster engine starts", e);
          } finally {
            synchronized (this) {
              queued.remove(copy);
            }
          }
        });
  }

  /** Writes the unzipped bytes of {@code network} to {@code copy}, or leaves nothing behind. */
  void unpack(Path network, Path copy) throws IOException {
    Files.createDirectories(directory);
    long[] trailer = trailer(network);
    if (trailer == null) return;
    long expected = trailer[1];
    if (Files.getFileStore(directory).getUsableSpace() < expected + SPARE_BYTES) {
      LOG.info("network not unzipped: not enough free disk space");
      return;
    }
    Path tmp = Files.createTempFile(directory, copy.getFileName().toString(), ".tmp");
    try {
      long written;
      try (InputStream in =
          new GZIPInputStream(
              new BufferedInputStream(Files.newInputStream(network), 1 << 20), 1 << 16)) {
        written = Files.copy(in, tmp, StandardCopyOption.REPLACE_EXISTING);
      }
      if ((written & 0xFFFFFFFFL) != expected) throw new IOException("unexpected unzipped size");
      try {
        Files.move(tmp, copy, StandardCopyOption.ATOMIC_MOVE);
      } catch (IOException e) {
        Files.move(tmp, copy, StandardCopyOption.REPLACE_EXISTING);
      }
      verified.add(copy); // GZIPInputStream checked the CRC
      LOG.info("network unzipped for faster engine starts: {}", copy.getFileName());
    } finally {
      Files.deleteIfExists(tmp);
    }
  }

  /**
   * Keeps {@code keep} and the most recently used other copies, at most {@link #MAX_COPIES} files
   * and {@link #MAX_TOTAL_BYTES} in all, and removes temporary files left by an interrupted run.
   */
  void prune(Path keep) {
    List<Path> copies = new ArrayList<>();
    long staleBefore = System.currentTimeMillis() - TimeUnit.HOURS.toMillis(1);
    try (DirectoryStream<Path> files = Files.newDirectoryStream(directory)) {
      for (Path file : files) {
        String name = file.getFileName().toString();
        if (name.endsWith(".bin") && !file.equals(keep)) copies.add(file);
        else if (name.endsWith(".tmp") && modified(file).toMillis() < staleBefore) {
          deleteQuietly(file);
        }
      }
    } catch (IOException e) {
      return;
    }
    Map<Path, FileTime> times = new HashMap<>();
    for (Path copy : copies) times.put(copy, modified(copy)); // a touch while sorting is harmless
    copies.sort(Comparator.comparing(times::get).reversed());
    long total = sizeOf(keep);
    int count = 1;
    for (Path copy : copies) {
      long size = sizeOf(copy);
      if (count < MAX_COPIES && total + size <= MAX_TOTAL_BYTES) {
        count++;
        total += size;
      } else {
        deleteQuietly(copy);
      }
    }
  }

  private static long sizeOf(Path path) {
    try {
      return Files.size(path);
    } catch (IOException e) {
      return 0;
    }
  }

  private static void deleteQuietly(Path path) {
    try {
      Files.deleteIfExists(path);
    } catch (IOException e) {
      // In use by a running engine (Windows): it goes on a later run.
    }
  }

  private static FileTime modified(Path path) {
    try {
      return Files.getLastModifiedTime(path);
    } catch (IOException e) {
      return FileTime.fromMillis(0);
    }
  }

  /** The backend remembered for this exact program file, or null when it was never read. */
  synchronized String knownBackend(Path program) {
    JSONObject known = readBackends();
    String backend = known.optString(programKey(program), "");
    return backend.isEmpty() ? null : backend;
  }

  /**
   * Runs {@code program version} (without holding this object's lock, so launches never wait for
   * it) and remembers the backend. A probe that printed nothing (timed out, blocked) is asked once
   * per session and not written down, so the next session asks again.
   */
  private String probeBackend(Path program, ProcessBuilder like) {
    if (silentPrograms.contains(programKey(program))) return "unknown";
    String output = versionProbe.versionOutput(program, like);
    if (output == null || output.isBlank()) {
      silentPrograms.add(programKey(program));
      return "unknown";
    }
    String backend = parseBackend(output);
    synchronized (this) {
      JSONObject known = readBackends();
      known.put(programKey(program), backend);
      try {
        Files.createDirectories(directory);
        Path file = directory.resolve(BACKENDS_FILE);
        Path tmp = directory.resolve(BACKENDS_FILE + ".part");
        Files.writeString(tmp, known.toString(1), StandardCharsets.UTF_8);
        Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
      } catch (IOException e) {
        LOG.info("engine backend could not be remembered", e);
      }
    }
    return backend;
  }

  private JSONObject readBackends() {
    Path file = directory.resolve(BACKENDS_FILE);
    if (!Files.isRegularFile(file)) return new JSONObject();
    try {
      return new JSONObject(Files.readString(file, StandardCharsets.UTF_8));
    } catch (IOException | JSONException e) {
      return new JSONObject();
    }
  }

  private static String programKey(Path program) {
    try {
      return program + "|" + Files.size(program) + "|" + Files.getLastModifiedTime(program);
    } catch (IOException e) {
      return program.toString();
    }
  }

  /** The backend named by KataGo's {@code version} output, or "unknown". */
  static String parseBackend(String versionOutput) {
    String text = versionOutput == null ? "" : versionOutput;
    if (text.contains("Using CUDA backend")) return "cuda";
    if (text.contains("Using TensorRT backend")) return "tensorrt";
    if (text.contains("Using OpenCL backend")) return "opencl";
    if (text.contains("Using Eigen(CPU) backend")) return "eigen";
    return "unknown";
  }

  private static String runVersion(Path program, ProcessBuilder like) {
    ProcessBuilder builder = new ProcessBuilder(program.toString(), "version");
    builder.directory(like.directory());
    builder.environment().clear();
    builder.environment().putAll(like.environment());
    Path output = null;
    try {
      // Into a file, not a pipe: a child that keeps the pipe open cannot hold this thread.
      output = Files.createTempFile("katago-version", ".txt");
      builder.redirectErrorStream(true);
      builder.redirectOutput(output.toFile());
      Process process = builder.start();
      process.getOutputStream().close();
      if (!process.waitFor(20, TimeUnit.SECONDS)) {
        process.descendants().forEach(ProcessHandle::destroyForcibly);
        process.destroyForcibly().waitFor(5, TimeUnit.SECONDS); // Windows: it holds the file
        return "";
      }
      try (InputStream in = Files.newInputStream(output)) {
        return new String(in.readNBytes(64 * 1024), StandardCharsets.UTF_8);
      }
    } catch (IOException e) {
      return "";
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      return "";
    } finally {
      if (output != null && !output.toFile().delete()) output.toFile().deleteOnExit();
    }
  }

  private static String sha256Hex(String text) {
    try {
      byte[] digest =
          MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
      StringBuilder hex = new StringBuilder();
      for (byte b : digest) hex.append(String.format("%02x", b));
      return hex.toString();
    } catch (NoSuchAlgorithmException e) {
      throw new IllegalStateException(e);
    }
  }
}
