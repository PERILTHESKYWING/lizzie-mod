package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.Config;
import featurecat.lizzie.ConfigTestHelper;
import java.awt.Rectangle;
import java.lang.reflect.Field;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LiveStudyDeskTest {
  @Test
  void itTellsWhenThePanelBesideTheBoardComesOrGoes() throws Exception {
    LizzieFrame frame = allocate(LizzieFrame.class);
    frame.mainPanel = new JPanel();
    LiveStudyDesk desk = new LiveStudyDesk(frame, () -> null, () -> null, () -> null);
    List<Rectangle> told = new ArrayList<>();
    desk.onRoom(() -> told.add(desk.window()));

    SwingUtilities.invokeAndWait(() -> frame.mainPanel.setBounds(0, 64, 1240, 910));
    SwingUtilities.invokeAndWait(() -> told.clear());
    SwingUtilities.invokeAndWait(() -> frame.mainPanel.setBounds(0, 64, 1600, 910));
    SwingUtilities.invokeAndWait(
        () -> assertEquals(List.of(new Rectangle(0, 64, 1600, 910)), told));
  }

  @Test
  void theSoundSwitchIsTheOneInTheSettings(@TempDir Path workDirectory) throws Exception {
    Config config = ConfigTestHelper.createForTests(workDirectory);
    config.uiConfig = new JSONObject().put("play-sound", false);
    config.playSound = false;
    LizzieFrame frame = allocate(LizzieFrame.class);
    LiveStudyDesk desk = new LiveStudyDesk(frame, () -> null, () -> null, () -> config);
    assertFalse(desk.soundOn());

    desk.turnSoundOn();

    assertTrue(desk.soundOn());
    assertTrue(config.playSound);
    assertTrue(config.uiConfig.getBoolean("play-sound"));
    SoundSwitch.turn(config, false);
    assertFalse(desk.soundOn());
  }

  @SuppressWarnings("unchecked")
  private static <T> T allocate(Class<T> type) throws Exception {
    Field field = sun.misc.Unsafe.class.getDeclaredField("theUnsafe");
    field.setAccessible(true);
    return (T) ((sun.misc.Unsafe) field.get(null)).allocateInstance(type);
  }
}
