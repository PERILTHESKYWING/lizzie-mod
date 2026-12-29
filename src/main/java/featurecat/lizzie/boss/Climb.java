package featurecat.lizzie.boss;

import featurecat.lizzie.study.AnswerLog.Answer;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * How far up the player is, counted from the answers of the fights: nothing else is kept, so the PC
 * and the phone agree as soon as they share their answers. One mountain is one rank; it is behind
 * the player once everybody on it was beaten, the Immortal last.
 */
public final class Climb {
  /**
   * What happened between the player and one boss of the mountain.
   *
   * @param won how often the player won
   * @param lost how often they lost since they last won
   * @param marks how well they won at best, from 1 to 3; 0 before the first win
   */
  public record Record(int won, int lost, int marks) {
    static final Record NONE = new Record(0, 0, 0);

    Record and(Answer fight) {
      if (!fight.ok()) return new Record(won, lost + 1, marks);
      int now = fight.right().matches("[1-3]") ? Integer.parseInt(fight.right()) : 1;
      return new Record(won + 1, 0, Math.max(marks, now));
    }
  }

  private final int level;
  private final int first;
  private final Map<Boss, Record> records;
  private final int fights;

  private Climb(int level, int first, Map<Boss, Record> records, int fights) {
    this.level = level;
    this.first = first;
    this.records = records;
    this.fights = fights;
  }

  /**
   * @param fights the answers of kind {@link Fight#KIND}, oldest first
   * @param rank the player's rank, for the first mountain
   */
  public static Climb of(List<Answer> fights, int rank) {
    int first = fights.isEmpty() ? rank : fights.get(0).level();
    int level = first;
    while (level < TOP && beaten(fights, level).containsAll(EnumSet.allOf(Boss.class))) level++;
    Map<Boss, Record> records = new EnumMap<>(Boss.class);
    for (Answer fight : fights) {
      Boss boss = Boss.of(fight.answer());
      if (boss == null || fight.level() != level) continue;
      records.put(boss, records.getOrDefault(boss, Record.NONE).and(fight));
    }
    return new Climb(level, first, records, fights.size());
  }

  /** The last mountain: 9 dan. */
  private static final int TOP = 28;

  private static Set<Boss> beaten(List<Answer> fights, int level) {
    Set<Boss> beaten = EnumSet.noneOf(Boss.class);
    for (Answer fight : fights) {
      Boss boss = Boss.of(fight.answer());
      if (boss != null && fight.ok() && fight.level() == level) beaten.add(boss);
    }
    return beaten;
  }

  /** The rank of the mountain the player is on, as in {@link featurecat.lizzie.study.StudyRank}. */
  public int level() {
    return level;
  }

  /** How many mountains are behind the player. */
  public int climbed() {
    return level - first;
  }

  public boolean isNew() {
    return fights == 0;
  }

  public Record record(Boss boss) {
    return records.getOrDefault(boss, Record.NONE);
  }

  public boolean isBeaten(Boss boss) {
    return record(boss).won() > 0;
  }

  /** Everybody on the path is open from the start; the summit once all of them were beaten. */
  public boolean isOpen(Boss boss) {
    return boss != Boss.IMMORTAL || Boss.PATH.stream().allMatch(this::isBeaten);
  }

  /** Who was beaten on this mountain. */
  public Set<Boss> beaten() {
    Set<Boss> beaten = EnumSet.noneOf(Boss.class);
    for (Boss boss : Boss.values()) if (isBeaten(boss)) beaten.add(boss);
    return Collections.unmodifiableSet(beaten);
  }
}
