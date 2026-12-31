package featurecat.lizzie.ghost;

import featurecat.lizzie.study.StudyEngine;
import java.util.concurrent.CompletableFuture;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/**
 * The phone's stand-in: it takes hundreds of long searches to find out how strong a player is, too
 * many for a battery, so {@link GhostMaker} has none here and a ghost is as strong as its rank.
 */
public final class GhostMeter {
  public static final int GAMES = 100;

  private GhostMeter() {}

  Ghost known(Ghost ghost) {
    return ghost;
  }

  public CompletableFuture<Void> measure(
      Ghost ghost, StudyEngine.Job job, BooleanSupplier held, Consumer<Ghost> found) {
    return CompletableFuture.completedFuture(null);
  }
}
