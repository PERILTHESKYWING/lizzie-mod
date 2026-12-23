package featurecat.lizzie.gui;

import featurecat.lizzie.Config;
import featurecat.lizzie.Lizzie;
import java.util.ResourceBundle;
import javax.swing.AbstractButton;
import javax.swing.JMenu;
import javax.swing.SwingUtilities;

/**
 * View → Appearance → the 仙境 look. Turning it on moves to the dark (Apple-style) chrome it is built
 * on (that switch goes on and Morandi off, and both come back as they were when it is turned off
 * again); turning Apple-style off or picking classic turns it off.
 */
final class XianjingToggle {
  /** uiConfig keys keeping the Apple-style and Morandi switches as they were before the look. */
  static final String APPLE_BEFORE_KEY = "xianjing-apple-style-before";

  static final String MORANDI_BEFORE_KEY = "xianjing-morandi-before";

  /** What the switch needs from the app; the live one is {@link #live}. */
  interface Host {
    Config config();

    /** Saves config.txt. */
    void save();

    /** Reads the theme again, so the look's colours come in or go back to the theme's. */
    void reloadTheme();

    /** Reads the theme again, resets the look and feel and repaints the window. */
    void restyle();

    /**
     * Once the window has been restyled, gives the comment pane the theme's colours again (it only
     * takes them when it is made, so it would keep the old look's text colour) and redraws the
     * variation tree, whose moves are kept drawn in the old look's colours until it changes.
     */
    void restyleLater();
  }

  private XianjingToggle() {}

  /** The app's own host; {@code save} writes config.txt. */
  static Host live(Runnable save) {
    return new Host() {
      @Override
      public Config config() {
        return Lizzie.config;
      }

      @Override
      public void save() {
        save.run();
      }

      @Override
      public void reloadTheme() {
        config().readThemeVaule(false);
      }

      @Override
      public void restyle() {
        reloadTheme();
        Lizzie.resetLookAndFeel();
        AppleStyleSupport.refreshMainChrome();
        LizzieFrame frame = frame();
        if (frame != null) frame.refreshPanelColors();
        if (LizzieFrame.toolbar != null) {
          LizzieFrame.toolbar.refreshComponentStyles();
          LizzieFrame.toolbar.repaint();
        }
      }

      @Override
      public void restyleLater() {
        // Later, so it comes after the Apple-style or classic switch has restyled the window.
        SwingUtilities.invokeLater(
            () -> {
              LizzieFrame frame = frame();
              if (frame == null) return;
              frame.resetCommentComponent();
              frame.redrawTree = true;
              frame.refresh();
            });
      }
    };
  }

  private static LizzieFrame frame() {
    return Lizzie.frame;
  }

  /** Adds the switch under {@code apple} and {@code classic}, which it keeps consistent. */
  static AbstractButton install(
      JMenu menu, ResourceBundle bundle, AbstractButton apple, AbstractButton classic, Host host) {
    JFontCheckBoxMenuItem item = new JFontCheckBoxMenuItem(bundle.getString("Menu.xianjingStyle"));
    item.setSelected(host.config().xianjingStyle);
    showOthers(host.config(), apple, classic);
    item.addActionListener(
        e -> {
          set(host, item.isSelected());
          showOthers(host.config(), apple, classic);
        });
    // Swing calls the newest listener first: the Apple-style or classic switch has not run yet,
    // so only the 仙境 part changes here and that switch restyles the window itself.
    apple.addActionListener(
        e -> {
          if (!apple.isSelected() && host.config().xianjingStyle) {
            turnOffForAnotherLook(host);
            item.setSelected(false);
            classic.setSelected(!host.config().useMorandiColors);
          }
        });
    classic.addActionListener(
        e -> {
          if (host.config().xianjingStyle) {
            turnOffForAnotherLook(host);
            item.setSelected(false);
          }
        });
    menu.add(item);
    return item;
  }

  /** The other switches as the menu shows them: the look is dark, so it never reads as classic. */
  private static void showOthers(Config config, AbstractButton apple, AbstractButton classic) {
    apple.setSelected(config.isAppleStyle);
    classic.setSelected(!config.useMorandiColors && !config.xianjingStyle);
  }

  /** Apple-style went off or classic was picked: that switch restyles the window itself. */
  private static void turnOffForAnotherLook(Host host) {
    Config config = host.config();
    config.xianjingStyle = false;
    config.uiConfig.put(XianjingStyle.CONFIG_KEY, false);
    config.uiConfig.remove(APPLE_BEFORE_KEY);
    config.uiConfig.remove(MORANDI_BEFORE_KEY);
    XianjingStyle.forgetImages();
    host.reloadTheme();
    host.restyleLater();
  }

  /**
   * Switches the look and everything it depends on, then saves and restyles. Turning it off brings
   * back the Apple-style and Morandi switches as they were when it was turned on.
   */
  static void set(Host host, boolean on) {
    Config config = host.config();
    if (on && !config.xianjingStyle) {
      config.uiConfig.put(APPLE_BEFORE_KEY, config.isAppleStyle);
      config.uiConfig.put(MORANDI_BEFORE_KEY, config.useMorandiColors);
    }
    config.xianjingStyle = on;
    config.uiConfig.put(XianjingStyle.CONFIG_KEY, on);
    if (on) {
      config.isAppleStyle = true;
      config.uiConfig.put("is-apple-style", true);
      config.useMorandiColors = false;
      config.uiConfig.put("use-morandi-colors", false);
    } else {
      config.isAppleStyle = config.uiConfig.optBoolean(APPLE_BEFORE_KEY, false);
      config.uiConfig.put("is-apple-style", config.isAppleStyle);
      if (config.uiConfig.has(MORANDI_BEFORE_KEY)) {
        config.useMorandiColors = config.uiConfig.optBoolean(MORANDI_BEFORE_KEY, false);
        config.uiConfig.put("use-morandi-colors", config.useMorandiColors);
      }
      config.uiConfig.remove(APPLE_BEFORE_KEY);
      config.uiConfig.remove(MORANDI_BEFORE_KEY);
      XianjingStyle.forgetImages();
    }
    host.save();
    host.restyle();
    host.restyleLater();
  }
}
