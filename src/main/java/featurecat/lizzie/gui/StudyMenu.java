package featurecat.lizzie.gui;

import java.awt.Color;
import java.awt.Component;
import java.awt.Font;
import java.util.ArrayList;
import java.util.List;
import java.util.ResourceBundle;
import java.util.function.Supplier;
import javax.swing.JCheckBoxMenuItem;
import javax.swing.JMenuItem;
import javax.swing.JPopupMenu;
import javax.swing.event.MenuEvent;
import javax.swing.event.MenuListener;

/** The main menu's Train menu, made of {@link StudyItems}. */
final class StudyMenu {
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
    for (StudyItems.Item entry : StudyItems.ALL) {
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
      for (StudyItems.Item entry : StudyItems.ALL) {
        if (entry.id().equals(id)) box.setState(entry.state().test(home));
      }
    }
  }
}
