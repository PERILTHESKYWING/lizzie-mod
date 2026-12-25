package page.swing;

import page.awt.Insets;
import page.swing.border.Border;

public final class BorderFactory {
  private BorderFactory() {}

  public static Border createEmptyBorder() {
    return createEmptyBorder(0, 0, 0, 0);
  }

  public static Border createEmptyBorder(int top, int left, int bottom, int right) {
    return () -> new Insets(top, left, bottom, right);
  }
}
