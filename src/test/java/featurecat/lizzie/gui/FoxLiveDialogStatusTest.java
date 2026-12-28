package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.fox.FoxLiveWatcher;
import featurecat.lizzie.fox.FoxShareLink;
import featurecat.lizzie.rules.BoardData;
import featurecat.lizzie.rules.BoardHistoryList;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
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
    dialog = allocate(FoxLiveDialog.class);
    set("statusLabel", status);
    set("stopButton", stop);
    set("bundle", ResourceBundle.getBundle("l10n.DisplayStrings", Locale.US));
    set("following", record);
    stop.setEnabled(true);
  }

  @SuppressWarnings("unchecked")
  private static <T> T allocate(Class<T> type) throws Exception {
    Field unsafe = Unsafe.class.getDeclaredField("theUnsafe");
    unsafe.setAccessible(true);
    return (T) ((Unsafe) unsafe.get(null)).allocateInstance(type);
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

  /**
   * The room closes while another game is on the board: the old game must not come back over it.
   */
  @Test
  void anotherGameOnTheBoardEndsTheFollowing() throws Exception {
    BoardHistoryList[] onBoard = {new BoardHistoryList(BoardData.empty(19, 19))};
    LizzieFrame frame = allocate(LoadingFrame.class);
    FoxLiveApply board = new FoxLiveApply(frame, () -> onBoard[0]);
    board.apply("(;SZ[19];B[dd])", 1, 19);
    set("board", board);
    set("frame", frame);
    set("live", true);
    assertTrue(dialog.isLive());

    onBoard[0] = new BoardHistoryList(BoardData.empty(19, 19)); // a file was opened

    assertFalse(dialog.isLive());
    Method changed =
        FoxLiveDialog.class.getDeclaredMethod(
            "stateChanged", FoxShareLink.class, FoxLiveWatcher.State.class);
    changed.setAccessible(true);
    changed.invoke(dialog, record, FoxLiveWatcher.State.NOT_FOUND);
    assertEquals("Stopped following.", status.getText());
    assertFalse(stop.isEnabled());
  }

  private static class LoadingFrame extends LizzieFrame {
    @Override
    public boolean loadSgfString(
        String sgf, int delay, boolean readKomi, boolean reset, Runnable afterLoad) {
      afterLoad.run();
      return true;
    }

    @Override
    public void lastMove() {}
  }
}
