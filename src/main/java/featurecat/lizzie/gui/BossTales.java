package featurecat.lizzie.gui;

import featurecat.lizzie.boss.BoardFight;
import featurecat.lizzie.boss.Boss;
import featurecat.lizzie.boss.Fight;
import java.util.EnumMap;
import java.util.Map;
import java.util.Set;

/** The picture of every boss, and the films that begin and end its fights. */
final class BossTales {
  private BossTales() {}

  /** Where those who stand on the ground have their feet, and how they step back. */
  private static final Map<Boss, GuardFigure.Place> GROUND = new EnumMap<>(Boss.class);

  static {
    GROUND.put(Boss.FOX, new GuardFigure.Place(0.505, 0.855, 0.52, 0, 0, 1));
    GROUND.put(Boss.MONKEY, new GuardFigure.Place(0.30, 0.955, 0.56, 0, 0.02, 0.86));
    GROUND.put(Boss.TORTOISE, new GuardFigure.Place(0.115, 0.905, 0.38, 0.07, 0.105, 0.42));
    GROUND.put(Boss.RIVAL, new GuardFigure.Place(0.24, 0.975, 0.55, 0, 0, 1));
    GROUND.put(Boss.MIRROR, new GuardFigure.Place(0.473, 0.85, 0.44, 0, 0, 1));
    GROUND.put(Boss.IMMORTAL, new GuardFigure.Place(0.47, 0.885, 0.40, 0, 0, 1));
  }

  /** Why there is a mountain; see {@link PrologueFilm}. */
  static BossFilm prologue() {
    GuardFigure.Place seat = GROUND.get(Boss.IMMORTAL);
    GuardFigure both = new GuardFigure("immortal", "immortals", seat, GuardFigure.Shows.DISTANCE);
    return new PrologueFilm(both, guard(Boss.IMMORTAL));
  }

  static BossFigure figure(Boss boss) {
    if (boss == Boss.TIGER) return new TigerFigure();
    return boss == Boss.DRAGON ? new DragonFigure() : guard(boss);
  }

  private static GuardFigure guard(Boss boss) {
    GuardFigure.Shows shows =
        switch (boss) {
          case FOX -> GuardFigure.Shows.TAILS;
          case TORTOISE -> GuardFigure.Shows.LEAD;
          case MIRROR -> GuardFigure.Shows.MIRROR;
          case RIVAL, IMMORTAL -> GuardFigure.Shows.MIST;
          default -> GuardFigure.Shows.DISTANCE;
        };
    return new GuardFigure(boss.id(), boss.id(), GROUND.get(boss), shows);
  }

  /**
   * How a boss comes on stage, or null when it is simply there.
   *
   * @param first whether the player meets it for the first time
   */
  static BossFilm entrance(Fight fight, boolean first) {
    Boss boss = fight.boss();
    Set<Integer> group = Set.of();
    double lead = 0;
    if (fight instanceof BoardFight board) {
      group = board.challenge().group(fight.position());
      lead = Double.isNaN(board.bar()) ? 0 : board.bar();
    }
    String job = BossWords.job(boss, group.size(), lead);
    if (boss == Boss.DRAGON) {
      return first
          ? DragonFilms.entrance(fight.position(), group, BossWords.name(boss), job)
          : DragonFilms.entrance(fight.position(), group);
    }
    if (boss == Boss.TIGER) {
      return first
          ? TigerFilms.entrance(fight.position(), group, BossWords.name(boss), job)
          : TigerFilms.entrance(fight.position(), group);
    }
    GuardFigure guard = guard(boss);
    if (first) {
      // A rival is known by the day of the game.
      String day = boss == Boss.RIVAL ? BossWords.day(fight) : "";
      String says = day.isEmpty() ? job : day;
      return GuardFilms.entrance(guard, fight, BossWords.name(fight), says, gift(boss));
    }
    return GuardFilms.entrance(guard, fight);
  }

  /** The picture of what a guard leaves behind, or "". */
  private static String gift(Boss boss) {
    return switch (boss) {
      case MONKEY -> "f-peach";
      case IMMORTAL -> "f-axe";
      default -> "";
    };
  }

  /**
   * How it goes when it is beaten, or leaves when it has won; null for one who stays where it is,
   * see {@link BossStage#closer}.
   */
  static BossFilm end(Fight fight, boolean won) {
    if (fight.boss() == Boss.TIGER) {
      Set<Integer> group = ((BoardFight) fight).challenge().group(fight.position());
      return won
          ? TigerFilms.won(fight.position(), group, fight.last())
          : TigerFilms.lost(fight.position(), group, fight.progress());
    }
    if (fight.boss() != Boss.DRAGON) {
      if (!won) return null;
      GuardFigure guard = guard(fight.boss());
      return GuardFilms.won(guard, fight.progress(), gift(fight.boss()));
    }
    BoardFight board = (BoardFight) fight;
    if (!won) return DragonFilms.lost(fight.progress());
    Set<Integer> left = board.challenge().group(fight.position());
    return left.isEmpty()
        ? DragonFilms.won(board.challenge().position(), board.challenge().target(), left)
        : DragonFilms.won(fight.position(), left, left);
  }
}
