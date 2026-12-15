package featurecat.lizzie.tsumego;

/**
 * What a life-and-death position is worth, in ko threats.
 *
 * <p>{@link #killThreats()} is how many more ko threats than the defender the attacker needs to
 * kill: {@link #ALWAYS} for a clean kill (净杀, wins even when the defender has threats without end,
 * searched as {@link ProofSearch#MANY}), {@link #NEVER} when even threats without end do not kill.
 * A direct ko the attacker takes first needs 0, one the defender takes first needs 1, and every
 * approach move the attacker must spend adds one more (缓一气劫 is worth one threat less than a direct
 * ko). Negative values mean the defender is the one who needs extra threats.
 *
 * <p>{@link #sekiThreats()} is the same count for the attacker to stop unconditional life, that is
 * to get at least seki (双活). A clean seki has kill {@link #NEVER} and seki {@link #ALWAYS}.
 *
 * <p>Values outside ±{@link #RANGE} are not searched: {@link #killThreats()} of {@code -RANGE}
 * means "this many or fewer", {@code RANGE} means "this many or more" (unless it is {@link
 * #NEVER}).
 */
public final class TsumegoOutcome {
  public static final int ALWAYS = Integer.MIN_VALUE;
  public static final int NEVER = Integer.MAX_VALUE;
  public static final int RANGE = 3;

  public enum Kind {
    /** 净杀: dead whatever the threats. */
    CLEAN_KILL,
    /** 劫杀/劫活: the result hangs on a ko. */
    KO,
    /** 双活: the attacker cannot kill but stops real life. */
    SEKI,
    /** A ko decides between seki and life. */
    KO_FOR_SEKI,
    /** 净活: alive whatever the threats. */
    CLEAN_LIFE,
    /** The search ran out of budget. */
    UNKNOWN
  }

  private final int killThreats;
  private final int sekiThreats;
  private final boolean complete;

  public TsumegoOutcome(int killThreats, int sekiThreats, boolean complete) {
    this.killThreats = killThreats;
    this.sekiThreats = sekiThreats;
    this.complete = complete;
  }

  public static TsumegoOutcome unknown() {
    return new TsumegoOutcome(NEVER, NEVER, false);
  }

  public int killThreats() {
    return killThreats;
  }

  public int sekiThreats() {
    return sekiThreats;
  }

  public boolean complete() {
    return complete;
  }

  public Kind kind() {
    if (!complete) {
      return Kind.UNKNOWN;
    }
    if (killThreats == ALWAYS) {
      return Kind.CLEAN_KILL;
    }
    if (killThreats != NEVER) {
      return Kind.KO;
    }
    if (sekiThreats == ALWAYS) {
      return Kind.SEKI;
    }
    if (sekiThreats != NEVER) {
      return Kind.KO_FOR_SEKI;
    }
    return Kind.CLEAN_LIFE;
  }

  /**
   * Negative when this outcome is better for the attacker than {@code other}: a kill that needs
   * fewer threats first, then seki that needs fewer threats.
   */
  public int compareForAttacker(TsumegoOutcome other) {
    int c = Integer.compare(killThreats, other.killThreats);
    return c != 0 ? c : Integer.compare(sekiThreats, other.sekiThreats);
  }

  @Override
  public boolean equals(Object o) {
    if (!(o instanceof TsumegoOutcome)) {
      return false;
    }
    TsumegoOutcome t = (TsumegoOutcome) o;
    return killThreats == t.killThreats && sekiThreats == t.sekiThreats && complete == t.complete;
  }

  @Override
  public int hashCode() {
    return killThreats * 31 + sekiThreats + (complete ? 1 : 0);
  }

  @Override
  public String toString() {
    return kind() + "(kill " + describe(killThreats) + ", seki " + describe(sekiThreats) + ")";
  }

  private static String describe(int threats) {
    if (threats == ALWAYS) {
      return "always";
    }
    if (threats == NEVER) {
      return "never";
    }
    return (threats > 0 ? "+" : "") + threats;
  }
}
