package page.awt.font;

/** How letters are set, for {@link page.awt.Font#deriveFont(java.util.Map)}. */
public final class TextAttribute {
  /** How much further apart than usual they stand, in parts of the letters' size. */
  public static final TextAttribute TRACKING = new TextAttribute();

  private TextAttribute() {}
}
