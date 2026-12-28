package featurecat.lizzie.gui;

import featurecat.lizzie.boss.BoardFight;
import featurecat.lizzie.boss.Boss;
import featurecat.lizzie.boss.Fight;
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
    Set<Integer> dragon = board.challenge().group(fight.position());
    if (!first) return DragonFilms.entrance(fight.position(), dragon);
    String job = BossWords.job(Boss.DRAGON, dragon.size(), 0);
    return DragonFilms.entrance(
        fight.position(), dragon, BossWords.name(Boss.DRAGON), job);
  }

  /** How it goes when it is beaten, or how it leaves when it has won; null for nothing. */
  static BossFilm end(Fight fight, boolean won) {
    if (fight.boss() != Boss.DRAGON || !(fight instanceof BoardFight board)) return null;
    if (!won) return DragonFilms.lost(fight.progress());
    Set<Integer> left = board.challenge().group(fight.position());
    return left.isEmpty()
        ? DragonFilms.won(board.challenge().position(), board.challenge().target(), left)
        : DragonFilms.won(fight.position(), left, left);
  }

  /** A scenery without anybody in it. */
  private record BossScenery(String scenery) implements BossFigure {
    @Override
    public void paint(
        java.awt.Graphics2D g, BossArt art, BossView view, BossFigure.Mood mood) {}
  }
}
