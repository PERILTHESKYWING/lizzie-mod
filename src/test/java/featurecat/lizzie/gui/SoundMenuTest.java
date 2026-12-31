package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.Config;
import featurecat.lizzie.ConfigTestHelper;
import featurecat.lizzie.music.Music;
import featurecat.lizzie.rules.BoardData;
import featurecat.lizzie.rules.BoardHistoryNode;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Locale;
import java.util.ResourceBundle;
import javax.swing.JCheckBoxMenuItem;
import javax.swing.JMenu;
import javax.swing.event.MenuEvent;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SoundMenuTest {
  @TempDir Path workDirectory;

  @Test
  void theMusicStandsBesideTheSwitchForAllSoundsAndFollowsIt() {
    Config config = ConfigTestHelper.createForTests(workDirectory);
    config.uiConfig = new JSONObject();
    config.playSound = true;
    FakeStudyDesk desk =
        new FakeStudyDesk(
            () -> {
              throw new IOException("no engine");
            });
    desk.config = config;
    desk.game.current = new BoardHistoryNode(BoardData.empty(19, 19));
    Music music = new Music(() -> false);
    StudyMusic switched = new StudyMusic(desk, () -> false, music);
    JMenu settings = new JMenu();
    SoundMenu.addTo(
        settings,
        ResourceBundle.getBundle("l10n.DisplayStrings", Locale.ROOT),
        () -> config,
        () -> switched);
    JCheckBoxMenuItem all = (JCheckBoxMenuItem) settings.getItem(0);
    JCheckBoxMenuItem song = (JCheckBoxMenuItem) settings.getItem(1);

    open(settings);
    assertTrue(all.getState());
    assertFalse(song.getState());

    song.doClick();
    assertTrue(music.isOn());
    open(settings);
    assertTrue(song.getState());

    all.doClick();
    assertFalse(config.playSound);
    assertFalse(config.uiConfig.getBoolean(SoundSwitch.KEY));
    assertFalse(music.isOn());
    open(settings);
    assertFalse(all.getState());
    assertFalse(song.getState());

    all.doClick();
    switched.look();
    open(settings);
    assertTrue(all.getState());
    assertFalse(song.getState(), "the sounds come back without the music");
    assertFalse(music.isOn());
    config.playSound = false; // as after a replay of moves that broke off
    open(settings);
    assertTrue(config.playSound);
    SoundSwitch.turn(config, false);
    assertEquals(2, settings.getItemCount());
  }

  private static void open(JMenu menu) {
    for (var listener : menu.getMenuListeners()) listener.menuSelected(new MenuEvent(menu));
  }
}
