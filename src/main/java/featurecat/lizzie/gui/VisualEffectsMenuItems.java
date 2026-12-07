package featurecat.lizzie.gui;

import featurecat.lizzie.Config;
import java.util.ResourceBundle;
import java.util.function.Consumer;
import java.util.function.Supplier;
import javax.swing.JMenu;
import javax.swing.event.MenuEvent;
import javax.swing.event.MenuListener;

/**
 * Switches for the board and graph effects: the policy glow (Suggestions menu), mistake dots on the
 * winrate curve and smooth animations (Winrate graph menu). Each is saved in the UI config and
 * shows its current state whenever its menu opens.
 */
final class VisualEffectsMenuItems {
  private VisualEffectsMenuItems() {}

  static void addTo(
      JMenu suggestions,
      JMenu winrateGraph,
      Config config,
      ResourceBundle bundle,
      Runnable refresh) {
    add(
        suggestions,
        bundle.getString("Menu.showCandidateGlow"),
        "show-candidate-glow",
        () -> config.showCandidateGlow,
        value -> config.showCandidateGlow = value,
        config,
        refresh);
    add(
        winrateGraph,
        bundle.getString("Menu.showMistakeDots"),
        "show-mistake-dots",
        () -> config.showMistakeDots,
        value -> config.showMistakeDots = value,
        config,
        refresh);
    add(
        winrateGraph,
        bundle.getString("Menu.smoothAnimations"),
        "smooth-animations",
        () -> config.smoothAnimations,
        value -> config.smoothAnimations = value,
        config,
        refresh);
  }

  static JFontCheckBoxMenuItem add(
      JMenu menu,
      String text,
      String key,
      Supplier<Boolean> state,
      Consumer<Boolean> setState,
      Config config,
      Runnable refresh) {
    JFontCheckBoxMenuItem item = new JFontCheckBoxMenuItem(text);
    item.setState(state.get());
    item.addActionListener(
        event -> {
          boolean value = !state.get();
          setState.accept(value);
          if (config.uiConfig != null) config.uiConfig.put(key, value);
          item.setState(value);
          refresh.run();
        });
    menu.addMenuListener(
        new MenuListener() {
          @Override
          public void menuSelected(MenuEvent event) {
            item.setState(state.get());
          }

          @Override
          public void menuDeselected(MenuEvent event) {}

          @Override
          public void menuCanceled(MenuEvent event) {}
        });
    menu.add(item);
    return item;
  }
}
