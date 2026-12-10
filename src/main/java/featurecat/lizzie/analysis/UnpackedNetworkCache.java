package featurecat.lizzie.analysis;

import featurecat.lizzie.logging.LogCategories;
import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.RandomAccessFile;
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
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.zip.GZIPInputStream;
import org.json.JSONException;
import org.json.JSONObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Keeps an unzipped copy of the KataGo networks ({@code .bin.gz}) that engines are started with,
 * and points KataGo at the copy, so it does not inflate the whole network again at every start
 * (about 0.7 s of a 2.6 s start for an 18-block network, more for larger ones and for a human
 * model).
 *
 * <p>A launch only uses a copy that is already complete: the first start of a network is unchanged
 * and queues the copy, which is written later on a low-priority background thread, to a temporary
 * name that is renamed when the bytes are known to be right (the gzip checksum passed and the
 * length matches the size in the gzip trailer). A copy is named after the network's path, size and
 * time, so an updated network never uses an old copy.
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
  private static final Set<String> USABLE_BACKENDS = Set.of("cuda", "opencl", "eigen");

  interface VersionProbe {
    /** The output of {@code program version}, started like {@code like}; empty when it failed. */
    String versionOutput(Path program, ProcessBuilder like);
  }

  interface Scheduler {
    void schedule(long delayMillis, Runnable action);
  }

  private static volatile UnpackedNetworkCache shared =
      new UnpackedNetworkCache(null, (program, like) -> "", (delay, action) -> {});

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
                      .execute(action));
    }
    return shared;
  }

  public static UnpackedNetworkCache shared() {
    return shared;
  }

  private final Path directory;
  private final VersionProbe versionProbe;
  private final Scheduler scheduler;
  private final Set<Path> queued = new HashSet<>();

  UnpackedNetworkCache(Path directory, VersionProbe versionProbe, Scheduler scheduler) {
    this.directory = directory;
    this.versionProbe = versionProbe;
    this.scheduler = scheduler;
  }

  /**
   * Points the KataGo launch in {@code builder} at complete unzipped copies of its networks, and
   * queues copies that do not exist yet. Leaves every other launch alone, and never throws.
   */
  public void apply(ProcessBuilder builder) {
    if (directory == null) return;
    try {
      builder.command(rewrite(builder.command(), builder));
    } catch (RuntimeException e) {
      LOG.info("unzipped network copies skipped", e);
    }
  }

  List<String> rewrite(List<String> command, ProcessBuilder builder) {
    if (command.size() < 3) return command;
    Path program = Path.of(command.get(0));
    String name = program.getFileName() == null ? "" : program.getFileName().toString();
    if (!name.toLowerCase(Locale.ROOT).contains("katago")) return command;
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
   * path leaves the shared part out). Null when it cannot be named safely.
   */
  static String argumentFor(Path copy, Path workingDir) {
    String argument;
    try {
      argument = workingDir.toAbsolutePath().normalize().relativize(copy).toString();
    } catch (IllegalArgumentException e) {
      argument = copy.toString(); // another drive
    }
    if (argument.isEmpty()) return null;
    for (int i = 0; i < argument.length(); i++) {
      if (argument.charAt(i) > 0x7E || argument.charAt(i) < 0x20) return null;
    }
    return argument;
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

  /** A copy is complete when it exists with the length the gzip trailer of its network records. */
  static boolean isComplete(Path copy, Path network) {
    try {
      if (!Files.isRegularFile(copy)) return false;
      long expected = trailerSize(network);
      return expected >= 0 && (Files.size(copy) & 0xFFFFFFFFL) == expected;
    } catch (IOException e) {
      return false;
    }
  }

  /** The uncompressed size modulo 2^32 from the gzip trailer, or -1. */
  static long trailerSize(Path gzip) throws IOException {
    try (RandomAccessFile file = new RandomAccessFile(gzip.toFile(), "r")) {
      if (file.length() < 18) return -1;
      file.seek(file.length() - 4);
      byte[] b = new byte[4];
      file.readFully(b);
      return (b[0] & 0xFFL) | (b[1] & 0xFFL) << 8 | (b[2] & 0xFFL) << 16 | (b[3] & 0xFFL) << 24;
    }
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
    long expected = trailerSize(network);
    if (expected < 0) return;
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
    copies.sort(Comparator.comparing(UnpackedNetworkCache::modified).reversed());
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

  private synchronized String probeBackend(Path program, ProcessBuilder like) {
    String backend = parseBackend(versionProbe.versionOutput(program, like));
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
    builder.redirectErrorStream(true);
    try {
      Process process = builder.start();
      process.getOutputStream().close();
      byte[] output;
      try (InputStream in = process.getInputStream()) {
        output = in.readNBytes(64 * 1024);
      }
      if (!process.waitFor(20, TimeUnit.SECONDS)) {
        process.destroyForcibly();
        return "";
      }
      return new String(output, StandardCharsets.UTF_8);
    } catch (IOException e) {
      return "";
    } catch (InterruptedException e) {
      Thread.currentThread().interrupt();
      return "";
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
