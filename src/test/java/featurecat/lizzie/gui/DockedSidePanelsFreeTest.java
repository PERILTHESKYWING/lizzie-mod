package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.training.GrillPicker;
import org.junit.jupiter.api.Test;

class DockedSidePanelsFreeTest {
  @Test
  void grillMesChoiceOfPlayerMakesRoomButARoundDoesNot() {
    GrillMeController grill = new GrillMeController(new GrillMeControllerTest.FakeHost(), () -> 0L);
    assertTrue(DockedSidePanels.free(false, grill));

    grill.open();
    assertTrue(DockedSidePanels.free(false, grill));
    assertFalse(grill.isOpen(), "the Opening Explorer takes its place");

    grill.open();
    assertTrue(grill.start(GrillPicker.Side.WHITE));
    assertFalse(DockedSidePanels.free(false, grill));
    assertTrue(grill.ownsBoard(), "the round goes on");
  }

  @Test
  void anAiCoachGameKeepsTheColumn() {
    GrillMeController grill = new GrillMeController(new GrillMeControllerTest.FakeHost(), () -> 0L);
    assertFalse(DockedSidePanels.free(true, grill));
  }
}
