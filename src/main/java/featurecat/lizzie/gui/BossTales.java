package featurecat.lizzie.gui;

import featurecat.lizzie.boss.Boss;
import featurecat.lizzie.boss.Fight;

/** The picture of every boss, and the films that begin and end its fights. */
final class BossTales {
  private BossTales() {}

  static BossFigure figure(Boss boss) {
    return switch (boss) {
      default -> new BossScenery("s-" + boss.id());
    };
  }

  /**
   * How a boss comes on stage, or null when it is simply there.
   *
   * @param first whether the player meets it for the first time
   */
  static BossFilm entrance(Fight fight, boolean first) {
    return null;
  }

  /** How it goes when it is beaten, or how it leaves when it has won; null for nothing. */
  static BossFilm end(Fight fight, boolean won) {
    return null;
  }

  /** A scenery without anybody in it. */
  private record BossScenery(String scenery) implements BossFigure {
    @Override
    public void paint(
        java.awt.Graphics2D g, BossArt art, java.awt.Rectangle scene, BossFigure.Mood mood) {}
  }
}
