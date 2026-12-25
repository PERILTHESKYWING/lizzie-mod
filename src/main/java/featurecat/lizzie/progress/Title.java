package featurecat.lizzie.progress;

import java.util.Locale;

/**
 * What a player's points make them, from the first day to about ten years of steady play. The names
 * are the animals in Go's own words: shapes, tesujis and proverbs every player meets sooner or
 * later, and at the end the woodcutter's axe that rotted while he watched a game.
 */
public enum Title {
  FROG(0),
  ROOSTER(5_000),
  RABBIT(15_000),
  PIG(30_000),
  MOUSE(60_000),
  DOG(100_000),
  TORTOISE(150_000),
  MONKEY(225_000),
  PANDA(325_000),
  CRAB(450_000),
  OX(600_000),
  HORSE(800_000),
  SWALLOWS(1_000_000),
  GIRAFFE(1_400_000),
  ORIOLE(2_000_000),
  ELEPHANT(3_000_000),
  TIGER(4_000_000),
  CRANE(5_500_000),
  DRAGON(7_500_000),
  AXE(10_000_000);

  /** The points it asks for. */
  public final long points;

  Title(long points) {
    this.points = points;
  }

  public static Title of(long points) {
    Title at = FROG;
    for (Title t : values()) if (points >= t.points) at = t;
    return at;
  }

  /** The one after this, or null after the last. */
  public Title next() {
    return this == AXE ? null : values()[ordinal() + 1];
  }

  /** How much of the way from this title to the next is done, from 0 to 1. */
  public double share(long points) {
    Title next = next();
    if (next == null) return 1;
    return Math.max(0, Math.min(1, (points - this.points) / (double) (next.points - this.points)));
  }

  public String key() {
    return "Progress.title." + name().toLowerCase(Locale.ROOT);
  }
}
