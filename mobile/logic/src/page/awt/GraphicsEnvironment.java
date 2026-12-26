package page.awt;

import java.util.Locale;

/** A page does not know the phone's typefaces; the browser finds one for what ours lack. */
public final class GraphicsEnvironment {
  private static final GraphicsEnvironment LOCAL = new GraphicsEnvironment();

  private GraphicsEnvironment() {}

  public static GraphicsEnvironment getLocalGraphicsEnvironment() {
    return LOCAL;
  }

  public String[] getAvailableFontFamilyNames(Locale locale) {
    return new String[0];
  }
}
