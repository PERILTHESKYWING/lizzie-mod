package featurecat.lizzie.gui;

import featurecat.lizzie.boss.BoardFight;
import featurecat.lizzie.boss.Boss;
import featurecat.lizzie.boss.Challenge;
import featurecat.lizzie.boss.Event;
import featurecat.lizzie.boss.Fight;
import featurecat.lizzie.boss.Grade;
import featurecat.lizzie.boss.ImmortalStones;
import featurecat.lizzie.boss.Turn;
import featurecat.lizzie.explorer.GameMetadata;
import featurecat.lizzie.explorer.GoPosition;
import featurecat.lizzie.practice.Chain;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/** What is said about a fight: only what is true on the board, in as few words as it takes. */
final class BossWords {
  private BossWords() {}

  static String name(Boss boss) {
    return StudyTexts.get("Boss." + boss.id());
  }

  /** The number beside the boss, such as "4.5 behind" or "64%". */
  static String measure(Boss boss, double measure) {
    if (Double.isNaN(measure)) return "";
    if (boss == Boss.FOX) return String.valueOf(Math.round(measure));
    if (boss.isLife()) return Math.round(100 * (boss == Boss.DRAGON ? 1 - measure : measure)) + "%";
    String points = number(Math.abs(measure));
    if (points.equals("0")) return StudyTexts.get("Boss.even");
    return StudyTexts.get(measure > 0 ? "Boss.ahead" : "Boss.behind", points);
  }

  /** What the number is about. */
  static String about(Boss boss) {
    if (boss == Boss.FOX) return StudyTexts.get("Boss.fox.tails");
    return StudyTexts.get(
        boss == Boss.DRAGON ? "Boss.life.its" : boss == Boss.TIGER ? "Boss.life.yours" : "Boss.lead");
  }

  /** Who it is: the Rival has a name of their own. */
  static String name(Fight fight) {
    if (fight.boss() != Boss.RIVAL || !(fight instanceof BoardFight board)) {
      return name(fight.boss());
    }
    String opponent = opponent(board.challenge());
    return opponent.isBlank() ? name(fight.boss()) : opponent;
  }

  private static String opponent(Challenge start) {
    GameMetadata info = start.game().info();
    return start.black() ? info.whitePlayer() : info.blackPlayer();
  }

  /** How they fight, in a sentence or two; {@code start} is null while nobody knows it. */
  static String about(Boss boss, Challenge start) {
    if (start == null) return StudyTexts.get("Boss." + boss.id() + ".about");
    GameMetadata info = start.game().info();
    String opponent = opponent(start);
    if (boss == Boss.RIVAL && !opponent.isBlank() && !info.date().isBlank()) {
      if (start.own()) return StudyTexts.get("Boss.rival.beat", opponent, info.date());
      String loser = start.black() ? info.blackPlayer() : info.whitePlayer();
      return StudyTexts.get("Boss.rival.famous", loser, opponent, info.date().substring(0, 4));
    }
    if (boss == Boss.IMMORTAL && !ImmortalStones.isKataGo(start.level())) {
      return StudyTexts.get("Boss.immortal.near");
    }
    return StudyTexts.get("Boss." + boss.id() + ".about");
  }

  /** Points as players say them: whole ones, and halves below ten. */
  static String number(double points) {
    double half = Math.round(points * 2) / 2.0;
    if (half >= 10 || half == Math.rint(half)) return String.valueOf(Math.round(points));
    return String.valueOf(half);
  }

  /** What the player's move did, or "" when it is not worth a word. */
  static String blow(Boss boss, Event.Blow what) {
    Turn turn = what.turn();
    int taken = taken(turn);
    if (turn.grade() == Grade.ONLY) return StudyTexts.get("Boss.only");
    if (taken > 0) return StudyTexts.get("Boss.taken", String.valueOf(taken));
    double change = what.to() - what.from();
    if (boss.isLife()) {
      if (Math.abs(change) < 0.08) return "";
      return StudyTexts.get(
          (boss == Boss.DRAGON) == (change > 0) ? "Boss.life.less" : "Boss.life.more",
          String.valueOf(Math.round(100 * Math.abs(change))));
    }
    if (Math.abs(change) < 1) return "";
    return StudyTexts.get(change > 0 ? "Boss.gained" : "Boss.gave", number(Math.abs(change)));
  }

  /** What is said of the move that cost the most. */
  static String turn(Boss boss, Turn turn) {
    if (boss.isLife()) return StudyTexts.get("Boss.turn.life");
    return StudyTexts.get("Boss.turn", number(turn.lost()));
  }

  /** What is said when a third, or two thirds, of the way are behind the player. */
  static String stage(Boss boss, int stage) {
    return StudyTexts.get(
        boss.isLife() ? "Boss." + boss.id() + ".stage" + stage : "Boss.stage" + stage);
  }

  /** What came of a fight, in a few words. */
  static String result(Boss boss, Event.End end) {
    if (end.why() == Event.Why.GAVE_UP) return StudyTexts.get("Boss.gaveUp");
    return StudyTexts.get("Boss." + boss.id() + (end.won() ? ".won" : ".lost"));
  }

  /** The stones a move captured. */
  private static int taken(Turn turn) {
    if (turn.point() < 0) return 0;
    GoPosition before = turn.before();
    GoPosition after = before.copy();
    byte own = before.isBlackToMove() ? GoPosition.BLACK : GoPosition.WHITE;
    after.play(turn.point(), own);
    int taken = 0;
    for (int p = 0; p < before.width() * before.height(); p++) {
      if (before.get(p) != GoPosition.EMPTY && after.get(p) == GoPosition.EMPTY) taken++;
    }
    return taken;
  }

  /** The job of the fight in one line. */
  static String job(Boss boss, GoPosition position, Set<Integer> target, double lead) {
    String id = "Boss." + boss.id() + ".job";
    return switch (boss) {
      case DRAGON, TIGER -> StudyTexts.get(id, String.valueOf(stones(position, target)));
      case TORTOISE -> StudyTexts.get(id, number(Math.abs(lead)));
      default -> StudyTexts.get(id);
    };
  }

  private static int stones(GoPosition position, Set<Integer> target) {
    return group(position, target).size();
  }

  /** The stones that belong to a group now: what is left of it, and what was added to it. */
  static Set<Integer> group(GoPosition position, Set<Integer> target) {
    Map<Byte, Set<Integer>> colours = new HashMap<>();
    for (int stone : target) {
      Chain chain = Chain.at(position, stone);
      if (chain == null) continue;
      colours.computeIfAbsent(position.get(stone), c -> new HashSet<>()).addAll(chain.stones());
    }
    // Where stones were captured, some of the other side may stand now.
    return colours.values().stream().max(Comparator.comparingInt(Set::size)).orElse(Set.of());
  }
}
