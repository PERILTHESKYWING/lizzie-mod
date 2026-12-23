package featurecat.lizzie.study;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * What players of one rank (or of one year) play in a position: each likely move and how often it
 * is played, from 0 to 1, most played first. Moves they hardly ever play are left out.
 */
public record HumanView(Map<String, Double> shares) {
  /** Rarer moves than this say nothing about a rank. */
  static final double RARE = 0.002;

  static final int KEPT = 40;

  /** With its favourite move played less often than this, the network has no opinion. */
  static final double NO_OPINION = 0.06;

  public HumanView {
    Map<String, Double> sorted = new LinkedHashMap<>();
    shares.entrySet().stream()
        .sorted(
            Map.Entry.<String, Double>comparingByValue()
                .reversed()
                .thenComparing(Map.Entry.comparingByKey()))
        .limit(KEPT)
        .forEach(e -> sorted.put(e.getKey(), e.getValue()));
    shares = java.util.Collections.unmodifiableMap(sorted);
  }

  /** From the human policy of a {@code width} x {@code height} answer. */
  static HumanView of(double[] policy, int width, int height) {
    Map<String, Double> shares = new HashMap<>();
    for (int i = 0; i < policy.length; i++) {
      if (policy[i] < RARE) continue;
      shares.put(StudyQuery.name(i == width * height ? -1 : i, width, height), policy[i]);
    }
    return new HumanView(shares);
  }

  /** How often {@code move} is played. */
  public double share(String move) {
    if (move == null) return 0;
    String name = "pass".equalsIgnoreCase(move) ? "pass" : move.toUpperCase(Locale.ROOT);
    return shares.getOrDefault(name, 0.0);
  }

  /** The move played most often, or null for an empty view. */
  public String favourite() {
    return shares.isEmpty() ? null : shares.keySet().iterator().next();
  }

  /** The {@code count} most played moves. */
  public List<String> favourites(int count) {
    return shares.keySet().stream().limit(count).toList();
  }

  /** Whether the position is one this rank has a clear idea about. */
  public boolean hasOpinion() {
    return !shares.isEmpty() && share(favourite()) >= NO_OPINION;
  }
}
