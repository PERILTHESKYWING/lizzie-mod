package featurecat.lizzie.gui;

import featurecat.lizzie.training.GrillVerdict;
import java.awt.Color;

/** The phone's stand-in for the colours of Grill Me's verdicts; the page draws the rest. */
final class GrillMeStyle {
  static final Color CHECKING = new Color(0xb0, 0xb8, 0xaa);

  private GrillMeStyle() {}

  static Color verdictColor(GrillVerdict verdict, boolean gameMove) {
    if (gameMove) return new Color(0xfa, 0x8e, 0x76);
    return switch (verdict) {
      case PERFECT -> new Color(0x7a, 0xe0, 0xba);
      case GREAT -> new Color(0xa6, 0xdc, 0x7a);
      case GOOD -> new Color(0xe6, 0xd8, 0x70);
      case BETTER -> new Color(0xfa, 0xbc, 0x68);
      case MISS -> new Color(0xfa, 0x8e, 0x76);
    };
  }
}
