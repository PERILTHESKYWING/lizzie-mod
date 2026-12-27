package featurecat.lizzie.practice;

import featurecat.lizzie.explorer.GoPosition;
import featurecat.lizzie.explorer.PlayedGame;
import featurecat.lizzie.study.StudyAnswer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * A position of the middle game where one group is clearly weaker than every other.
 *
 * @param groups the groups worth looking at, the weakest first
 */
public record WeakGroup(PlayedGame game, int moves, List<Group> groups) {
  /**
   * Stones that live or die together.
   *
   * @param safe how sure it is of its life, from 0 (gone) to 1
   */
  public record Group(boolean black, Set<Integer> stones, double safe) {}

  /** The weakest group has to be this much weaker than the next one. */
  static final double GAP = 0.13;

  /** Below this a group is as good as dead, and above that it needs no thought. */
  static final double DEAD = 0.25;

  static final double SAFE = 0.8;

  private static final int SMALLEST = 3;
  private static final int NEAR = 3;

  public WeakGroup {
    groups = List.copyOf(groups);
  }

  public static Optional<WeakGroup> of(PlayedGame game, int moves, StudyAnswer answer) {
    GoPosition position = game.after(moves);
    List<Group> groups = groups(position, answer);
    if (groups.size() < 3) return Optional.empty();
    double weakest = groups.get(0).safe();
    if (weakest > SAFE || groups.get(1).safe() - weakest < GAP) return Optional.empty();
    return Optional.of(new WeakGroup(game, moves, groups));
  }

  /** The groups that are not dead, the weakest first. */
  public static List<Group> groups(GoPosition position, StudyAnswer answer) {
    int width = position.width();
    if (answer.ownership().length != width * position.height()) return List.of();
    List<Group> parts = new ArrayList<>();
    for (Chain chain : Chain.all(position)) {
      boolean black = chain.colour() == GoPosition.BLACK;
      boolean mine = black == position.isBlackToMove();
      double owned = 0;
      for (int stone : chain.stones()) owned += answer.ownership()[stone] / chain.stones().size();
      parts.add(new Group(black, chain.stones(), ((mine ? owned : -owned) + 1) / 2));
    }
    // Chains of one colour close to each other with the same outlook are one group.
    List<Group> groups = new ArrayList<>();
    while (!parts.isEmpty()) {
      Group group = parts.remove(parts.size() - 1);
      boolean grew = true;
      while (grew) {
        grew = false;
        for (Group other : List.copyOf(parts)) {
          if (other.black() != group.black() || Math.abs(other.safe() - group.safe()) > 0.12) {
            continue;
          }
          if (!near(group.stones(), other.stones(), width)) continue;
          int all = group.stones().size() + other.stones().size();
          double safe =
              (group.safe() * group.stones().size() + other.safe() * other.stones().size()) / all;
          Set<Integer> stones = new HashSet<>(group.stones());
          stones.addAll(other.stones());
          group = new Group(group.black(), stones, safe);
          parts.remove(other);
          grew = true;
        }
      }
      groups.add(group);
    }
    return groups.stream()
        .filter(g -> g.stones().size() >= SMALLEST && g.safe() >= DEAD)
        .sorted(Comparator.comparingDouble(Group::safe))
        .toList();
  }

  private static boolean near(Set<Integer> some, Set<Integer> others, int width) {
    for (int a : some) {
      for (int b : others) {
        if (Math.abs(a % width - b % width) + Math.abs(a / width - b / width) <= NEAR) return true;
      }
    }
    return false;
  }

  public GoPosition position() {
    return game.after(moves);
  }

  public Group weakest() {
    return groups.get(0);
  }

  public boolean isRight(int point) {
    return weakest().stones().contains(point);
  }
}
