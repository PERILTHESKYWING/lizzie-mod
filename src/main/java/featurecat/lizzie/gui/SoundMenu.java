package featurecat.lizzie.gui;

import featurecat.lizzie.Config;
import java.util.ResourceBundle;
import java.util.function.Supplier;
import javax.swing.JCheckBoxMenuItem;
import javax.swing.JMenu;
import javax.swing.event.MenuEvent;
import javax.swing.event.MenuListener;

/**
 * What the settings menu has about sound: the switch for all of it, and the music's own (the same
 * as in the Train menu), so that whoever wants the music to stop finds it here.
 */
final class SoundMenu {
  private SoundMenu() {}

  static void addTo(
      JMenu settings, ResourceBundle words, Supplier<Config> config, Supplier<StudyMusic> music) {
    JCheckBoxMenuItem all = new JFontCheckBoxMenuItem(words.getString("Menu.playSound"));
    all.putClientProperty(AutoAnalyzeMenu.ACTION_PROPERTY, "menu.playSound");
    all.addActionListener(
        event -> {
          SoundSwitch.turn(config.get(), !SoundSwitch.isOn(config.get()));
          // Off ends the music for good: whoever wants only the stones back is not surprised by it.
          music.get().setOn(false);
        });
    JCheckBoxMenuItem song = new JFontCheckBoxMenuItem(words.getString("Study.music"));
    song.addActionListener(event -> music.get().setOn(!music.get().isOn()));
    settings.add(all);
    settings.add(song);
    settings.addMenuListener(
        new MenuListener() {
          @Override
          public void menuSelected(MenuEvent event) {
            SoundSwitch.settle(config.get());
            all.setState(SoundSwitch.isOn(config.get()));
            song.setState(music.get().isOn());
          }

          @Override
          public void menuDeselected(MenuEvent event) {}

          @Override
          public void menuCanceled(MenuEvent event) {}
        });
  }
}
