package featurecat.lizzie.analysis;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.Config;
import featurecat.lizzie.Lizzie;
import featurecat.lizzie.analysis.gtp.GtpKomi;
import java.io.ByteArrayOutputStream;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

/** KataGo refuses a komi that is no whole or half number and would go on with the one before. */
class LeelazKomiCommandTest {
  @Test
  void anOddKomiReachesKataGoAsTheNearestOneItTakes() throws Exception {
    assertEquals("komi 7.5\n", sent(true, "komi 7.3"));
    assertEquals("komi 6.0\n", sent(true, "komi 6.2"));
    assertEquals("komi 7.5\n", sent(true, "komi 7.5"));
  }

  @Test
  void otherEnginesGetTheKomiOfTheGame() throws Exception {
    assertEquals("komi 7.3\n", sent(false, "komi 7.3"));
  }

  @Test
  void otherCommandsStayAsTheyAre() {
    assertEquals("play B D4", GtpKomi.playable("play B D4"));
    assertEquals("komi x", GtpKomi.playable("komi x"));
    assertEquals("komi 0", GtpKomi.playable("komi 0"));
    assertEquals("komi 0", GtpKomi.playable("komi 0.2"));
    assertEquals("komi 150.0", GtpKomi.playable("komi 361"));
    assertEquals("komi -3.5", GtpKomi.playable("komi -3.5"));
  }

  private static String sent(boolean kataGo, String command) throws Exception {
    Leelaz previousEngine = Lizzie.leelaz;
    Config previousConfig = Lizzie.config;
    try {
      Lizzie.config = allocateConfig();
      Leelaz engine = new Leelaz("");
      Lizzie.leelaz = engine;
      engine.isKatago = kataGo;
      ByteArrayOutputStream output = new ByteArrayOutputStream();
      engine.installFreshCommandOutputForTest(output);
      engine.sendCommand(command);
      String text = output.toString(StandardCharsets.UTF_8);
      assertTrue(text.endsWith("\n"), text);
      return text.replaceFirst("^\\d+ ", "");
    } finally {
      Lizzie.leelaz = previousEngine;
      Lizzie.config = previousConfig;
    }
  }

  private static Config allocateConfig() throws Exception {
    Field field = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
    field.setAccessible(true);
    return (Config) ((sun.misc.Unsafe) field.get(null)).allocateInstance(Config.class);
  }
}
