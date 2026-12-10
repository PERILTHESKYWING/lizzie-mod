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
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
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

  @BeforeEach
  void files() throws IOException {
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
        });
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
  void copiesAreNamedOnlyWithPlainAsciiRelativePaths() {
    Path base = dir.resolve("用户").resolve("app");
    assertEquals(
        Path.of("..", "network-cache", "a.bin").toString(),
        UnpackedNetworkCache.argumentFor(
            base.resolve("network-cache").resolve("a.bin"), base.resolve("engine")));
    assertNull(
        UnpackedNetworkCache.argumentFor(dir.resolve("用户").resolve("a.bin"), dir.resolve("other")));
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
    new UnpackedNetworkCache(null, (p, l) -> versionOutput, (d, a) -> a.run()).apply(builder);
    assertEquals("b18.bin.gz", builder.command().get(3));
  }
}
