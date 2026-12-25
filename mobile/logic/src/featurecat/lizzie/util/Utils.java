package featurecat.lizzie.util;

import org.teavm.jso.JSBody;

/** The phone's stand-in for the one of the desktop's helpers the tools use. */
public final class Utils {
  private Utils() {}

  /** Tells the player something. */
  @JSBody(params = "text", script = "window.lizzieSays(text);")
  public static native void showMsg(String text);
}
