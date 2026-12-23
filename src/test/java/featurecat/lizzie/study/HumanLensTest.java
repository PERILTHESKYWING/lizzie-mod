package featurecat.lizzie.study;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletionException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class HumanLensTest {
  private static final StudyQuery QUERY = StudyQueryTest.game("Q16");

  @TempDir Path folder;

  @Test
  void asksOncePerPositionAndRankAndRemembersBetweenRuns() throws Exception {
    Path file = folder.resolve("study").resolve("views.jsonl");
    FakeEngine link = new FakeEngine(q -> FakeEngine.human("D4", 0.6, "D16", 0.3, "A1", 0.001));
    StudyEngine.Job job = new StudyEngine.Job();
    try (StudyEngine engine = new StudyEngine(() -> link)) {
      HumanLens lens = new HumanLens(engine, file);
      HumanView view = lens.view(QUERY, "rank_1d", job).join();
      assertEquals(List.of("D4", "D16"), List.copyOf(view.shares().keySet()));
      lens.view(QUERY, "rank_1d", job).join();
      assertEquals(1, link.asked.size());
      lens.view(QUERY, "rank_2d", job).join();
      lens.view(QUERY.play("D4"), "rank_1d", job).join();
      assertEquals(3, link.asked.size());
      assertEquals(1, link.asked.get(0).getInt("maxVisits"));

      Files.writeString(file, "{\"k\":\"cut o", StandardOpenOption.APPEND);
      HumanView again = new HumanLens(engine, file).view(QUERY, "rank_1d", job).join();
      assertEquals(0.6, again.share("d4"), 1e-9);
      assertEquals(3, link.asked.size());
    }
  }

  @Test
  void saysSoWhenTheEngineHasNoHumanNetwork() {
    try (StudyEngine engine = new StudyEngine(() -> new FakeEngine(q -> FakeEngine.lead(0)))) {
      Throwable failure =
          assertThrows(
              CompletionException.class,
              () ->
                  new HumanLens(engine, null)
                      .view(QUERY, "rank_1d", new StudyEngine.Job())
                      .join());
      assertInstanceOf(HumanLens.NoHumanNetwork.class, failure.getCause());
    }
  }

  @Test
  void theStoreForgetsTheOldestViews() throws Exception {
    Path file = folder.resolve("views.jsonl");
    HumanViewStore store = new HumanViewStore(file, 4);
    for (int i = 0; i < 9; i++) store.put("k" + i, new HumanView(Map.of("D4", 0.5)));
    HumanViewStore again = new HumanViewStore(file, 4);
    assertEquals(null, again.get("k4"));
    assertEquals(0.5, again.get("k5").share("D4"));
    assertEquals(4, Files.readAllLines(file).size());
  }

  @Test
  void aFlatViewIsNoOpinion() {
    assertFalse(new HumanView(Map.of()).hasOpinion());
    assertFalse(new HumanView(Map.of("D4", 0.03, "D5", 0.02)).hasOpinion());
    assertTrue(new HumanView(Map.of("D4", 0.2, "D5", 0.02)).hasOpinion());
    assertEquals("D4", new HumanView(Map.of("D4", 0.2, "D5", 0.02)).favourite());
  }
}
