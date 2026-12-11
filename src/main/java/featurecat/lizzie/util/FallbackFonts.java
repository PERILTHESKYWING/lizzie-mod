package featurecat.lizzie.util;

import java.awt.Font;
import javax.swing.text.StyleContext;

/**
 * Fonts that never draw boxes for characters the chosen face lacks.
 *
 * <p>Java only falls back to other fonts for its logical fonts (Dialog, SansSerif, ...). A font
 * opened by its own name, such as Segoe UI, draws an empty box for every Chinese, Japanese or
 * Korean character it does not have, so a player name typed in Chinese came out as a row of boxes.
 * Swing's {@link StyleContext} builds the font that Windows' own look and feel uses for desktop
 * fonts: the named face first, then every face of the logical Dialog font for whatever it is
 * missing. Latin text keeps the named face and its exact metrics.
 */
public final class FallbackFonts {
  /** Owned by this class so other code's use of the shared default context cannot race with it. */
  private static final StyleContext FONTS = new StyleContext();

  private FallbackFonts() {}

  /**
   * The named face at this style and size, falling back to the system's fonts for any character it
   * cannot show. The result is a plain {@link Font}, not a UI resource, so a look-and-feel refresh
   * does not replace it.
   */
  public static Font of(String family, int style, int size) {
    Font font;
    synchronized (FONTS) {
      font = FONTS.getFont(family, style, size);
    }
    return font.deriveFont(style, (float) size);
  }
}
