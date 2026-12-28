package featurecat.lizzie.analysis;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class HeldFrameConfirmationTest {
  private final List<String> again = new ArrayList<>();
  private long wait = 40;

  @Test
  void aHeldPictureThatNothingFollowsComesAgain() {
    HeldFrameConfirmation confirmation = new HeldFrameConfirmation(again::add, () -> wait);
    read(confirmation, () -> false, "re=0,0", "end");
    again.clear();

    read(
        confirmation,
        () -> false,
        "sync",
        "start 2 2",
        "syncPlatform generic",
        "lastMoveSource stoneCount",
        "play>black>5 0 0",
        "re=1,0",
        "re=0,2",
        "end");

    assertEquals(
        List.of("syncPlatform generic", "lastMoveSource stoneCount", "re=1,0", "re=0,2", "end"),
        again,
        "only the picture itself is repeated, not the start line or a command");
  }

  @Test
  void aNewerPictureIsTakenInstead() {
    int[] asked = {0};
    HeldFrameConfirmation confirmation = new HeldFrameConfirmation(again::add, () -> 60_000);
    read(confirmation, () -> ++asked[0] > 2, "re=1,0", "end");
    assertEquals(List.of(), again);
  }

  @Test
  void aPictureThatWasTakenOrLostItsToolIsNotRepeated() {
    HeldFrameConfirmation confirmation = new HeldFrameConfirmation(again::add, () -> wait);
    wait = -1;
    read(confirmation, () -> false, "re=1,0", "end");
    wait = 40;
    read(
        confirmation,
        () -> {
          throw new IOException("closed");
        },
        "re=1,0",
        "end");
    read(confirmation, () -> false, "re=1,0", "clear", "end");
    assertEquals(List.of(), again);
  }

  private static void read(
      HeldFrameConfirmation confirmation, HeldFrameConfirmation.Input input, String... lines) {
    for (String line : lines) confirmation.afterLine(line, input);
  }
}
