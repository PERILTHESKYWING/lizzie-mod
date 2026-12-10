package featurecat.lizzie.analysis;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class EngineLaunchPrewarmTest {
  private static final String SOURCE = "katago gtp -model b18.bin.gz";
  private static final Map<String, String> BASE_ENV = Map.of("PATH", "/usr/bin", "HOME", "/home/x");

  @TempDir Path dir;
  private Path program;
  private final List<FakeProcess> started = new ArrayList<>();
  private final List<Runnable> scheduled = new ArrayList<>();
  private final List<Long> delays = new ArrayList<>();

  @BeforeEach
  void program() throws Exception {
    program = Files.writeString(dir.resolve("katago"), "binary");
  }

  private EngineLaunchPrewarm prewarm() {
    return new EngineLaunchPrewarm(
        dir.resolve(EngineLaunchPrewarm.FILE_NAME),
        BASE_ENV,
        builder -> {
          FakeProcess p = new FakeProcess(builder.command());
          p.environment.putAll(builder.environment());
          started.add(p);
          return p;
        },
        (delay, action) -> {
          delays.add(delay);
          scheduled.add(action);
        },
        false);
  }

  private ProcessBuilder launch(String threads) {
    ProcessBuilder builder =
        new ProcessBuilder(
            program.toString(), "gtp", "-override-config", "numSearchThreads=" + threads);
    builder.environment().clear();
    builder.environment().putAll(BASE_ENV);
    builder.environment().put("PATH", dir + ":/usr/bin");
    builder.environment().remove("HOME");
    builder.directory(dir.toFile());
    return builder;
  }

  @Test
  void theNextStartTakesOverTheEngineStartedWhileTheWindowWasBuilt() throws Exception {
    Process first = prewarm().startOrAdopt(SOURCE, launch("8"), true);
    assertEquals(1, started.size());
    assertSame(started.get(0), first);

    EngineLaunchPrewarm nextStart = prewarm();
    assertTrue(nextStart.prewarmNow(SOURCE));
    FakeProcess early = started.get(1);
    assertEquals(started.get(0).command, early.command, "the remembered launch");
    assertEquals(dir + ":/usr/bin", early.environment.get("PATH"), "with LizzieYzy's PATH");
    assertFalse(early.environment.containsKey("HOME"), "and its removals");
    assertEquals(List.of(EngineLaunchPrewarm.EXPIRE_MILLIS), delays);

    Process adopted = nextStart.startOrAdopt(SOURCE, launch("8"), true);
    assertSame(early, adopted);
    assertEquals(2, started.size(), "no second engine");
    assertTrue(early.isAlive());
    assertFalse(nextStart.hasPrewarmed());
  }

  @Test
  void bothStartsGoThroughTheLaunchHookButTheSettingsLaunchIsWhatIsRemembered() throws Exception {
    List<Process> owned = new ArrayList<>();
    EngineLaunchPrewarm first = withLaunchHook(owned);
    List<List<String>> captured = new ArrayList<>();
    first.startOrAdopt(SOURCE, launch("8"), true, b -> captured.add(List.copyOf(b.command())));
    assertEquals("copy.bin", started.get(0).command.get(started.get(0).command.size() - 1));
    assertEquals(List.of(started.get(0).command), captured, "diagnostics see the real launch");
    assertEquals(List.of(started.get(0)), owned);
    assertEquals(launch("8").command(), first.load().get(SOURCE).command());

    assertTrue(first.prewarmNow(SOURCE));
    FakeProcess early = started.get(1);
    assertEquals(started.get(0).command, early.command, "pre-started with the hook too");
    assertEquals(1, owned.size(), "not reported before the engine takes it over");
    ProcessBuilder adopting = launch("8");
    assertSame(early, first.startOrAdopt(SOURCE, adopting, true, b -> captured.add(b.command())));
    assertEquals(early.command, adopting.command(), "the taken-over launch is what ran");
    assertEquals(early.command, captured.get(1));
    assertEquals(List.of(started.get(0), early), owned);
    assertEquals(2, started.size());
  }

  @Test
  void aMatchingPreStartedEngineThatEndedByItselfIsReportedBeforeTheNextStart() throws Exception {
    List<Process> owned = new ArrayList<>();
    EngineLaunchPrewarm prewarm = withLaunchHook(owned);
    prewarm.startOrAdopt(SOURCE, launch("8"), true);
    assertTrue(prewarm.prewarmNow(SOURCE));
    FakeProcess early = started.get(1);
    early.alive = false; // for example KataGo could not open its network
    Process actual = prewarm.startOrAdopt(SOURCE, launch("8"), true);
    assertNotSame(early, actual);
    assertEquals(List.of(started.get(0), early, actual), owned, "the dead one first");
  }

  private EngineLaunchPrewarm withLaunchHook(List<Process> owned) {
    return new EngineLaunchPrewarm(
        dir.resolve(EngineLaunchPrewarm.FILE_NAME),
        BASE_ENV,
        builder -> {
          FakeProcess p = new FakeProcess(builder.command());
          started.add(p);
          return p;
        },
        (delay, action) -> scheduled.add(action),
        false,
        builder -> {
          List<String> command = new ArrayList<>(builder.command());
          command.add("-model");
          command.add("copy.bin");
          builder.command(command);
          return owned::add;
        });
  }

  @Test
  void aChangedLaunchEndsThePreStartedEngineBeforeStartingTheNewOne() throws Exception {
    prewarm().startOrAdopt(SOURCE, launch("8"), true);
    EngineLaunchPrewarm nextStart = prewarm();
    assertTrue(nextStart.prewarmNow(SOURCE));
    FakeProcess early = started.get(1);

    Process actual = nextStart.startOrAdopt(SOURCE, launch("12"), true);
    assertFalse(early.isAlive(), "ended, so two engines never load at once");
    assertNotSame(early, actual);
    assertEquals(
        launch("12").command(), nextStart.load().get(SOURCE).command(), "the new launch is kept");
  }

  @Test
  void anotherEngineStartingFirstLeavesThePreStartedOneAlone() throws Exception {
    prewarm().startOrAdopt(SOURCE, launch("8"), true);
    EngineLaunchPrewarm nextStart = prewarm();
    assertTrue(nextStart.prewarmNow(SOURCE));
    FakeProcess early = started.get(1);

    nextStart.startOrAdopt("other-engine gtp", new ProcessBuilder("other-engine", "gtp"), true);
    assertTrue(early.isAlive());
    assertSame(early, nextStart.startOrAdopt(SOURCE, launch("8"), true));
  }

  @Test
  void anEngineNobodyTakesOverIsEndedAndADeadOneIsNotTakenOver() throws Exception {
    prewarm().startOrAdopt(SOURCE, launch("8"), true);
    EngineLaunchPrewarm nextStart = prewarm();
    assertTrue(nextStart.prewarmNow(SOURCE));
    FakeProcess early = started.get(1);
    scheduled.get(0).run();
    assertFalse(early.isAlive());
    assertFalse(nextStart.hasPrewarmed());

    EngineLaunchPrewarm third = prewarm();
    assertTrue(third.prewarmNow(SOURCE));
    started.get(2).alive = false; // crashed while loading
    Process actual = third.startOrAdopt(SOURCE, launch("8"), true);
    assertSame(started.get(3), actual, "started again so the error is shown as usual");
  }

  @Test
  void enginesThatAreNotLocalOrWereNeverStartedHereAreNotPreStarted() throws Exception {
    EngineLaunchPrewarm prewarm = prewarm();
    assertFalse(prewarm.prewarmNow(SOURCE), "never launched here");
    prewarm.startOrAdopt("encryption||abcdef", launch("8"), true);
    prewarm.startOrAdopt("ssh user@host katago gtp", launch("8"), true);
    assertTrue(prewarm.load().isEmpty(), "encrypted and SSH commands are not written down");
    assertFalse(EngineLaunchPrewarm.eligible(null));

    prewarm.startOrAdopt(SOURCE, launch("8"), false);
    assertTrue(prewarm.load().isEmpty(), "engine games are not remembered");

    prewarm.startOrAdopt(SOURCE, launch("8"), true);
    Files.delete(program);
    assertFalse(prewarm().prewarmNow(SOURCE), "the program is gone");
  }

  @Test
  void withoutInstallEnginesJustStartAndNothingIsWritten() throws Exception {
    EngineLaunchPrewarm shared = EngineLaunchPrewarm.shared();
    shared.remember(SOURCE, EngineLaunchPrewarm.LaunchSpec.of(launch("8"), BASE_ENV));
    assertTrue(shared.load().isEmpty());
    assertFalse(shared.prewarmNow(SOURCE));
  }

  @Test
  void onlyTheNewestLaunchesAreKept() throws Exception {
    EngineLaunchPrewarm prewarm = prewarm();
    for (int i = 0; i < EngineLaunchPrewarm.MAX_ENTRIES + 3; i++) {
      prewarm.startOrAdopt("engine-" + i, new ProcessBuilder("engine-" + i), true);
    }
    Map<String, EngineLaunchPrewarm.LaunchSpec> kept = prewarm.load();
    assertEquals(EngineLaunchPrewarm.MAX_ENTRIES, kept.size());
    assertTrue(kept.containsKey("engine-" + (EngineLaunchPrewarm.MAX_ENTRIES + 2)));
    assertFalse(kept.containsKey("engine-0"));
  }

  private static final class FakeProcess extends Process {
    final List<String> command;
    final Map<String, String> environment = new java.util.HashMap<>();
    volatile boolean alive = true;

    FakeProcess(List<String> command) {
      this.command = List.copyOf(command);
    }

    @Override
    public OutputStream getOutputStream() {
      return OutputStream.nullOutputStream();
    }

    @Override
    public InputStream getInputStream() {
      return new ByteArrayInputStream(new byte[0]);
    }

    @Override
    public InputStream getErrorStream() {
      return new ByteArrayInputStream(new byte[0]);
    }

    @Override
    public int waitFor() {
      return 0;
    }

    @Override
    public boolean waitFor(long timeout, TimeUnit unit) {
      return !alive;
    }

    @Override
    public int exitValue() {
      return 0;
    }

    @Override
    public void destroy() {
      alive = false;
    }

    @Override
    public boolean isAlive() {
      return alive;
    }
  }
}
