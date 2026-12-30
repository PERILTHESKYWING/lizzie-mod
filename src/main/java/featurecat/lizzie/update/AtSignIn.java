package featurecat.lizzie.update;

import com.sun.jna.platform.win32.Advapi32Util;
import com.sun.jna.platform.win32.Win32Exception;
import com.sun.jna.platform.win32.WinReg;
import featurecat.lizzie.logging.LogCategories;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Has Windows run a command whenever the user signs in. It is an entry of the user's own, which
 * needs no administrator and can be switched off under Settings → Apps → Startup.
 */
public final class AtSignIn {
  /**
   * The entry of the phone's helper. It goes before Lizzie becomes another version, which may not
   * know what it is asked to be then and open a window at every sign-in; one that knows writes it
   * again.
   */
  public static final String PHONE_HELPER = "LizzieYzy phone helper";

  private static final Logger LOG = LoggerFactory.getLogger(LogCategories.REMOTE);
  private static final String KEY = "Software\\Microsoft\\Windows\\CurrentVersion\\Run";

  /** The user's part of the Windows registry. */
  interface Registry {
    /** Null when there is no such value. */
    String get(String key, String name);

    void set(String key, String name, String value);

    void delete(String key, String name);
  }

  private final Registry registry;
  private final String name;

  /**
   * Outside the packaged app for Windows there is nothing to run, and nothing is touched.
   *
   * @param name what the entry is called; the user sees it in the list of start-up programs
   */
  public AtSignIn(String name) {
    this(name, BackgroundLizzie.launcher() == null ? null : new WindowsRegistry());
  }

  AtSignIn(String name, Registry registry) {
    this.name = name;
    this.registry = registry;
  }

  /** Makes {@code command} the one that runs. Returns whether it does. */
  public boolean run(String command) {
    if (registry == null) return false;
    try {
      if (command.equals(registry.get(KEY, name))) return true;
      registry.set(KEY, name, command);
      LOG.info("Windows runs this at every sign-in now: {}", command);
      return true;
    } catch (Win32Exception | LinkageError e) {
      LOG.warn("Windows does not take the start-up entry {}", name, e);
      return false;
    }
  }

  /** Nothing runs any more. */
  public void stop() {
    if (registry == null) return;
    try {
      if (registry.get(KEY, name) == null) return;
      registry.delete(KEY, name);
      LOG.info("The start-up entry {} is gone", name);
    } catch (Win32Exception | LinkageError e) {
      LOG.warn("The start-up entry {} stays", name, e);
    }
  }

  static final class WindowsRegistry implements Registry {
    @Override
    public String get(String key, String name) {
      return Advapi32Util.registryValueExists(WinReg.HKEY_CURRENT_USER, key, name)
          ? Advapi32Util.registryGetStringValue(WinReg.HKEY_CURRENT_USER, key, name)
          : null;
    }

    @Override
    public void set(String key, String name, String value) {
      Advapi32Util.registryCreateKey(WinReg.HKEY_CURRENT_USER, key);
      Advapi32Util.registrySetStringValue(WinReg.HKEY_CURRENT_USER, key, name, value);
    }

    @Override
    public void delete(String key, String name) {
      Advapi32Util.registryDeleteValue(WinReg.HKEY_CURRENT_USER, key, name);
    }
  }
}
