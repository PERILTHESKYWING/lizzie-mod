package featurecat.lizzie.util;

import java.awt.Font;
import java.awt.GraphicsEnvironment;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * Finds an installed font face that cannot show some text which the system's Dialog font can show
 * through its fallback fonts: the situation in which a typed name used to turn into boxes. On
 * Windows this is a Latin face such as Segoe UI against a Chinese name.
 */
public final class MissingGlyphs {
  /** A face and a text it lacks glyphs for. */
  public record Case(String family, String text) {}

  private static final Set<String> LOGICAL =
      Set.of("dialog", "dialoginput", "serif", "sansserif", "monospaced");

  private static final List<String> TEXTS =
      List.of(
          "柯洁 李昌镐",
          "井山裕太",
          "이세돌",
          "ภาษาไทย",
          "Ελληνικά",
          "Привет",
          "עברית",
          "ქართული",
          "Հայերեն",
          "★☆♞");

  private static final List<String> PREFERRED =
      List.of("Segoe UI", "Arial", "Inter", "Liberation Sans", "DejaVu Sans", "Lato");

  private MissingGlyphs() {}

  public static Optional<Case> find() {
    Font dialog = new Font(Font.DIALOG, Font.PLAIN, 14);
    String[] installed =
        GraphicsEnvironment.getLocalGraphicsEnvironment().getAvailableFontFamilyNames(Locale.ROOT);
    for (String text : TEXTS) {
      if (dialog.canDisplayUpTo(text) >= 0) continue;
      for (String family : PREFERRED) {
        if (lacks(installed, family, text)) return Optional.of(new Case(family, text));
      }
      for (String family : installed) {
        if (lacks(installed, family, text)) return Optional.of(new Case(family, text));
      }
    }
    return Optional.empty();
  }

  private static boolean lacks(String[] installed, String family, String text) {
    if (LOGICAL.contains(family.toLowerCase(Locale.ROOT))) return false;
    boolean present = false;
    for (String name : installed) present |= name.equals(family);
    if (!present) return false;
    Font face = new Font(family, Font.PLAIN, 14);
    return face.getFamily(Locale.ROOT).equals(family) && face.canDisplayUpTo(text) >= 0;
  }
}
