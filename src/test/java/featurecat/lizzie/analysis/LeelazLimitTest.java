package featurecat.lizzie.analysis;

import static org.junit.jupiter.api.Assertions.assertEquals;

import featurecat.lizzie.Config;
import featurecat.lizzie.Lizzie;
import java.io.IOException;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** The limit on visits or time stops the analysis of one position, not of the ones around it. */
class LeelazLimitTest {
  @Test
  void aStepBackAnalysesAgainAfterTheLimitStoppedThePositionBefore() throws Exception {
    assertEquals(List.of("undo", "ponder"), sentByAStepBack(true));
  }

  @Test
  void aStepBackStaysQuietWhenThePlayerStoppedTheAnalysis() throws Exception {
    assertEquals(List.of("undo"), sentByAStepBack(false));
  }

  private static List<String> sentByAStepBack(boolean stoppedByLimit) throws Exception {
    Config previous = Lizzie.config;
    try {
      Field unsafe = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
      unsafe.setAccessible(true);
      Lizzie.config = (Config) ((sun.misc.Unsafe) unsafe.get(null)).allocateInstance(Config.class);
      Lizzie.config.isAutoAna = true;
      RecordingEngine engine = new RecordingEngine();
      Field limit = Leelaz.class.getDeclaredField("stopByLimit");
      limit.setAccessible(true);
      limit.setBoolean(engine, stoppedByLimit);
      engine.undo(false, false);
      return engine.sent;
    } finally {
      Lizzie.config = previous;
    }
  }

  private static final class RecordingEngine extends Leelaz {
    private final List<String> sent = new ArrayList<>();

    private RecordingEngine() throws IOException {
      super("");
    }

    @Override
    public void sendCommand(String command) {
      sent.add(command);
    }

    @Override
    public void ponder(boolean addPlayer, boolean blackToPlay) {
      sent.add("ponder");
    }
  }
}
