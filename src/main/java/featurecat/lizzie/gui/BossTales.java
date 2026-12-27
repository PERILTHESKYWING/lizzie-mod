package featurecat.lizzie.gui;

import featurecat.lizzie.boss.BoardFight;
import featurecat.lizzie.boss.Boss;
import featurecat.lizzie.boss.Fight;
import featurecat.lizzie.practice.Chain;
import java.util.HashSet;
import java.util.Set;

/** The picture of every boss, and the films that begin and end its fights. */
final class BossTales {
  private BossTales() {}

  static BossFigure figure(Boss boss) {
    return switch (boss) {
      case DRAGON -> new DragonFigure();
      default -> new BossScenery("s-" + boss.id());
    };
  }

  /**
   * How a boss comes on stage, or null when it is simply there.
   *
   * @param first whether the player meets it for the first time
   */
  static BossFilm entrance(Fight fight, boolean first) {
    if (fight.boss() != Boss.DRAGON || !(fight instanceof BoardFight board)) return null;
    Set<Integer> dragon = group(board);
    if (!first) return DragonFilms.entrance(fight.position(), dragon);
    String job = BossWords.job(Boss.DRAGON, fight.position(), dragon, 0);
    return DragonFilms.entrance(
        fight.position(), dragon, BossWords.name(Boss.DRAGON), job);
  }

  /** How it goes when it is beaten, or how it leaves when it has won; null for nothing. */
  static BossFilm end(Fight fight, boolean won) {
    return null;
  }

  /** The stones the fight is about: every chain that belongs to its target. */
  private static Set<Integer> group(BoardFight fight) {
    Set<Integer> all = new HashSet<>();
    for (int stone : fight.challenge().target()) {
      Chain chain = Chain.at(fight.position(), stone);
      if (chain != null) all.addAll(chain.stones());
    }
    return all.isEmpty() ? fight.challenge().target() : all;
  }

  /** A scenery without anybody in it. */
  private record BossScenery(String scenery) implements BossFigure {
    @Override
    public void paint(
        java.awt.Graphics2D g, BossArt art, BossView view, BossFigure.Mood mood) {}
  }
}
