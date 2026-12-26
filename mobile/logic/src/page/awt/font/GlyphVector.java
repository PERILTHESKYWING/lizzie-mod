package page.awt.font;

import page.awt.geom.Rectangle2D;

/** Some letters, for the room their ink takes. */
public class GlyphVector {
  private final Rectangle2D ink;

  public GlyphVector(Rectangle2D ink) {
    this.ink = ink;
  }

  public Rectangle2D getVisualBounds() {
    return ink;
  }
}
