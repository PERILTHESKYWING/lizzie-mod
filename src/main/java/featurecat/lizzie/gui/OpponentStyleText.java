package featurecat.lizzie.gui;

import featurecat.lizzie.ghost.GhostStyle;
import featurecat.lizzie.opponent.OpponentStyle;
import java.util.Map;
import java.util.function.BinaryOperator;

/** What the app calls an {@link OpponentStyle}, and the line that says what to expect of it. */
final class OpponentStyleText {
  private static final Map<String, String[]> ENGLISH =
      Map.of(
          "natural", new String[] {"Natural", "Plays like a typical player of its rank."},
          "fighter", new String[] {"Fighter", "Cuts, contact and big fights."},
          "territory", new String[] {"Territory", "Corners and sides first, then living inside."},
          "influence", new String[] {"Influence", "Outside walls, big frames and the centre."},
          "solid", new String[] {"Solid", "Stays connected and lets you start the fights."},
          "teacher",
              new String[] {"Teacher", "Good moves that leave you a problem your rank can solve."},
          "ghost", new String[] {"Ghost", ""});

  private OpponentStyleText() {}

  static String name(BinaryOperator<String> text, OpponentStyle style) {
    return text.apply("HumanSlTraining.style." + style.id(), english(style)[0]);
  }

  static String hint(BinaryOperator<String> text, OpponentStyle style) {
    if (style instanceof GhostStyle ghost) {
      return GhostTool.name(ghost.ghost()) + " \u00b7 " + GhostSheet.learnt(ghost.ghost());
    }
    return text.apply("HumanSlTraining.style." + style.id() + ".hint", english(style)[1]);
  }

  private static String[] english(OpponentStyle style) {
    return ENGLISH.getOrDefault(style.id(), new String[] {style.id(), ""});
  }
}
