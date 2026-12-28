package featurecat.lizzie.analysis.gtp;

/** The komi KataGo takes: a whole or half number from -150 to 150. It refuses every other. */
public final class GtpKomi {
  private static final String KOMI = "komi ";

  private GtpKomi() {}

  /** The nearest komi KataGo takes. */
  public static double nearest(double komi) {
    return Math.max(-150, Math.min(150, Math.round(komi * 2) / 2.0));
  }

  /**
   * The command as KataGo takes it: a komi such as 7.3 (typed in, or from a kifu) becomes the
   * nearest one, since KataGo would refuse it and go on with the komi it had before. Every other
   * command stays as it is.
   */
  public static String playable(String command) {
    if (command == null || !command.startsWith(KOMI)) return command;
    try {
      double komi = Double.parseDouble(command.substring(KOMI.length()).trim());
      double nearest = nearest(komi);
      return nearest == komi ? command : KOMI + (nearest == 0.0 ? "0" : nearest);
    } catch (NumberFormatException notANumber) {
      return command;
    }
  }
}
