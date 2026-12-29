package featurecat.lizzie.analysis;

import java.util.Locale;
import java.util.ResourceBundle;

/** What a score between two engines says about them; games without a winner say nothing. */
record EngineGameScore(int firstWins, int secondWins) {

  private int decided() {
    return firstWins + secondWins;
  }

  private double rate() {
    return decided() == 0 ? 0 : firstWins / (double) decided();
  }

  /** The first engine's share of the decided games, in percent. */
  String winrate() {
    return percent(rate());
  }

  /** The Wilson interval of that share, {@code sigmas} standard errors wide each way. */
  String interval(int sigmas) {
    if (decided() == 0) return "-";
    return percent(centre(sigmas)) + "% ± " + percent(spread(sigmas)) + "%";
  }

  private double centre(int sigmas) {
    double z2 = sigmas * sigmas;
    return (rate() + z2 / (2.0 * decided())) / (1.0 + z2 / decided());
  }

  private double spread(int sigmas) {
    double n = decided();
    double z2 = sigmas * sigmas;
    return sigmas * Math.sqrt(rate() * (1.0 - rate()) / n + z2 / (4.0 * n * n)) / (1.0 + z2 / n);
  }

  /** The second engine's Elo rating when the first one has 0, with its two-sigma error. */
  private String elo(ResourceBundle texts) {
    if (decided() == 0) return "-";
    if (firstWins == 0 || secondWins == 0) return texts.getString("EngineGameInfo.elo100Wr");
    double elo = elo(rate());
    double edge = rate() > 0.5 ? centre(2) + spread(2) : centre(2) - spread(2);
    return (elo > 0 ? "+" : "")
        + number(elo)
        + " ± "
        + number(Math.abs(elo(edge) - elo))
        + (decided() < 50 ? "?(" + texts.getString("EngineGameInfo.notEnoughGames") + ")" : "");
  }

  private static double elo(double firstRate) {
    return Math.log10(1.0 / firstRate - 1.0) * 400;
  }

  String statistics(ResourceBundle texts) {
    return texts.getString("EngineGameInfo.secondEngineElo")
        + elo(texts)
        + "\r\n"
        + texts.getString("EngineGameInfo.oneStdev")
        + interval(1)
        + "\r\n"
        + texts.getString("EngineGameInfo.twoStdev")
        + interval(2)
        + "\r\n"
        + texts.getString("EngineGameInfo.threeStdev")
        + interval(3)
        + "\r\n";
  }

  private static String percent(double share) {
    return number(share * 100);
  }

  private static String number(double value) {
    return String.format(Locale.ENGLISH, "%.2f", value);
  }
}
