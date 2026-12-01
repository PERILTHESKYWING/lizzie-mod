package featurecat.lizzie.gui;

import java.awt.Font;
import java.awt.FontMetrics;
import java.awt.Graphics2D;
import java.awt.font.FontRenderContext;
import java.awt.font.TextAttribute;
import java.awt.font.TextLayout;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Fits a board label into a box and remembers the result.
 *
 * <p>The board renderers shrink a kerned font until the text is at most {@code maxWidth} wide and
 * {@code maxHeight} tall. With kerning on, Java2D builds a new {@link TextLayout} for every {@code
 * FontMetrics.stringWidth} and every {@code Graphics2D.drawString}, so one label used to be laid
 * out three or four times on every frame (move numbers, candidate winrates, visits, order badges).
 *
 * <p>The cache keeps the fitted font, its metrics and the layout. For a font with layout attributes
 * {@code drawString(text, x, y)} is exactly {@code new TextLayout(text, font,
 * g.getFontRenderContext()).draw(g, x, y)}, and the key includes the font render context
 * (transform, anti-aliasing and fractional-metrics hints), so drawing the cached layout gives the
 * same pixels. Colour, paint and composite are read from the graphics when the label is drawn.
 *
 * <p>Event thread only, one instance per renderer.
 */
final class FittedLabelCache {
  static final int MAX_ENTRIES = 1024;

  /** A label fitted for one font render context. */
  static final class Fitted {
    final Font font;

    /** {@code FontMetrics.stringWidth(text)} for the fitted font. */
    final int width;

    final int ascent;
    final int descent;
    private final String text;
    private final TextLayout layout;

    private Fitted(Font font, int width, int ascent, int descent, String text, TextLayout layout) {
      this.font = font;
      this.width = width;
      this.ascent = ascent;
      this.descent = descent;
      this.text = text;
      this.layout = layout;
    }

    /** Selects the fitted font on {@code g} and draws the label with its baseline at (x, y). */
    void draw(Graphics2D g, int x, int y) {
      g.setFont(font);
      if (layout != null) {
        layout.draw(g, x, y);
      } else {
        g.drawString(text, x, y);
      }
    }
  }

  private record Key(
      Font font, String text, float maxHeight, double maxWidth, FontRenderContext frc) {}

  private static final Map<TextAttribute, Object> KERNING =
      Map.of(TextAttribute.KERNING, TextAttribute.KERNING_ON);

  private final Map<Font, Font[]> kernedFonts = new HashMap<>();
  private final Map<Key, Fitted> entries =
      new LinkedHashMap<>(256, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Key, Fitted> eldest) {
          return size() > MAX_ENTRIES;
        }
      };

  /** A size-100 copy of {@code base} in {@code style} with kerning on, made once. */
  Font kerned(Font base, int style) {
    Font[] styles = kernedFonts.computeIfAbsent(base, ignored -> new Font[4]);
    int index = style & 3;
    if (styles[index] == null) {
      styles[index] = base.deriveFont(style, 100).deriveFont(KERNING);
    }
    return styles[index];
  }

  /** {@link #fit(Graphics2D, Font, String, float, double)} from the kerned {@code base}. */
  Fitted fit(Graphics2D g, Font base, int style, String text, float maxHeight, double maxWidth) {
    return fit(g, kerned(base, style), text, maxHeight, maxWidth);
  }

  /**
   * Draws {@code text} centred on {@code x}. {@code aboveOrBelow} -1 puts the top of the text at
   * {@code y}, 0 its vertical centre and 1 its bottom. Returns the fitted font, which stays
   * selected.
   */
  Font drawCentered(
      Graphics2D g,
      int x,
      int y,
      Font base,
      int style,
      String text,
      float maxHeight,
      double maxWidth,
      int aboveOrBelow) {
    Fitted label = fit(g, base, style, text, maxHeight, maxWidth);
    int height = label.ascent - label.descent;
    int verticalOffset = aboveOrBelow == -1 ? height / 2 : aboveOrBelow == 1 ? -height / 2 : 0;
    label.draw(g, x - label.width / 2, y + height / 2 + verticalOffset);
    return label.font;
  }

  /**
   * Returns {@code text} fitted from {@code font} (normally a size-100 kerned font) for the current
   * state of {@code g}.
   */
  Fitted fit(Graphics2D g, Font font, String text, float maxHeight, double maxWidth) {
    Objects.requireNonNull(text, "str is null");
    Key key = new Key(font, text, maxHeight, maxWidth, g.getFontRenderContext());
    Fitted fitted = entries.get(key);
    if (fitted == null) {
      fitted = compute(g, font, text, maxHeight, maxWidth);
      entries.put(key, fitted);
    }
    return fitted;
  }

  int size() {
    return entries.size();
  }

  /** The fitting the renderers have always done, measured once. */
  static Fitted compute(Graphics2D g, Font base, String text, float maxHeight, double maxWidth) {
    FontMetrics fm = g.getFontMetrics(base);
    Font font = base.deriveFont((float) (base.getSize2D() * maxWidth / fm.stringWidth(text)));
    font = font.deriveFont(Math.min(maxHeight, font.getSize()));
    fm = g.getFontMetrics(font);
    TextLayout layout =
        font.hasLayoutAttributes() && !text.isEmpty()
            ? new TextLayout(text, font, g.getFontRenderContext())
            : null;
    return new Fitted(font, fm.stringWidth(text), fm.getAscent(), fm.getDescent(), text, layout);
  }
}
