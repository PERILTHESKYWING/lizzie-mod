package featurecat.lizzie.gui;

import java.awt.Color;
import java.awt.Component;
import java.awt.Font;
import java.util.ArrayList;
import java.util.List;
import java.util.ResourceBundle;
import java.util.function.Consumer;
import java.util.function.Supplier;
import javax.swing.JMenuItem;
import javax.swing.JPopupMenu;

/** The main menu's Train menu: the tools that study the game on the board, and the drills. */
final class StudyMenu {
  /**
   * One item.
   *
   * @param id the function-search id ({@code TrainingFunctions})
   * @param key the string with its words
   */
  record Item(String id, String key, Consumer<StudyHome> action) {}

  static final List<Item> ITEMS =
      List.of(new Item("study.howHard", "Study.howHard", StudyHome::howHard));

  private StudyMenu() {}

  /** The menu for the main menu bar. */
  static JFontMenu menu(
      ResourceBundle bundle, Font font, Color foreground, Supplier<LizzieFrame> frame) {
    JFontMenu menu = new JFontMenu(bundle.getString("Study.menu"));
    menu.setFont(font);
    menu.setForeground(foreground);
    for (JMenuItem item : items(bundle, () -> frame.get().study)) menu.add(item);
    return menu;
  }

  /** The same items as a pop-up under {@code invoker}. */
  static void showPopup(ResourceBundle bundle, StudyHome home, Component invoker) {
    JPopupMenu popup = new JPopupMenu();
    for (JMenuItem item : items(bundle, () -> home)) popup.add(item);
    popup.show(invoker, 0, invoker.getHeight());
  }

  static List<JMenuItem> items(ResourceBundle bundle, Supplier<StudyHome> home) {
    List<JMenuItem> items = new ArrayList<>();
    for (Item entry : ITEMS) {
      JMenuItem item = new JFontMenuItem(bundle.getString(entry.key()));
      item.addActionListener(event -> entry.action().accept(home.get()));
      item.putClientProperty(AutoAnalyzeMenu.ACTION_PROPERTY, entry.id());
      items.add(item);
    }
    return items;
  }
}
