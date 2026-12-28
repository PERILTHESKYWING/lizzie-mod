package featurecat.lizzie.comeback;

import featurecat.lizzie.mygames.MyGame;
import featurecat.lizzie.study.AnswerLog;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * When the mistakes of the player's games come back: seven days after the game, then thirty days
 * after it was solved, then ninety. One that is solved after ninety days is gone for good; one that
 * is missed again starts over. A mistake from long ago has done its waiting already.
 */
public final class Comebacks {
  /** What an answer about an old mistake is kept as in {@link AnswerLog}. */
  public static final String KIND = "back";

  static final int[] WAITS = {7, 30, 90};

  /** So many come back in one day at most. */
  static final int A_DAY = 5;

  /**
   * How a mistake stands.
   *
   * @param passed how many of the waits it has passed
   * @param due when it comes back; null when it is gone for good
   */
  public record Standing(int passed, LocalDate due) {
    public boolean isGone() {
      return due == null;
    }
  }

  private final List<OldMistake> mistakes;
  private final Map<String, Standing> standings = new HashMap<>();
  private final List<AnswerLog.Answer> answers;
  private final ZoneId zone;

  /**
   * @param games the player's analysed games
   * @param answers every answer about an old mistake, the oldest first
   */
  public Comebacks(List<MyGame> games, List<AnswerLog.Answer> answers, ZoneId zone) {
    this.answers = List.copyOf(answers);
    this.zone = zone;
    this.mistakes = new ArrayList<>();
    for (MyGame game : games) {
      if (game.date() == null) continue;
      for (MyGame.Mistake m : game.biggest()) {
        mistakes.add(new OldMistake(game, game.date(), m.number(), m.move(), m.lost()));
      }
    }
    Map<String, List<AnswerLog.Answer>> about = new HashMap<>();
    for (AnswerLog.Answer answer : answers) {
      about.computeIfAbsent(answer.game(), k -> new ArrayList<>()).add(answer);
    }
    for (OldMistake mistake : mistakes) {
      standings.put(
          mistake.id(), standing(mistake.day(), about.getOrDefault(mistake.id(), List.of()), zone));
    }
  }

  static Standing standing(LocalDate day, List<AnswerLog.Answer> answers, ZoneId zone) {
    LocalDate since = day;
    int passed = 0;
    for (AnswerLog.Answer answer : answers) {
      LocalDate then = answer.at().atZone(zone).toLocalDate();
      // Solved on the phone and on the computer the same day is one time. A day less than it had to
      // wait is a journey to another time zone.
      if (answer.ok() && then.isBefore(since.plusDays(WAITS[passed] - 1))) continue;
      passed = answer.ok() ? Math.max(passed + 1, waited(since, then)) : 0;
      since = then;
      if (passed >= WAITS.length) return new Standing(WAITS.length, null);
    }
    return new Standing(passed, since.plusDays(WAITS[passed]));
  }

  /** How many of the waits lie between two days. */
  private static int waited(LocalDate from, LocalDate to) {
    long days = ChronoUnit.DAYS.between(from, to);
    int count = 0;
    while (count < WAITS.length && days >= WAITS[count]) count++;
    return count;
  }

  public Standing standing(OldMistake mistake) {
    return standings.get(mistake.id());
  }

  public boolean isEmpty() {
    return mistakes.isEmpty();
  }

  /** How many are gone for good. */
  public int gone() {
    return (int) standings.values().stream().filter(Standing::isGone).count();
  }

  /** How many still come back. */
  public int left() {
    return mistakes.size() - gone();
  }

  /** The mistakes that come back today, the costliest first, from as many games as possible. */
  public List<OldMistake> on(LocalDate today) {
    long done =
        answers.stream().filter(a -> a.at().atZone(zone).toLocalDate().equals(today)).count();
    List<OldMistake> due =
        mistakes.stream()
            .filter(m -> !standing(m).isGone() && !standing(m).due().isAfter(today))
            .sorted(Comparator.comparingDouble(m -> -m.lost()))
            .toList();
    List<OldMistake> chosen = new ArrayList<>();
    Set<String> games = new HashSet<>();
    for (OldMistake m : due) if (games.add(m.game().id())) chosen.add(m);
    for (OldMistake m : due) if (!chosen.contains(m)) chosen.add(m);
    return chosen.subList(0, (int) Math.max(0, Math.min(chosen.size(), A_DAY - done)));
  }

  /** The first day after {@code today} with something to do, or null. */
  public LocalDate after(LocalDate today) {
    LocalDate next = null;
    for (Standing standing : standings.values()) {
      if (standing.isGone()) continue;
      LocalDate due = standing.due().isAfter(today) ? standing.due() : today.plusDays(1);
      if (next == null || due.isBefore(next)) next = due;
    }
    return next;
  }
}
