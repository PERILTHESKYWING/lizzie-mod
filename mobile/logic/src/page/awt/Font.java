package page.awt;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import page.awt.font.FontRenderContext;
import page.awt.font.GlyphVector;
import page.awt.font.TextAttribute;
import page.awt.geom.Rectangle2D;

public class Font {
  public static final int PLAIN = 0;
  public static final int BOLD = 1;
  public static final int TRUETYPE_FONT = 0;
  public static final String SANS_SERIF = "system-ui, sans-serif";
  public static final String SERIF = "serif";

  /** The typeface of the study tools, which the page loads before one opens. */
  private static final String STUDY = "'Lizzie Study', system-ui, sans-serif";

  /**
   * The brush writing of the name plates; the browser takes a letter from the first that has it.
   */
  private static final String PLATES =
      "'Lizzie Plates', 'Lizzie Names', 'Kaiti SC', 'STKaiti', serif";

  private final String name;
  private final int style;
  private final float size;
  private final float apart;

  public Font(String name, int style, int size) {
    this(name, style, (float) size, 0);
  }

  private Font(String name, int style, float size, float apart) {
    this.name = name;
    this.style = style;
    this.size = size;
    this.apart = apart;
  }

  /** The file is only its path: the page has the letters already, see logic.js. */
  public static Font createFont(int format, InputStream file)
      throws IOException, FontFormatException {
    String path = new String(file.readAllBytes(), StandardCharsets.UTF_8);
    String name = path.substring(path.lastIndexOf('/') + 1, path.lastIndexOf('.'));
    if (name.contains("Plates") || name.contains("Names")) return new Font(PLATES, PLAIN, 1);
    int style = name.contains("Bold") ? BOLD : PLAIN;
    if (name.startsWith("BarlowSemiCondensed")) return new Font(STUDY, style, 1);
    return new Font("'" + name + "', system-ui, sans-serif", style, 1);
  }

  /** The browser takes what the typeface lacks from the system's; only these scripts run larger. */
  public int canDisplayUpTo(String text) {
    if (name != STUDY) return -1;
    for (int i = 0; i < text.length(); i++) {
      char c = text.charAt(i);
      if (c >= 0x2e80 || c >= 0x0e00 && c < 0x1200) return i;
    }
    return -1;
  }

  public Font deriveFont(float size) {
    return new Font(name, style, size, apart);
  }

  public Font deriveFont(int style) {
    return new Font(name, style, size, apart);
  }

  public Font deriveFont(Map<TextAttribute, ?> set) {
    Object apart = set.get(TextAttribute.TRACKING);
    return new Font(name, style, size, apart == null ? this.apart : ((Number) apart).floatValue());
  }

  public Rectangle2D getStringBounds(String text, FontRenderContext context) {
    return new Rectangle2D.Double(0, 0, FontMetrics.width(this, text), size * 1.2);
  }

  public GlyphVector createGlyphVector(FontRenderContext context, String text) {
    return new GlyphVector(FontMetrics.ink(this, text));
  }

  public float getSize2D() {
    return size;
  }

  public int getSize() {
    return Math.round(size);
  }

  /** The room after every letter besides its own. */
  double tracking() {
    return apart * size;
  }

  float ascent() {
    return name == PLATES ? 1.16f : name == STUDY ? 1f : 0.93f;
  }

  float descent() {
    return name == PLATES ? 0.288f : name == STUDY ? 0.2f : 0.21f;
  }

  public String css() {
    String weight = name == PLATES ? "400 " : style == BOLD ? "700 " : "500 ";
    return weight + size + "px " + name;
  }

  public String css(double scale) {
    return deriveFont((float) (size * scale)).css();
  }
}
