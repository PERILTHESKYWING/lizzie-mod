package featurecat.lizzie.opponent;

import java.util.Arrays;
import java.util.List;

/** The opponents to choose from, in the order the setup sheet shows them. */
public final class OpponentStyles {
  /** Plays what players of its rank play, no more and no less. */
  public static final OpponentStyle NATURAL =
      new OpponentStyle() {
        @Override
        public String id() {
          return "natural";
        }

        @Override
        public double[] appeal(Turn turn) {
          double[] same = new double[turn.options().size()];
          Arrays.fill(same, 1.0);
          return same;
        }
      };

  public static final OpponentStyle FIGHTER = new FighterStyle();
  public static final OpponentStyle TERRITORY = new TerritoryStyle();
  public static final OpponentStyle INFLUENCE = new InfluenceStyle();
  public static final OpponentStyle SOLID = new SolidStyle();
  public static final OpponentStyle TEACHER = new TeacherStyle();

  /** Every style. A new one is added here. */
  public static final List<OpponentStyle> ALL =
      List.of(NATURAL, FIGHTER, TERRITORY, INFLUENCE, SOLID, TEACHER);

  private OpponentStyles() {}

  /** The style saved as {@code id}, or {@link #NATURAL} when there is none by that name. */
  public static OpponentStyle named(String id) {
    for (OpponentStyle style : ALL) {
      if (style.id().equals(id)) {
        return style;
      }
    }
    return NATURAL;
  }
}
