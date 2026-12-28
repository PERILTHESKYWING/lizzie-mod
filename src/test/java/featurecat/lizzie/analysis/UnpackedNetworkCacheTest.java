package featurecat.lizzie.analysis;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;
import java.util.zip.GZIPOutputStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class UnpackedNetworkCacheTest {
  @TempDir Path dir;
  private Path engineDir;
  private Path cacheDir;
  private Path katago;
  private Path network;
  private byte[] weights;
  private String versionOutput = "KataGo v1.16.0\nUsing CUDA backend\n";
  private final List<Runnable> scheduled = new ArrayList<>();
  private final List<Long> delays = new ArrayList<>();
  private int probes;
  private long now = 1_000;

  @BeforeEach
  void files() throws IOException {
    dir = dir.toRealPath(); // Windows runners name the temporary folder with 8.3 short names
    engineDir = Files.createDirectories(dir.resolve("app").resolve("engine"));
    cacheDir = dir.resolve("app").resolve(UnpackedNetworkCache.DIRECTORY);
    katago = Files.writeString(engineDir.resolve("katago.exe"), "binary");
    weights = new byte[300_000];
    new Random(7).nextBytes(weights);
    network = gzip(engineDir.resolve("b18.bin.gz"), weights);
  }

  private static Path gzip(Path file, byte[] bytes) throws IOException {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    try (GZIPOutputStream gz = new GZIPOutputStream(out)) {
      gz.write(bytes);
    }
    return Files.write(file, out.toByteArray());
  }

  private UnpackedNetworkCache cache() {
    return new UnpackedNetworkCache(
        cacheDir,
        (program, like) -> {
          probes++;
          return versionOutput;
        },
        (delay, action) -> {
          delays.add(delay);
          scheduled.add(action);
        },
        () -> now);
  }

  private ProcessBuilder launch(String... args) {
    List<String> command = new ArrayList<>(List.of(katago.toString()));
    command.addAll(List.of(args));
    ProcessBuilder builder = new ProcessBuilder(command);
    builder.directory(engineDir.toFile());
    return builder;
  }

  private void runScheduled() {
    List<Runnable> tasks = new ArrayList<>(scheduled);
    scheduled.clear();
    tasks.forEach(Runnable::run);
  }

  @Test
  void firstStartQueuesACopyAndLaterStartsUseIt() throws IOException {
    UnpackedNetworkCache cache = cache();
    ProcessBuilder first = launch("gtp", "-model", "b18.bin.gz", "-config", "gtp.cfg");
    cache.apply(first);
    assertEquals(
        List.of(katago.toString(), "gtp", "-model", "b18.bin.gz", "-config", "gtp.cfg"),
        first.command());
    assertEquals(List.of(UnpackedNetworkCache.START_DELAY_MILLIS), delays);

    runScheduled();
    Path copy = cache.copyFor(network);
    assertArrayEquals(weights, Files.readAllBytes(copy));

    ProcessBuilder second = launch("gtp", "-model", "b18.bin.gz", "-config", "gtp.cfg");
    cache.apply(second);
    String argument = second.command().get(3);
    assertEquals(engineDir.relativize(copy).toString(), argument);
    assertArrayEquals(weights, Files.readAllBytes(engineDir.resolve(argument)));
    assertEquals("-config", second.command().get(4));
    assertTrue(scheduled.isEmpty());
    assertEquals(1, probes);
  }

  @Test
  void tensorRtNeverGetsACopyBecauseItsPlanCacheIsTiedToTheFileHash() {
    versionOutput = "KataGo v1.16.0\nUsing TensorRT backend\n";
    UnpackedNetworkCache cache = cache();
    cache.apply(launch("gtp", "-model", "b18.bin.gz"));
    runScheduled();
    assertFalse(Files.exists(cache.copyFor(network)));

    ProcessBuilder again = launch("gtp", "-model", "b18.bin.gz");
    cache.apply(again);
    assertEquals("b18.bin.gz", again.command().get(3));
    assertTrue(scheduled.isEmpty(), "a known TensorRT engine queues nothing");
  }

  @Test
  void unknownBackendsAreLeftAlone() {
    versionOutput = "something else";
    UnpackedNetworkCache cache = cache();
    cache.apply(launch("gtp", "-model", "b18.bin.gz"));
    runScheduled();
    assertFalse(Files.exists(cache.copyFor(network)));
    ProcessBuilder again = launch("gtp", "-model", "b18.bin.gz");
    cache.apply(again);
    assertEquals("b18.bin.gz", again.command().get(3));
  }

  @Test
  void humanModelGetsItsOwnCopy() throws IOException {
    byte[] human = new byte[50_000];
    new Random(3).nextBytes(human);
    Path humanNet = gzip(engineDir.resolve("human.bin.gz"), human);
    UnpackedNetworkCache cache = cache();
    cache.apply(launch("analysis", "-model", network.toString(), "-human-model", "human.bin.gz"));
    runScheduled();
    ProcessBuilder again =
        launch("analysis", "-model", network.toString(), "-human-model", "human.bin.gz");
    cache.apply(again);
    assertArrayEquals(weights, Files.readAllBytes(engineDir.resolve(again.command().get(3))));
    assertArrayEquals(human, Files.readAllBytes(engineDir.resolve(again.command().get(5))));
    assertNotEquals(cache.copyFor(network), cache.copyFor(humanNet));
  }

  @Test
  void otherProgramsAndPlainNetworksAreUntouched() throws IOException {
    UnpackedNetworkCache cache = cache();
    Path ssh = Files.writeString(engineDir.resolve("ssh"), "binary");
    ProcessBuilder remote = new ProcessBuilder(ssh.toString(), "host", "-model", "b18.bin.gz");
    remote.directory(engineDir.toFile());
    cache.apply(remote);
    assertEquals("b18.bin.gz", remote.command().get(3));
    Files.write(engineDir.resolve("plain.bin"), weights);
    ProcessBuilder plain = launch("gtp", "-model", "plain.bin");
    cache.apply(plain);
    assertEquals("plain.bin", plain.command().get(3));
    ProcessBuilder missing = launch("gtp", "-model", "missing.bin.gz");
    cache.apply(missing);
    assertEquals("missing.bin.gz", missing.command().get(3));
    assertTrue(scheduled.isEmpty());
  }

  @Test
  void anIncompleteCopyIsNotUsed() throws IOException {
    UnpackedNetworkCache cache = cache();
    cache.apply(launch("gtp", "-model", "b18.bin.gz"));
    runScheduled();
    Path copy = cache.copyFor(network);
    Files.write(copy, new byte[weights.length - 1]);
    ProcessBuilder again = launch("gtp", "-model", "b18.bin.gz");
    cache.apply(again);
    assertEquals("b18.bin.gz", again.command().get(3));
    runScheduled();
    assertArrayEquals(weights, Files.readAllBytes(copy), "the copy is written again");
  }

  @Test
  void aDamagedNetworkLeavesNothingBehind() throws IOException {
    byte[] bytes = Files.readAllBytes(network);
    bytes[bytes.length - 6] ^= 0x55; // CRC in the trailer
    Files.write(network, bytes);
    UnpackedNetworkCache cache = cache();
    Path copy = cache.copyFor(network);
    assertThrows(IOException.class, () -> cache.unpack(network, copy));
    try (Stream<Path> files = Files.list(cacheDir)) {
      assertEquals(0, files.count());
    }
  }

  @Test
  void anUpdatedNetworkGetsANewCopy() throws IOException {
    UnpackedNetworkCache cache = cache();
    Path before = cache.copyFor(network);
    Files.setLastModifiedTime(network, FileTime.fromMillis(1_000_000_000_000L));
    assertNotEquals(before, cache.copyFor(network));
  }

  @Test
  void pruneKeepsTheMostRecentCopiesWithinTheLimits() throws IOException {
    UnpackedNetworkCache cache = cache();
    Files.createDirectories(cacheDir);
    List<Path> copies = new ArrayList<>();
    for (int i = 0; i < 6; i++) {
      Path copy = Files.write(cacheDir.resolve("net" + i + ".bin"), new byte[10]);
      Files.setLastModifiedTime(copy, FileTime.fromMillis(1_000_000L * (i + 1)));
      copies.add(copy);
    }
    Path oldTmp = Files.write(cacheDir.resolve("x.bin123.tmp"), new byte[1]);
    Files.setLastModifiedTime(oldTmp, FileTime.fromMillis(0));
    cache.prune(copies.get(0));
    assertTrue(Files.exists(copies.get(0)), "the copy just written stays");
    assertTrue(Files.exists(copies.get(5)));
    assertTrue(Files.exists(copies.get(4)));
    assertTrue(Files.exists(copies.get(3)));
    assertFalse(Files.exists(copies.get(2)));
    assertFalse(Files.exists(copies.get(1)));
    assertFalse(Files.exists(oldTmp));
  }

  @Test
  void copiesAreNamedOnlyWithPlainAsciiRelativePaths() throws IOException {
    Path base = Files.createDirectories(dir.resolve("用户").resolve("app"));
    Files.createDirectories(base.resolve("engine"));
    assertEquals(
        Path.of("..", "network-cache", "a.bin").toString(),
        UnpackedNetworkCache.argumentFor(
            base.resolve("network-cache").resolve("a.bin"), base.resolve("engine")));
    assertNull(
        UnpackedNetworkCache.argumentFor(dir.resolve("用户").resolve("a.bin"), dir.resolve("other")));
  }

  @Test
  void aSameSizeButDamagedCopyIsNotUsedAndIsWrittenAgain() throws IOException {
    UnpackedNetworkCache cache = cache();
    cache.apply(launch("gtp", "-model", "b18.bin.gz"));
    runScheduled();
    Path copy = cache.copyFor(network);
    byte[] damaged = weights.clone();
    damaged[1234] ^= 1;
    Files.write(copy, damaged);
    UnpackedNetworkCache nextSession = cache();
    ProcessBuilder again = launch("gtp", "-model", "b18.bin.gz");
    nextSession.apply(again);
    assertEquals("b18.bin.gz", again.command().get(3), "the CRC does not match the gzip trailer");
    runScheduled();
    assertArrayEquals(weights, Files.readAllBytes(copy));
  }

  @Test
  void wrapperScriptsAreLeftAlone() throws IOException {
    UnpackedNetworkCache cache = cache();
    for (String name : List.of("katago.bat", "run-katago.cmd", "katago.sh", "katago.ps1")) {
      Path wrapper = Files.writeString(engineDir.resolve(name), "echo");
      ProcessBuilder builder =
          new ProcessBuilder(wrapper.toString(), "gtp", "-model", "b18.bin.gz");
      builder.directory(engineDir.toFile());
      cache.apply(builder);
      assertEquals("b18.bin.gz", builder.command().get(3), name);
    }
    assertTrue(scheduled.isEmpty());
    assertEquals(0, probes);
  }

  @Test
  void aProbeThatPrintedNothingIsAskedOncePerSessionAndAgainNextSession() {
    versionOutput = "";
    UnpackedNetworkCache cache = cache();
    cache.apply(launch("gtp", "-model", "b18.bin.gz"));
    runScheduled();
    cache.apply(launch("gtp", "-model", "b18.bin.gz"));
    runScheduled();
    assertEquals(1, probes, "a probe that hangs for 20 s is not repeated at every start");
    assertNull(cache.knownBackend(katago), "not remembered as unknown");
    versionOutput = "Using OpenCL backend";
    UnpackedNetworkCache nextSession = cache();
    nextSession.apply(launch("gtp", "-model", "b18.bin.gz"));
    runScheduled();
    assertEquals("opencl", nextSession.knownBackend(katago));
    assertTrue(Files.exists(nextSession.copyFor(network)));
  }

  @Test
  void anEngineThatFailsRightAfterStartingWithACopyGoesBackToTheZippedNetwork() throws IOException {
    UnpackedNetworkCache cache = cache();
    cache.apply(launch("gtp", "-model", "b18.bin.gz"));
    runScheduled();

    ProcessBuilder withCopy = launch("gtp", "-model", "b18.bin.gz");
    var report = cache.apply(withCopy);
    assertNotEquals("b18.bin.gz", withCopy.command().get(3));
    EndingProcess failed = new EndingProcess(1);
    report.accept(failed);
    now += 900;
    failed.end();

    ProcessBuilder next = launch("gtp", "-model", "b18.bin.gz");
    cache.apply(next);
    assertEquals("b18.bin.gz", next.command().get(3), "zipped for the rest of the session");
    assertTrue(scheduled.isEmpty());
    ProcessBuilder nextSession = launch("gtp", "-model", "b18.bin.gz");
    cache().apply(nextSession);
    assertNotEquals("b18.bin.gz", nextSession.command().get(3), "a new session tries again");
  }

  @Test
  void aCleanExitOrALaterFailureKeepsUsingTheCopy() throws IOException {
    UnpackedNetworkCache cache = cache();
    cache.apply(launch("gtp", "-model", "b18.bin.gz"));
    runScheduled();
    EndingProcess quit = new EndingProcess(0);
    cache.apply(launch("gtp", "-model", "b18.bin.gz")).accept(quit);
    quit.end();
    EndingProcess late = new EndingProcess(1);
    cache.apply(launch("gtp", "-model", "b18.bin.gz")).accept(late);
    now += UnpackedNetworkCache.START_FAILURE_MILLIS;
    late.end();
    EndingProcess notACopy = new EndingProcess(1);
    notACopy.end();
    ProcessBuilder plain = new ProcessBuilder("leelaz", "-w", "net.gz");
    cache.apply(plain).accept(notACopy);

    ProcessBuilder next = launch("gtp", "-model", "b18.bin.gz");
    cache.apply(next);
    assertNotEquals("b18.bin.gz", next.command().get(3));
  }

  @Test
  void anEngineLizzieStopsRightAfterItsStartKeepsUsingTheCopy() throws IOException {
    UnpackedNetworkCache cache = cache();
    cache.apply(launch("gtp", "-model", "b18.bin.gz"));
    runScheduled();
    EndingProcess stopped = new EndingProcess(137);
    cache.apply(launch("gtp", "-model", "b18.bin.gz")).accept(stopped);

    cache.stopping(stopped);
    now += 400;
    stopped.end();

    ProcessBuilder next = launch("gtp", "-model", "b18.bin.gz");
    cache.apply(next);
    assertNotEquals("b18.bin.gz", next.command().get(3), "the copy was not the problem");
  }

  @Test
  void aSlowProbeNeverHoldsUpAnotherEngineStart() throws Exception {
    java.util.concurrent.CountDownLatch probing = new java.util.concurrent.CountDownLatch(1);
    java.util.concurrent.CountDownLatch release = new java.util.concurrent.CountDownLatch(1);
    UnpackedNetworkCache cache =
        new UnpackedNetworkCache(
            cacheDir,
            (program, like) -> {
              probing.countDown();
              try {
                release.await();
              } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
              }
              return versionOutput;
            },
            (delay, action) -> scheduled.add(action),
            () -> now);
    cache.apply(launch("gtp", "-model", "b18.bin.gz"));
    Thread worker = new Thread(scheduled.remove(0));
    worker.start();
    assertTrue(probing.await(5, java.util.concurrent.TimeUnit.SECONDS));
    gzip(engineDir.resolve("other.bin.gz"), weights);
    java.util.concurrent.CompletableFuture<Void> launch =
        java.util.concurrent.CompletableFuture.runAsync(
            () -> cache.apply(launch("gtp", "-model", "other.bin.gz")));
    launch.get(
        5, java.util.concurrent.TimeUnit.SECONDS); // would time out if the probe held the lock
    release.countDown();
    worker.join(5000);
    assertFalse(worker.isAlive());
  }

  @Test
  void aLinkedEngineFolderGetsAPathThatWorksOnEverySystem() throws IOException {
    Path real = Files.createDirectories(dir.resolve("ssd").resolve("katago"));
    Path link = dir.resolve("home").resolve("me").resolve("katago");
    Files.createDirectories(link.getParent());
    try {
      Files.createSymbolicLink(link, real);
    } catch (IOException | UnsupportedOperationException e) {
      org.junit.jupiter.api.Assumptions.assumeTrue(false, "no symbolic links here");
    }
    Path copy = Files.write(Files.createDirectories(cacheDir).resolve("x.bin"), new byte[1]);
    String argument = UnpackedNetworkCache.argumentFor(copy, link);
    assertEquals(copy, real.resolve(argument).normalize(), "Linux and macOS: from the real folder");
    assertEquals(copy, link.resolve(argument).normalize(), "Windows: from the link's own path");
  }

  @Test
  void backendNamesComeFromTheVersionOutput() {
    assertEquals("cuda", UnpackedNetworkCache.parseBackend("x\nUsing CUDA backend\n"));
    assertEquals("tensorrt", UnpackedNetworkCache.parseBackend("Using TensorRT backend"));
    assertEquals("opencl", UnpackedNetworkCache.parseBackend("Using OpenCL backend"));
    assertEquals("eigen", UnpackedNetworkCache.parseBackend("Using Eigen(CPU) backend"));
    assertEquals("unknown", UnpackedNetworkCache.parseBackend(""));
    assertEquals("unknown", UnpackedNetworkCache.parseBackend(null));
  }

  @Test
  void notInstalledDoesNothing() {
    ProcessBuilder builder = launch("gtp", "-model", "b18.bin.gz");
    new UnpackedNetworkCache(null, (p, l) -> versionOutput, (d, a) -> a.run(), () -> now)
        .apply(builder);
    assertEquals("b18.bin.gz", builder.command().get(3));
  }

  /** A process whose end the test decides. */
  private static final class EndingProcess extends Process {
    private final int exit;
    private final CompletableFuture<Process> ended = new CompletableFuture<>();
    private volatile boolean alive = true;

    EndingProcess(int exit) {
      this.exit = exit;
    }

    void end() {
      alive = false;
      ended.complete(this);
    }

    @Override
    public CompletableFuture<Process> onExit() {
      return ended;
    }

    @Override
    public boolean isAlive() {
      return alive;
    }

    @Override
    public int exitValue() {
      if (alive) throw new IllegalThreadStateException();
      return exit;
    }

    @Override
    public int waitFor() {
      return exit;
    }

    @Override
    public OutputStream getOutputStream() {
      return OutputStream.nullOutputStream();
    }

    @Override
    public InputStream getInputStream() {
      return InputStream.nullInputStream();
    }

    @Override
    public InputStream getErrorStream() {
      return InputStream.nullInputStream();
    }

    @Override
    public void destroy() {
      end();
    }
  }
}
