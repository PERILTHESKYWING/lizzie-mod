package featurecat.lizzie.gui;

import java.awt.Color;
import java.awt.Component;
import java.awt.Font;
import java.util.ArrayList;
import java.util.List;
import java.util.ResourceBundle;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.function.Supplier;
import javax.swing.JCheckBoxMenuItem;
import javax.swing.JMenuItem;
import javax.swing.JPopupMenu;
import javax.swing.event.MenuEvent;
import javax.swing.event.MenuListener;

/** The main menu's Train menu: the tools that study the game on the board, and the drills. */
final class StudyMenu {
  /**
   * One item.
   *
   * @param id the function-search id ({@code TrainingFunctions})
   * @param key the string with its words
   * @param shortcut written after the words, or ""
   * @param state whether a switch is on; null for an item that is no switch
   */
  record Item(
      String id,
      String key,
      String shortcut,
      Predicate<StudyHome> state,
      Consumer<StudyHome> action) {
    Item(String id, String key, String shortcut, Consumer<StudyHome> action) {
      this(id, key, shortcut, null, action);
    }
  }

  static final List<Item> ITEMS =
      List.of(
          new Item("study.progress", "Progress.title", "", StudyHome::progress),
          new Item("study.howHard", "Study.howHard", "", StudyHome::howHard),
          new Item("study.worth", "Study.worth", "", StudyHome::worth),
          new Item("study.ask", "Study.ask", "", StudyHome::ask),
          new Item("study.proverbs", "Study.proverbs", "", StudyHome::proverbs),
          new Item("study.reel", "Study.reel", "", StudyHome::highlights),
          new Item("study.ages", "Study.ages", "", StudyHome::ages),
          new Item("study.live", "Study.live", "", StudyHome::guess),
          new Item("study.ghost", "Study.ghost", "", StudyHome::ghost),
          new Item("study.fox", "Study.fox", "", StudyHome::myGames),
          new Item("study.practice", "Study.practice", "", StudyHome::practice),
          new Item(
              "study.nextCritical",
              "Study.nextCritical",
              "Alt+\u2193",
              home -> home.critical(true)),
          new Item(
              "study.previousCritical",
              "Study.previousCritical",
              "Alt+\u2191",
              home -> home.critical(false)),
          new Item(
              "study.thinkFirst",
              "Study.thinkFirst",
              "",
              home -> home.thinkFirst().isOn(),
              home -> home.thinkFirst().setOn(!home.thinkFirst().isOn())),
          new Item(
              "study.music",
              "Study.music",
              "",
              home -> home.music().isOn(),
              home -> home.music().setOn(!home.music().isOn())));

  private StudyMenu() {}

  /** The menu for the main menu bar. */
  static JFontMenu menu(
      ResourceBundle bundle, Font font, Color foreground, Supplier<LizzieFrame> frame) {
    JFontMenu menu = new JFontMenu(bundle.getString("Study.menu"));
    menu.setFont(font);
    menu.setForeground(foreground);
    for (JMenuItem item : items(bundle, () -> frame.get().study)) menu.add(item);
    menu.addMenuListener(
        new MenuListener() {
          @Override
          public void menuSelected(MenuEvent event) {
            showStates(menu.getMenuComponents(), frame.get().study);
          }

          @Override
          public void menuDeselected(MenuEvent event) {}

          @Override
          public void menuCanceled(MenuEvent event) {}
        });
    return menu;
  }

  /** The same items as a pop-up under {@code invoker}. */
  static void showPopup(ResourceBundle bundle, StudyHome home, Component invoker) {
    JPopupMenu popup = new JPopupMenu();
    for (JMenuItem item : items(bundle, () -> home)) popup.add(item);
    showStates(popup.getComponents(), home);
    popup.show(invoker, 0, invoker.getHeight());
  }

  static List<JMenuItem> items(ResourceBundle bundle, Supplier<StudyHome> home) {
    List<JMenuItem> items = new ArrayList<>();
    for (Item entry : ITEMS) {
      String words = bundle.getString(entry.key());
      if (!entry.shortcut().isEmpty()) words += " (" + entry.shortcut() + ")";
      JMenuItem item =
          entry.state() == null ? new JFontMenuItem(words) : new JFontCheckBoxMenuItem(words);
      item.addActionListener(event -> entry.action().accept(home.get()));
      item.putClientProperty(AutoAnalyzeMenu.ACTION_PROPERTY, entry.id());
      items.add(item);
    }
    return items;
  }

  /** Ticks the switches that are on. */
  static void showStates(Component[] items, StudyHome home) {
    for (Component item : items) {
      if (!(item instanceof JCheckBoxMenuItem box)) continue;
      Object id = box.getClientProperty(AutoAnalyzeMenu.ACTION_PROPERTY);
      for (Item entry : ITEMS) {
        if (entry.id().equals(id)) box.setState(entry.state().test(home));
      }
    }
  }
}
