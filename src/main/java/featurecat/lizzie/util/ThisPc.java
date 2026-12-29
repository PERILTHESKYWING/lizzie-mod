package featurecat.lizzie.util;

import com.sun.jna.Native;
import com.sun.jna.platform.win32.Kernel32;
import com.sun.jna.platform.win32.User32;
import com.sun.jna.platform.win32.WinBase;
import com.sun.jna.platform.win32.WinUser;
import com.sun.jna.ptr.IntByReference;
import com.sun.jna.win32.StdCallLibrary;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Whether somebody sits at this computer, and that it does not fall asleep while it works. */
public final class ThisPc {
  private static final Logger LOG = LoggerFactory.getLogger(ThisPc.class);

  private ThisPc() {}

  /** How long nobody touched the mouse or a key; 0 where the system does not say. */
  public static long untouchedMillis() {
    if (!OsPlatform.isWindows()) return 0;
    try {
      WinUser.LASTINPUTINFO last = new WinUser.LASTINPUTINFO();
      if (!User32.INSTANCE.GetLastInputInfo(last)) return 0;
      return since(last.dwTime, Kernel32.INSTANCE.GetTickCount());
    } catch (LinkageError e) {
      LOG.debug("Windows does not say when somebody was here", e);
      return 0;
    }
  }

  /**
   * Whether something fills the screen: a game, a film or a presentation. Nobody may have touched
   * anything for a while then, and still mind when the graphics card works for somebody else.
   */
  public static boolean isScreenFull() {
    if (!OsPlatform.isWindows()) return false;
    try {
      IntByReference state = new IntByReference();
      return Shell.INSTANCE.SHQueryUserNotificationState(state) == 0 && fills(state.getValue());
    } catch (LinkageError e) {
      LOG.debug("Windows does not say what is on the screen", e);
      return false;
    }
  }

  /** What Windows calls busy, running a full-screen game, and presentation mode. */
  static boolean fills(int state) {
    return state >= 2 && state <= 4;
  }

  /** The one call of Windows' shell that JNA has no name for. */
  private interface Shell extends StdCallLibrary {
    Shell INSTANCE = Native.load("shell32", Shell.class);

    int SHQueryUserNotificationState(IntByReference state);
  }

  /** Windows counts the milliseconds since it started in 32 bits, so the count begins anew. */
  static long since(int then, int now) {
    return Integer.toUnsignedLong(now - then);
  }

  /** Counts as if somebody touched the mouse just now, for the sleep but not for the screen. */
  public static void stayAwake() {
    if (!OsPlatform.isWindows()) return;
    try {
      Kernel32.INSTANCE.SetThreadExecutionState(WinBase.ES_SYSTEM_REQUIRED);
    } catch (LinkageError e) {
      LOG.debug("Windows may fall asleep", e);
    }
  }
}
