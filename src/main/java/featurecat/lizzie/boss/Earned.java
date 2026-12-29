package featurecat.lizzie.boss;

/**
 * One of the three stones a won fight can bring.
 *
 * @param got whether the player got it
 */
public record Earned(Feat feat, boolean got) {
  /** What a stone is for; the ids name the words on the card. */
  public enum Feat {
    WON,
    /** No move was taken back. */
    KEPT,
    /** No move was a mistake. */
    CLEAN,
    /** The Fox had the player twice at most. */
    TWICE,
    /** The Fox never had them. */
    NEVER
  }
}
