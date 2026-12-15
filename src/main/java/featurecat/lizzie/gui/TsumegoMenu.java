package featurecat.lizzie.gui;

import featurecat.lizzie.Config;
import featurecat.lizzie.Lizzie;
import java.awt.Color;
import java.awt.Component;
import java.awt.Font;
import java.util.ResourceBundle;
import java.util.function.Supplier;
import javax.swing.JMenuItem;
import javax.swing.JPopupMenu;

/**
 * The main menu's Tsumego menu: the exact ko-aware solver, the problem creator, the KataGo hunt for
 * big problems and capturing a problem from the screen. These replace the old tsumego frame (fixed
 * ko threats around a frame for the engine), so they live in a menu of their own instead of behind
 * that dialog.
 */
final class TsumegoMenu {
  /** What the menu's items do; implemented by the main window. */
  interface Actions {
    void solve();

    void create();

    void hunt();

    void capture();
  }

  static final String SOLVE_SHORTCUT = " (Shift+E)";

  /** Function-search ids ({@code FunctionCatalog}) of the items. */
  static final String SOLVE_ID = "game.tsumego";

  static final String CREATE_ID = "tsumego.create";
  static final String HUNT_ID = "tsumego.hunt";
  static final String CAPTURE_ID = "menu.captureTsumeGo";

  private TsumegoMenu() {}

  /** The menu for the main menu bar. */
  static JFontMenu menu(ResourceBundle bundle, Font font, Color foreground, Actions actions) {
    JFontMenu menu = new JFontMenu(bundle.getString("Menu.tsumeGoBtn"));
    menu.setFont(font);
    menu.setForeground(foreground);
    for (JMenuItem item : items(bundle, actions)) {
      menu.add(item);
    }
    return menu;
  }

  /** The same items as a pop-up under {@code invoker} (the toolbar's Tsumego button). */
  static void showPopup(ResourceBundle bundle, Actions actions, Component invoker) {
    JPopupMenu popup = new JPopupMenu();
    for (JMenuItem item : items(bundle, actions)) {
      popup.add(item);
    }
    popup.show(invoker, 0, invoker.getHeight());
  }

  static JMenuItem[] items(ResourceBundle bundle, Actions actions) {
    JMenuItem solve = new JFontMenuItem(bundle.getString("TsumegoSolve.button") + SOLVE_SHORTCUT);
    solve.addActionListener(e -> actions.solve());
    JMenuItem create = new JFontMenuItem(bundle.getString("TsumegoCreate.button"));
    create.addActionListener(e -> actions.create());
    JMenuItem hunt = new JFontMenuItem(bundle.getString("TsumegoHunt.button"));
    hunt.addActionListener(e -> actions.hunt());
    JMenuItem capture = new JFontMenuItem(bundle.getString("Menu.captureTsumeGo"));
    capture.addActionListener(e -> actions.capture());
    solve.putClientProperty(AutoAnalyzeMenu.ACTION_PROPERTY, SOLVE_ID);
    create.putClientProperty(AutoAnalyzeMenu.ACTION_PROPERTY, CREATE_ID);
    hunt.putClientProperty(AutoAnalyzeMenu.ACTION_PROPERTY, HUNT_ID);
    capture.putClientProperty(AutoAnalyzeMenu.ACTION_PROPERTY, CAPTURE_ID);
    return new JMenuItem[] {solve, create, hunt, capture};
  }

  /**
   * The actions of the main window {@code frame} supplies (it may not exist yet when built). Built
   * once at start-up, so it also lets a hunt left running resume ({@link
   * TsumegoHuntDialog#resumeLater}).
   */
  static Actions of(Supplier<LizzieFrame> frame, ResourceBundle bundle) {
    Supplier<Config> settings = () -> Lizzie.config;
    TsumegoHuntDialog.resumeLater(bundle, settings);
    return new Actions() {
      @Override
      public void solve() {
        frame.get().openTsumego();
      }

      @Override
      public void create() {
        LizzieFrame owner = frame.get();
        TsumegoCreateDialog.open(owner, bundle, file -> owner.loadFile(file, false, false));
      }

      @Override
      public void hunt() {
        LizzieFrame owner = frame.get();
        TsumegoHuntDialog.open(owner, bundle, settings, file -> owner.loadFile(file, false, false));
      }

      @Override
      public void capture() {
        frame.get().openCaptureTsumego();
      }
    };
  }
}
