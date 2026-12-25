package featurecat.lizzie.progress;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.function.ToIntFunction;

/**
 * Whose own games say more about the player's level: a game against somebody whose strength is
 * known tells more than one against somebody who is only a rank on a server.
 *
 * @param known opponents who have enough graded games, or of whom Fox has no more
 * @param open opponents whose games are here and not all graded, the last met first
 * @param ask opponents Fox has to be asked about, the last met first
 */
public record Opponents(List<String> known, List<String> open, List<String> ask) {
  /**
   * Graded games after which more of them hardly help. One game of a player whose rank is not known
   * scatters by 2.9 ranks around it; with one game of the opponent's own that is 2.3, with three
   * 2.0, with five 1.9 (24 Fox games, b10 at 16 visits).
   */
  public static final int ENOUGH = 3;

  /** The player's newest games whose opponents are looked at: older ones have faded. */
  public static final int MEETINGS = 200;

  /** Somebody who is met again so many days later may have become another player. */
  static final int AGAIN_DAYS = 90;

  /**
   * A game against somebody.
   *
   * @param day null when it is not known
   */
  public record Meeting(String id, String name, LocalDate day) {}

  public int all() {
    return known.size() + open.size() + ask.size();
  }

  /** The same without asking for somebody whose games did not come. */
  public Opponents without(String name) {
    if (!ask.contains(name)) return this;
    List<String> done = new ArrayList<>(known);
    done.add(name);
    return new Opponents(done, open, ask.stream().filter(n -> !n.equals(name)).toList());
  }

  /**
   * @param meetings the player's Fox games, newest first
   * @param graded how many graded games somebody has
   * @param waiting how many games of somebody are here and can be graded
   * @param asked the day Fox was asked about somebody, or null
   */
  public static Opponents of(
      List<Meeting> meetings,
      ToIntFunction<String> graded,
      ToIntFunction<String> waiting,
      Function<String, LocalDate> asked) {
    Map<String, Meeting> last = new LinkedHashMap<>();
    for (Meeting m : meetings.subList(0, Math.min(MEETINGS, meetings.size()))) {
      if (!m.id().isEmpty()) last.putIfAbsent(m.id(), m);
    }
    List<String> known = new ArrayList<>();
    List<String> open = new ArrayList<>();
    List<String> ask = new ArrayList<>();
    for (Meeting m : last.values()) {
      LocalDate day = asked.apply(m.id());
      boolean again = day != null && m.day() != null && m.day().isAfter(day.plusDays(AGAIN_DAYS));
      int has = graded.applyAsInt(m.name());
      if (again) ask.add(m.name());
      else if (has >= ENOUGH) known.add(m.name());
      else if (day == null && has + waiting.applyAsInt(m.name()) < ENOUGH) ask.add(m.name());
      else (waiting.applyAsInt(m.name()) > 0 ? open : known).add(m.name());
    }
    return new Opponents(List.copyOf(known), List.copyOf(open), List.copyOf(ask));
  }
}
