package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.Config;
import featurecat.lizzie.ConfigTestHelper;
import featurecat.lizzie.Lizzie;
import featurecat.lizzie.logging.WorkDirectoryEnvironment;
import featurecat.lizzie.phone.PhoneHost;
import featurecat.lizzie.phone.PhoneLink;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.ResourceBundle;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import javax.swing.SwingUtilities;
import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** What the phone gets with no window anywhere: {@code Lizzie.frame} and the board are null. */
class PhoneServiceTest {
  @TempDir Path folder;

  private final String before = System.getProperty(WorkDirectoryEnvironment.WORK_DIR_PROPERTY);
  private final ResourceBundle bundle = Lizzie.resourceBundle;
  private PhoneLink.Questions questions;

  private final PhoneHost.Vault vault =
      new PhoneHost.Vault() {
        private String kept;

        @Override
        public synchronized String read() {
          return kept;
        }

        @Override
        public synchronized void write(String identity) {
          kept = identity;
        }
      };

  @BeforeEach
  void computer() {
    System.setProperty(WorkDirectoryEnvironment.WORK_DIR_PROPERTY, folder.toString());
    Lizzie.resourceBundle = ResourceBundle.getBundle("l10n.DisplayStrings", Locale.US);
  }

  @AfterEach
  void restore() {
    if (before == null) System.clearProperty(WorkDirectoryEnvironment.WORK_DIR_PROPERTY);
    else System.setProperty(WorkDirectoryEnvironment.WORK_DIR_PROPERTY, before);
    Lizzie.resourceBundle = bundle;
  }

  private JSONObject ask(JSONObject question) throws Exception {
    CompletableFuture<JSONObject> answer = new CompletableFuture<>();
    questions.ask(
        question.put("id", 1),
        new PhoneLink.Phone() {
          @Override
          public void send(JSONObject said) {
            answer.complete(said);
          }

          @Override
          public boolean isGone() {
            return false;
          }
        });
    return answer.get(20, TimeUnit.SECONDS);
  }

  @Test
  void savedGamesAndProgressNeedNoWindow() throws Exception {
    Config config = ConfigTestHelper.createBootstrapped(folder);
    config.uiConfig.put(PhoneHome.ON, true).put(PhoneHome.AWAY, false);
    PhoneService[] made = {null};
    SwingUtilities.invokeAndWait(
        () -> {
          made[0] =
              new PhoneService(
                  () -> config,
                  vault,
                  (vault, port, about, changed) -> {
                    questions = about.apply(JSONObject::new);
                    return PhoneHost.alone(vault, port, about, changed);
                  },
                  () -> true);
          made[0].begin();
        });
    PhoneService service = made[0];
    try {
      assertEquals(0, service.asked());
      assertEquals(0, service.state().phones());
      JSONObject saved =
          ask(
              new JSONObject()
                  .put("do", "save")
                  .put("game", "abcd1234")
                  .put("day", "2026-12-29")
                  .put("title", "Try")
                  .put("sgf", "(;GM[1]SZ[19];B[pd])"));
      assertTrue(saved.isNull("error"), saved.toString());
      assertTrue(service.asked() > 0);
      Path game = folder.resolve("phone-games/2026-12-29 Try (abcd1234).sgf");
      assertEquals("(;GM[1]SZ[19];B[pd])", Files.readString(game).trim());
      JSONObject progress = new JSONObject();
      long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(20);
      while (progress.optString("missing").isEmpty() && System.nanoTime() < end) {
        progress = ask(new JSONObject().put("do", "progress").put("from", 0));
        assertTrue(progress.isNull("error"), progress.toString());
      }
      assertEquals("nobody", progress.getString("missing"), "there are no games yet");
    } finally {
      SwingUtilities.invokeAndWait(service::close);
      assertTrue(service.settle(20_000));
    }
  }
}
