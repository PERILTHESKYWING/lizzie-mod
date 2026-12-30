package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.zxing.BinaryBitmap;
import com.google.zxing.MultiFormatReader;
import com.google.zxing.NotFoundException;
import com.google.zxing.client.j2se.BufferedImageLuminanceSource;
import com.google.zxing.common.HybridBinarizer;
import featurecat.lizzie.phone.PhoneHost;
import featurecat.lizzie.phone.PhoneHost.Away;
import featurecat.lizzie.phone.PhoneHost.State;
import featurecat.lizzie.search.FunctionCatalog;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.ResourceBundle;
import java.util.concurrent.TimeUnit;
import javax.swing.JMenuItem;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class PhoneHomeTest {
  @TempDir Path folder;

  private String kept;
  private final PhoneHost.Vault vault =
      new PhoneHost.Vault() {
        @Override
        public synchronized String read() {
          return kept;
        }

        @Override
        public synchronized void write(String identity) {
          kept = identity;
        }
      };

  private final StudySettings settings = new StudySettings(() -> null);

  private PhoneHome home() {
    return new PhoneHome(settings, () -> null, () -> folder, vault).with(PhoneHost::alone);
  }

  private static State open(PhoneHome home) throws InterruptedException {
    long end = System.nanoTime() + TimeUnit.SECONDS.toNanos(20);
    while (home.state().code() == null && System.nanoTime() < end) Thread.sleep(5);
    assertNotNull(home.state().code());
    return home.state();
  }

  @Test
  void theLineOnlyOpensOnceTheUserWantsItAndThenAtEveryStart() throws Exception {
    PhoneHome home = home();
    home.begin();
    assertFalse(home.isOn());
    assertFalse(settings.on(PhoneHome.ON, false));
    assertEquals(0, settings.number(PhoneHome.PORT, 0));
    home.turn(true);
    String code = open(home).code();
    int port = settings.number(PhoneHome.PORT, 0);
    assertTrue(port >= 41_000 && port < 48_000, "port " + port);
    home.close();

    PhoneHome next = home();
    next.begin();
    assertEquals(code, open(next).code(), "the phone scanned it once and that is enough");
    next.close();
  }

  @Test
  void whoAnswersWhileLizzieIsClosedHearsWhatTheUserWants() throws Exception {
    List<String> heard = new ArrayList<>();
    PhoneHome.Relief relief =
        new PhoneHome.Relief() {
          @Override
          public boolean isPossible() {
            return true;
          }

          @Override
          public void take(Runnable then) {
            heard.add("take");
            then.run();
          }

          @Override
          public void keep(boolean wanted) {
            heard.add(wanted ? "keep" : "end");
          }
        };
    assertFalse(home().mayAlways());
    PhoneHome home = home().with(relief);
    assertTrue(home.mayAlways());
    home.begin();
    assertEquals(List.of(), heard, "whoever has no phone gets no helper");
    home.turn(true);
    open(home);
    home.setAlways(false);
    home.setAlways(true);
    home.turn(false);
    assertEquals(List.of("take", "keep", "take", "end", "take", "keep", "end"), heard);
    home.close();
  }

  @Test
  void theMenuItemHasWordsAndIsFoundByFunctionSearch() {
    ResourceBundle bundle = ResourceBundle.getBundle("l10n.DisplayStrings", Locale.ROOT);
    JMenuItem item = PhoneHome.menuItem(bundle, () -> null);
    String id = (String) item.getClientProperty(AutoAnalyzeMenu.ACTION_PROPERTY);
    FunctionCatalog.Entry entry = FunctionCatalog.entry(id);
    assertEquals("Menu.settings", entry.pathKeys().get(0));
    assertEquals(bundle.getString(entry.titleKey()), item.getText());
    assertTrue(bundle.containsKey("FunctionSearch.description." + id));
    assertTrue(bundle.containsKey("FunctionSearch.aliases." + id));
  }

  private static State state(int phones, String failure, boolean taken, boolean lasting) {
    return new State(true, "code", phones, failure, taken, lasting, Away.WORKS);
  }

  @Test
  void theWindowSaysHowThingsStand() {
    assertEquals("Waiting for your phone", PhoneDialog.standing(state(0, null, false, true)));
    assertEquals("Your phone is connected", PhoneDialog.standing(state(1, null, false, true)));
    assertEquals("2 phones are connected", PhoneDialog.standing(state(2, null, false, true)));
    assertTrue(PhoneDialog.note(state(0, "in use", true, true)).startsWith("Another Lizzie"));
    assertTrue(PhoneDialog.note(state(0, "no network", false, true)).endsWith("no network"));
    assertTrue(PhoneDialog.note(state(0, null, false, false)).contains("a new one each time"));
    for (Away away : Away.values()) {
      String road = PhoneDialog.road(away);
      assertEquals(away == Away.OFF, road.isEmpty());
      assertFalse(road.startsWith("Phone."), road);
    }
  }

  private static BufferedImage paint(QrCode code) {
    BufferedImage image = new BufferedImage(300, 300, BufferedImage.TYPE_INT_RGB);
    code.setSize(300, 300);
    Graphics2D g = image.createGraphics();
    code.paint(g);
    g.dispose();
    return image;
  }

  @Test
  void aCameraReadsTheCode() throws NotFoundException {
    String text = PhoneDialog.APP + "A".repeat(150);
    QrCode code = new QrCode(300);
    code.show(text);
    BinaryBitmap seen =
        new BinaryBitmap(new HybridBinarizer(new BufferedImageLuminanceSource(paint(code))));
    assertEquals(text, new MultiFormatReader().decode(seen).getText());
    code.show("");
    assertEquals(Color.WHITE.getRGB(), paint(code).getRGB(40, 40), "nothing to scan any more");
  }
}
