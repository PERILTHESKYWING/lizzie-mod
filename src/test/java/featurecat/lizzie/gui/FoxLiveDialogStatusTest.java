package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.fox.FoxShareLink;
import java.lang.reflect.Field;
import java.util.Locale;
import java.util.ResourceBundle;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.SwingUtilities;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import sun.misc.Unsafe;

/** The status line of the Fox Live window (built without its native window). */
class FoxLiveDialogStatusTest {
  private final JLabel status = new JLabel();
  private final JButton stop = new JButton();
  private final FoxShareLink record =
      FoxShareLink.find("https://h5.foxwq.com/yehunewshare/?chessid=123456");
  private FoxLiveDialog dialog;

  @BeforeEach
  void dialog() throws Exception {
    Field unsafe = Unsafe.class.getDeclaredField("theUnsafe");
    unsafe.setAccessible(true);
    dialog = (FoxLiveDialog) ((Unsafe) unsafe.get(null)).allocateInstance(FoxLiveDialog.class);
    set("statusLabel", status);
    set("stopButton", stop);
    set("bundle", ResourceBundle.getBundle("l10n.DisplayStrings", Locale.US));
    set("following", record);
    stop.setEnabled(true);
  }

  private void set(String name, Object value) throws Exception {
    Field field = FoxLiveDialog.class.getDeclaredField(name);
    field.setAccessible(true);
    field.set(dialog, value);
  }

  @Test
  void aRecordThatCannotBeFetchedSaysSo() throws Exception {
    SwingUtilities.invokeAndWait(
        () ->
            dialog.loadRecord(
                record,
                chessId -> {
                  throw new RuntimeException("no connection");
                }));
    for (Thread thread : Thread.getAllStackTraces().keySet()) {
      if (thread.getName().equals("fox-record")) thread.join(10_000);
    }
    SwingUtilities.invokeAndWait(() -> {});

    assertEquals("Couldn't load the game record from Fox.", status.getText());
    assertFalse(stop.isEnabled());
  }

  @Test
  void aFinishedGameOpenedAfterALiveOneIsNotLive() throws Exception {
    set("live", true);

    SwingUtilities.invokeAndWait(() -> dialog.loadRecord(record, chessId -> ""));

    assertFalse(dialog.isLive());
  }

  @Test
  void stoppingSaysSoAndASecondStopKeepsTheLine() throws Exception {
    SwingUtilities.invokeAndWait(
        () -> {
          status.setText("Watching live.");
          dialog.stopFollowing();
          assertEquals("Stopped following.", status.getText());
          assertFalse(stop.isEnabled());

          status.setText("The game has finished.");
          dialog.stopFollowing();
          assertTrue(status.getText().startsWith("The game has finished"));
        });
  }
}
