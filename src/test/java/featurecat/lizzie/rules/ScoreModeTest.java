package featurecat.lizzie.rules;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.Lizzie;
import featurecat.lizzie.gui.LizzieFrame;
import java.lang.reflect.Field;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.Test;

/** Counting the score belongs to one position and pauses the analysis only while it lasts. */
class ScoreModeTest {
  @Test
  void aNewGameEndsTheCountOfTheOldOne() throws Exception {
    try (RulesLayerTestHarness env = RulesLayerTestHarness.open(9)) {
      Lizzie.leelaz = null;
      Lizzie.frame.isInScoreMode = true;

      env.board().clear(false);
      SwingUtilities.invokeAndWait(() -> {});

      assertFalse(Lizzie.frame.isInScoreMode);
    }
  }

  @Test
  void countingAgainStillResumesTheAnalysisAfterwards() throws Exception {
    try (RulesLayerTestHarness env = RulesLayerTestHarness.open(9)) {
      Field resume = LizzieFrame.class.getDeclaredField("ponderStatusBeforeScore");
      resume.setAccessible(true);
      // the first count paused a running analysis
      Lizzie.frame.isInScoreMode = true;
      resume.set(Lizzie.frame, true);

      try {
        Lizzie.frame.startFinalScore(); // "Count again" in the result window
      } catch (RuntimeException headless) {
        // the result window needs a display
      }

      assertTrue((boolean) resume.get(Lizzie.frame));
    }
  }
}
