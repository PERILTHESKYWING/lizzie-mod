package featurecat.lizzie.gui;

import featurecat.lizzie.Config;
import featurecat.lizzie.Lizzie;
import java.util.ResourceBundle;
import javax.swing.AbstractButton;
import javax.swing.JMenu;

/**
 * View → Appearance → the 仙境 look. Turning it on moves to the light chrome it is built on (so the
 * Apple-style and Morandi switches go off); turning one of those on turns it off again.
 */
final class XianjingToggle {
  /** What the switch needs from the app; the live one is {@link #live}. */
  interface Host {
    Config config();

    /** Saves config.txt. */
    void save();

    /** Reads the theme again, so the look's colours come in or go back to the theme's. */
    void reloadTheme();

    /** Reads the theme again, resets the look and feel and repaints the window. */
    void restyle();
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
        LizzieFrame frame = Lizzie.frame;
        if (frame != null) frame.refreshPanelColors();
        if (LizzieFrame.toolbar != null) {
          LizzieFrame.toolbar.refreshComponentStyles();
          LizzieFrame.toolbar.repaint();
        }
      }
    };
  }

  /** Adds the switch under {@code apple} and {@code classic}, which it keeps consistent. */
  static AbstractButton install(
      JMenu menu, ResourceBundle bundle, AbstractButton apple, AbstractButton classic, Host host) {
    JFontCheckBoxMenuItem item = new JFontCheckBoxMenuItem(bundle.getString("Menu.xianjingStyle"));
    item.setSelected(host.config().xianjingStyle);
    item.addActionListener(
        e -> {
          set(host, item.isSelected());
          apple.setSelected(host.config().isAppleStyle);
          classic.setSelected(!host.config().useMorandiColors);
        });
    // Swing calls the newest listener first: the Apple-style or classic switch has not run yet,
    // so only the 仙境 part changes here and that switch restyles the window itself.
    apple.addActionListener(
        e -> {
          if (apple.isSelected() && host.config().xianjingStyle) {
            host.config().xianjingStyle = false;
            host.config().uiConfig.put(XianjingStyle.CONFIG_KEY, false);
            host.reloadTheme();
            item.setSelected(false);
          }
        });
    classic.addActionListener(
        e -> {
          if (!classic.isSelected() && host.config().xianjingStyle) {
            host.config().xianjingStyle = false;
            host.config().uiConfig.put(XianjingStyle.CONFIG_KEY, false);
            host.reloadTheme();
            item.setSelected(false);
          }
        });
    menu.add(item);
    return item;
  }

  /** Switches the look and everything it depends on, then saves and restyles. */
  static void set(Host host, boolean on) {
    Config config = host.config();
    config.xianjingStyle = on;
    config.uiConfig.put(XianjingStyle.CONFIG_KEY, on);
    if (on) {
      config.isAppleStyle = false;
      config.uiConfig.put("is-apple-style", false);
      config.useMorandiColors = false;
      config.uiConfig.put("use-morandi-colors", false);
    }
    host.save();
    host.restyle();
  }
}
