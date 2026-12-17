package featurecat.lizzie.tsumego;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.ConcurrentLinkedDeque;
import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class HuntCliTest {
  @Test
  void optionsComeBeforeTheEngineCommand() {
    HuntCli.Options o =
        HuntCli.parse(
            new String[] {
              "--out",
              "hunt",
              "--samples",
              "s.txt",
              "--visits",
              "800",
              "--parallel",
              "3",
              "--minutes",
              "1.5",
              "--",
              "katago",
              "analysis",
              "-model",
              "net.bin.gz"
            });
    assertEquals(Path.of("hunt"), o.out);
    assertEquals(Path.of("s.txt"), o.samples);
    assertEquals(800, o.visits);
    assertEquals(3, o.parallel);
    assertEquals(1.5, o.minutes);
    assertEquals(List.of("katago", "analysis", "-model", "net.bin.gz"), o.engine);
  }

  @Test
  void defaultsAreTheStandardSettings() {
    HuntCli.Options o = HuntCli.parse(new String[] {"--out", "hunt", "--", "katago", "analysis"});
    assertEquals(TrapHunt.Settings.standard().visits, o.visits);
    assertEquals(TrapHunt.Settings.standard().parallel, o.parallel);
    assertEquals(null, o.samples);
  }

  @Test
  void theLineTellsWhereTheMinutesWent() {
    TrapHunt.Stats s = new TrapHunt.Stats();
    s.add(
        x -> {
          x.undecidedMillis = 90_000;
          x.instinctMillis = 30_000;
          x.checkMillis = 600_000;
        });
    String line = HuntCli.line(s.copy(), 0, 2, null);
    assertTrue(
        line.contains("who moves first decides 1.5, on instincts 0.5, in trap checks 10.0"), line);
  }

  @Test
  void anOutputFolderAndAnEngineAreNeeded() {
    assertThrows(
        IllegalArgumentException.class, () -> HuntCli.parse(new String[] {"--out", "hunt"}));
    assertThrows(
        IllegalArgumentException.class, () -> HuntCli.parse(new String[] {"--", "katago"}));
    assertThrows(
        IllegalArgumentException.class,
        () -> HuntCli.parse(new String[] {"--speed", "1", "--", "katago"}));
  }

  @Test
  void anEngineThatCannotStartEndsTheRunWithItsReason(@TempDir Path dir) throws Exception {
    HuntCli.Options o = HuntCli.parse(new String[] {"--out", dir.toString(), "--", "katago"});
    ByteArrayOutputStream bytes = new ByteArrayOutputStream();
    int found =
        HuntCli.run(
            o,
            () -> {
              throw new IOException("no katago here");
            },
            new PrintStream(bytes, true, StandardCharsets.UTF_8));
    assertEquals(0, found);
    String text = bytes.toString(StandardCharsets.UTF_8);
    assertTrue(text.contains("stopped: no katago here"), text);
  }

  @Test
  void loopsAndThreadsCanBeSetForMeasuring() {
    HuntCli.Options o =
        HuntCli.parse(
            new String[] {
              "--out", "x", "--loops", "2", "--threads", "4x16", "--", "katago", "-config", "a.cfg"
            });
    assertEquals(2, o.loops);
    assertEquals(HuntLibrary.Source.BOTH, o.source);
    assertEquals(
        HuntLibrary.Source.REMIX,
        HuntCli.parse(new String[] {"--out", "x", "--source", "remix", "--", "katago"}).source);
    assertEquals(
        List.of(
            "katago",
            "-config",
            "a.cfg",
            "-override-config",
            "numAnalysisThreads=4,numSearchThreads=16"),
        o.command(f -> List.of("numAnalysisThreads = 2", "numSearchThreads = 16")));
    HuntCli.Options keep =
        HuntCli.parse(
            new String[] {"--out", "x", "--threads", "keep", "--", "katago", "-config", "a.cfg"});
    assertEquals(
        List.of("katago", "-config", "a.cfg"),
        keep.command(f -> List.of("numAnalysisThreads = 2", "numSearchThreads = 16")));
    assertEquals(HuntLibrary.LOOPS, HuntCli.parse(new String[] {"--out", "x", "--", "k"}).loops);
  }

  @Test
  void calibrationWritesOneRowPerSampleAndTheCounts(@TempDir Path dir) throws Exception {
    Path samples = dir.resolve("samples.txt");
    // White shut in at the top right; with every search seeing White alive it is settled.
    Files.write(
        samples,
        List.of(
            ".....XOO../.....XO.../.....XXXX./........../........../"
                + "........../........../........../........../.........."),
        StandardCharsets.UTF_8);
    HuntCli.Options o =
        HuntCli.parse(
            new String[] {
              "--out", dir.resolve("out").toString(), "--calibrate", samples.toString(), "--", "k"
            });
    assertEquals(samples, o.calibrate);
    ByteArrayOutputStream bytes = new ByteArrayOutputStream();
    List<SampleCalibration.Row> rows =
        HuntCli.calibrate(
            o,
            () -> new KataGoJudge(new AlwaysAlive()),
            new PrintStream(bytes, true, StandardCharsets.UTF_8));
    assertEquals(1, rows.size());
    List<String> csv = Files.readAllLines(dir.resolve("out").resolve("calibration.csv"));
    assertEquals(SampleCalibration.Row.HEADER, csv.get(0));
    assertTrue(csv.get(1).startsWith("0,B,settled,"), csv.get(1));
    String text = bytes.toString(StandardCharsets.UTF_8);
    assertTrue(text.contains("samples 1: {settled=1}"), text);
  }

  /** An engine that sees White alive whatever is played. */
  private static final class AlwaysAlive implements KataGoJudge.Link {
    private final Deque<String> replies = new ConcurrentLinkedDeque<>();

    @Override
    public void send(String line) {
      JSONObject q = new JSONObject(line);
      JSONArray own = new JSONArray();
      JSONArray policy = new JSONArray();
      for (int i = 0; i < 19 * 19; i++) {
        own.put(-0.9);
        policy.put(1.0 / 361);
      }
      policy.put(0.0);
      replies.add(
          new JSONObject()
              .put("id", q.getString("id"))
              .put("ownership", own)
              .put("policy", policy)
              .put(
                  "moveInfos",
                  new JSONArray()
                      .put(
                          new JSONObject()
                              .put("move", "A1")
                              .put("visits", 1)
                              .put("winrate", 0.5)
                              .put("pv", new JSONArray().put("A1"))))
              .toString());
    }

    @Override
    public String receive() {
      return replies.poll();
    }

    @Override
    public void close() {}
  }
}
