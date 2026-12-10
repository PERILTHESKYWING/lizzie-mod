package featurecat.lizzie.rules;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.Lizzie;
import featurecat.lizzie.analysis.KataGoRules;
import featurecat.lizzie.analysis.Leelaz;
import featurecat.lizzie.analysis.MatchRulesTestHook;
import java.io.IOException;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.Test;

class BoardDefaultRulesTest {
  private static final KataGoRules CHINESE = KataGoRules.parse("chinese").orElseThrow();
  private static final KataGoRules JAPANESE = KataGoRules.parse("japanese").orElseThrow();

  @Test
  void aNewGameAfterAGameWithOtherRulesGetsTheDefaultRulesBack() throws Exception {
    try (RulesLayerTestHarness env = RulesLayerTestHarness.open()) {
      Lizzie.config.autoLoadKataRules = true;
      Lizzie.config.kataRules = "chinese";
      RulesEngine engine = new RulesEngine();
      Lizzie.setPrimaryEngine(engine);
      engine.queryEngineRulesOperation().await(1_000L); // KataGo plays a Japanese file's rules

      env.board().clear(false);
      drainEventThread();

      assertEquals(1, engine.applied.size());
      assertTrue(engine.applied.get(0).semanticallyEquals(CHINESE));
      env.board().clear(false);
      drainEventThread();
      assertEquals(1, engine.applied.size(), "an engine that has the default rules is left alone");
    }
  }

  @Test
  void openingAFileLeavesTheRulesToTheFile() throws Exception {
    try (RulesLayerTestHarness env = RulesLayerTestHarness.open()) {
      Lizzie.config.autoLoadKataRules = true;
      Lizzie.config.kataRules = "chinese";
      RulesEngine engine = new RulesEngine();
      Lizzie.setPrimaryEngine(engine);
      engine.queryEngineRulesOperation().await(1_000L);

      env.board().isLoadingFile = true;
      try {
        env.board().clear(false);
      } finally {
        env.board().isLoadingFile = false;
      }
      drainEventThread();

      assertTrue(engine.applied.isEmpty());
    }
  }

  @Test
  void withoutDefaultRulesANewGameKeepsTheEnginesRules() throws Exception {
    try (RulesLayerTestHarness env = RulesLayerTestHarness.open()) {
      Lizzie.config.autoLoadKataRules = false;
      RulesEngine engine = new RulesEngine();
      Lizzie.setPrimaryEngine(engine);
      engine.queryEngineRulesOperation().await(1_000L);

      env.board().clear(false);
      drainEventThread();

      assertTrue(engine.applied.isEmpty());
    }
  }

  @Test
  void turningOrRecolouringAGameKeepsItsRules() throws Exception {
    try (RulesLayerTestHarness env = RulesLayerTestHarness.open()) {
      Lizzie.config.autoLoadKataRules = true;
      Lizzie.config.kataRules = "chinese";
      RulesEngine engine = new RulesEngine();
      Lizzie.setPrimaryEngine(engine);
      engine.queryEngineRulesOperation().await(1_000L); // the Japanese file's rules
      BoardHistoryList.SessionRulesTarget japanese =
          env.board().getHistory().publishExternalRules("Japanese");

      // Both run on the event thread, from the menu or a key.
      SwingUtilities.invokeAndWait(() -> env.board().SpinAndMirror(3));
      drainEventThread();
      assertSame(japanese, env.board().getHistory().captureSessionRules());
      SwingUtilities.invokeAndWait(() -> env.board().exchangeBlackWhite());
      drainEventThread();

      assertSame(japanese, env.board().getHistory().captureSessionRules());
      assertTrue(engine.applied.isEmpty(), "the game's own rules stay on the engine");
    }
  }

  private static void drainEventThread() throws Exception {
    SwingUtilities.invokeAndWait(() -> {});
  }

  /** A started KataGo that reads back Japanese rules until it is told others. */
  private static final class RulesEngine extends Leelaz {
    final List<KataGoRules> applied = new CopyOnWriteArrayList<>();

    RulesEngine() throws IOException {
      super("");
      started = true;
      isLoaded = true;
      installMatchRulesTestHook(
          new MatchRulesTestHook() {
            @Override
            public void query(Leelaz current) {
              current.confirmEngineRulesForTest(JAPANESE);
            }

            @Override
            public void apply(Leelaz current, KataGoRules requested) {
              applied.add(requested);
              current.confirmEngineRulesForTest(requested);
            }
          });
    }

    @Override
    public boolean forwardBoardClearWithKomi(
        String komiCommand, double komi, boolean applyKomiSideEffects) {
      return true;
    }

    @Override
    public void clearBestMoves() {}

    @Override
    public boolean isPondering() {
      return false;
    }
  }
}
