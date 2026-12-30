package featurecat.lizzie.gui;

import featurecat.lizzie.phone.PhoneGames;
import featurecat.lizzie.phone.PhoneHost;
import featurecat.lizzie.phone.PhonePlayers;
import featurecat.lizzie.phone.PhoneQuestions;
import featurecat.lizzie.study.StudyEngine;
import java.awt.Window;
import java.nio.file.Path;
import java.util.ResourceBundle;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;
import javax.swing.JMenuItem;
import javax.swing.SwingUtilities;

/**
 * The user's phone at this computer: remembers whether it may connect, opens the line at start-up,
 * and shows the window with the code to scan. Event thread only.
 */
final class PhoneHome {
  static final String ON = "phone-link";
  static final String AWAY = "phone-link-away";
  static final String ALWAYS = "phone-link-always";
  static final String PORT = "phone-link-port";

  /** Ports without a well-known use, below those systems hand out by themselves. */
  private static final int FIRST_PORT = 41_000;

  private static final int PORTS = 7_000;

  /** Who answers the phone while Lizzie is closed; both never do at once. */
  interface Relief {
    Relief NONE =
        new Relief() {
          @Override
          public boolean isPossible() {
            return false;
          }

          @Override
          public void take(Runnable then) {
            then.run();
          }

          @Override
          public void keep(boolean wanted) {}
        };

    boolean isPossible();

    /** Has the other one give way, then calls {@code then} on the event thread. */
    void take(Runnable then);

    /** Whether it is wanted once Lizzie closes, and whenever this computer starts. */
    void keep(boolean wanted);
  }

  private final StudySettings settings;
  private final Supplier<StudyEngine> engine;
  private final Supplier<Path> folder;
  private final PhoneHost.Vault vault;
  private final PhoneQuestions.More more;
  private PhoneHost.Maker maker = PhoneHost::new;
  private Relief relief = Relief.NONE;
  private PhoneGames games;
  private PhonePlayers players;
  private PhoneHost host;
  private PhoneDialog dialog;

  PhoneHome(
      StudySettings settings,
      Supplier<StudyEngine> engine,
      Supplier<Path> folder,
      PhoneHost.Vault vault) {
    this(settings, engine, folder, vault, question -> null);
  }

  /**
   * @param engine what thinks for the phone
   * @param folder where the phone's games are saved
   * @param more answers what the phone asks besides
   */
  PhoneHome(
      StudySettings settings,
      Supplier<StudyEngine> engine,
      Supplier<Path> folder,
      PhoneHost.Vault vault,
      PhoneQuestions.More more) {
    this.settings = settings;
    this.engine = engine;
    this.folder = folder;
    this.vault = vault;
    this.more = more;
  }

  /** Another way to make the host, before the first use. */
  PhoneHome with(PhoneHost.Maker maker) {
    this.maker = maker;
    return this;
  }

  /** Somebody who answers while Lizzie is closed, before the first use. */
  PhoneHome with(Relief relief) {
    this.relief = relief;
    return this;
  }

  /** The item in the Settings menu. */
  static JMenuItem menuItem(ResourceBundle bundle, Supplier<LizzieFrame> frame) {
    JMenuItem item = new JFontMenuItem(bundle.getString("Phone.menu"));
    item.putClientProperty(AutoAnalyzeMenu.ACTION_PROPERTY, "engine.phone");
    item.addActionListener(event -> frame.get().study.phone().show(frame.get()));
    return item;
  }

  /** Opens the line again when it was open before. */
  void begin() {
    if (isOn()) follow();
  }

  /** Does what the settings say. */
  private void follow() {
    if (isOn()) relief.take(() -> host().turn(isOn(), isAway()));
    else host().turn(false, isAway());
    relief.keep(isOn() && isAlways());
  }

  boolean isOn() {
    return settings.on(ON, false);
  }

  /** Whether the phone may also come from outside the home. */
  boolean isAway() {
    return settings.on(AWAY, true);
  }

  void turn(boolean on) {
    settings.put(ON, on);
    follow();
  }

  void setAway(boolean away) {
    settings.put(AWAY, away);
    follow();
  }

  /** Whether the phone can be answered while Lizzie is closed. */
  boolean mayAlways() {
    return relief.isPossible();
  }

  boolean isAlways() {
    return settings.on(ALWAYS, true);
  }

  void setAlways(boolean always) {
    settings.put(ALWAYS, always);
    follow();
  }

  void renew() {
    host().renew();
  }

  PhoneHost.State state() {
    return host().state();
  }

  Path games() {
    return folder.get();
  }

  void show(Window over) {
    if (dialog == null) dialog = new PhoneDialog(over, this);
    dialog.look();
    dialog.setVisible(true);
    dialog.toFront();
  }

  private PhoneHost host() {
    if (host == null) {
      games = new PhoneGames(folder.get());
      players = new PhonePlayers(new FoxImportSource()::findUid);
      host =
          maker.make(
              vault,
              port(),
              about -> new PhoneQuestions(engine.get(), games, players, about, more),
              () -> SwingUtilities.invokeLater(this::changed));
      Runtime.getRuntime().addShutdownHook(new Thread(host::close, "phone-host-close"));
    }
    return host;
  }

  /** One port for good, as the phone remembers it; another one on every computer of a home. */
  private int port() {
    int port = settings.number(PORT, 0);
    if (port < 1024 || port > 65_535) {
      port = FIRST_PORT + ThreadLocalRandom.current().nextInt(PORTS);
      settings.put(PORT, port);
    }
    return port;
  }

  private void changed() {
    if (dialog != null) dialog.look();
  }

  void close() {
    if (host == null) return;
    host.close();
    games.close();
    players.close();
  }
}
