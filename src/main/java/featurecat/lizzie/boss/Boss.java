package featurecat.lizzie.boss;

import java.util.List;
import java.util.Locale;

/** Who stands on the mountain path. Their ids are saved in the answer log: never change them. */
public enum Boss {
  /** Makes nine offers, one for each of its tails; most of them are tricks. */
  FOX,
  /** Hunts the player's weakest group, which can still be saved. */
  TIGER,
  /** An even endgame: it steals along the edge. */
  MONKEY,
  /** A few points ahead, solid, never in a hurry. */
  TORTOISE,
  /** A big group that can be killed. */
  DRAGON,
  /** The opponent of a game the player lost, from just before it was lost. */
  RIVAL,
  /** The player's own ghost, from the first move on. */
  MIRROR,
  /** KataGo itself on the summit, a whole game with the stones the player needs. */
  IMMORTAL;

  /** Everybody below the summit, from the foot of the mountain up. */
  public static final List<Boss> PATH =
      List.of(FOX, TIGER, MONKEY, TORTOISE, DRAGON, RIVAL, MIRROR);

  public String id() {
    return name().toLowerCase(Locale.ROOT);
  }

  /** The boss with this id, or null. */
  public static Boss of(String id) {
    for (Boss boss : values()) if (boss.id().equals(id)) return boss;
    return null;
  }

  /** Whether the fight is about the life of one group. */
  public boolean isLife() {
    return this == TIGER || this == DRAGON;
  }

  /** What the fight is about and how it ends; null for the Fox, who has rules of its own. */
  Terms terms() {
    return switch (this) {
      case FOX -> null;
      case TIGER, DRAGON -> new Terms(true, 0.85, 0.12, 3, 35);
      case TORTOISE -> new Terms(false, 3, -20, 1, 40);
      case MONKEY -> new Terms(false, 12, -12, 1, 40);
      case RIVAL -> new Terms(false, 20, -25, 1, 40);
      case MIRROR -> new Terms(false, 20, -25, 1, 50);
      // With their stones the player starts far ahead: only the end of the game wins.
      case IMMORTAL -> new Terms(false, 361, -70, 1, 400);
    };
  }
}
