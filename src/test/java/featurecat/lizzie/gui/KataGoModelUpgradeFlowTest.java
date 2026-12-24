package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class KataGoModelUpgradeFlowTest {
  @Test
  void aCancelledUpdateDoesNotComeBackWithAnOffer() {
    List<String> shown = new ArrayList<>();
    KataGoModelUpgradeFlow flow = new KataGoModelUpgradeFlow(null, file -> shown.add("switch"));
    flow.unlessCancelled(() -> shown.add("checking"));

    flow.cancel(); // the check still runs in the background and ends later
    flow.unlessCancelled(() -> shown.add("offer"));

    assertEquals(List.of("checking"), shown);
  }
}
