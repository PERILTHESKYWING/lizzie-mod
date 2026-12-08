package featurecat.lizzie.training;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class GrillCheckTest {
  @Test
  void theTargetFollowsThePuzzleSearchWithinBounds() {
    assertEquals(200, GrillCheck.targetVisits(30));
    assertEquals(500, GrillCheck.targetVisits(500));
    assertEquals(800, GrillCheck.targetVisits(50_000));
  }

  @Test
  void judgesOnceTheTargetIsReached() {
    assertEquals(GrillCheck.State.WAITING, GrillCheck.state(150, 400, 900, 100));
    assertEquals(GrillCheck.State.READY, GrillCheck.state(400, 400, 900, 100));
  }

  @Test
  void aSlowOrCappedEngineIsJudgedWithWhatItReached() {
    assertEquals(GrillCheck.State.READY, GrillCheck.state(120, 400, 12_000, 100), "slow");
    assertEquals(GrillCheck.State.READY, GrillCheck.state(120, 400, 4_000, 2_500), "capped");
    assertEquals(GrillCheck.State.WAITING, GrillCheck.state(49, 400, 12_000, 5_000), "too few");
  }

  @Test
  void givesUpWhenTheEngineIsNotSearching() {
    assertEquals(GrillCheck.State.WAITING, GrillCheck.state(0, 400, 29_000, 29_000));
    assertEquals(GrillCheck.State.NO_ENGINE, GrillCheck.state(0, 400, 30_000, 30_000));
  }

  @Test
  void progressIsAShareOfTheTarget() {
    assertEquals(0.5, GrillCheck.progress(200, 400));
    assertEquals(1.0, GrillCheck.progress(900, 400));
  }
}
