package page.awt;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import page.awt.font.FontRenderContext;
import page.awt.geom.Rectangle2D;

public class Font {
  public static final int PLAIN = 0;
  public static final int BOLD = 1;
  public static final int TRUETYPE_FONT = 0;
  public static final String SANS_SERIF = "system-ui, sans-serif";

  /** The typeface of the study tools, which the page loads before one opens. */
  private static final String STUDY = "'Lizzie Study', system-ui, sans-serif";

  private final String name;
  private final int style;
  private final float size;

  public Font(String name, int style, int size) {
    this(name, style, (float) size);
  }

  private Font(String name, int style, float size) {
    this.name = name;
    this.style = style;
    this.size = size;
  }

  /** Stands for a font file of the desktop, whose letters the page already has. */
  public static InputStream file(String name) {
    return new ByteArrayInputStream(name.getBytes(StandardCharsets.UTF_8));
  }

  public static Font createFont(int format, InputStream file)
      throws IOException, FontFormatException {
    String name = new String(file.readAllBytes(), StandardCharsets.UTF_8);
    return new Font(STUDY, name.contains("Bold") ? BOLD : PLAIN, 1);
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
    return new Font(name, style, size);
  }

  public Font deriveFont(int style) {
    return new Font(name, style, size);
  }

  public Rectangle2D getStringBounds(String text, FontRenderContext context) {
    return new Rectangle2D.Double(0, 0, FontMetrics.width(this, text), size * 1.2);
  }

  public float getSize2D() {
    return size;
  }

  public int getSize() {
    return Math.round(size);
  }

  float ascent() {
    return name == STUDY ? 1f : 0.93f;
  }

  float descent() {
    return name == STUDY ? 0.2f : 0.21f;
  }

  public String css() {
    return (style == BOLD ? "700 " : "500 ") + size + "px " + name;
  }

  public String css(double scale) {
    return deriveFont((float) (size * scale)).css();
  }
}
