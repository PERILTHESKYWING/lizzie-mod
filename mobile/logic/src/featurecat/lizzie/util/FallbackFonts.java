package featurecat.lizzie.util;

import java.awt.Font;

/** A browser finds the letters a typeface lacks by itself. */
public final class FallbackFonts {
  private FallbackFonts() {}

  public static Font of(String name, int style, int size) {
    return new Font(name.equals("Serif") ? Font.SERIF : Font.SANS_SERIF, style, size);
  }
}
