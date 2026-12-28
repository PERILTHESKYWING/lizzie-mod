package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

class RightClickMenuPointsTest {
  @Test
  void takingOnePointOutKeepsAllTheOthers() {
    assertEquals("D4,Q16", RightClickMenu.without("D4,Q4,Q16", "Q4"));
    assertEquals("Q4,Q16", RightClickMenu.without("D4,Q4,Q16", "D4"));
    assertEquals("D4,Q4", RightClickMenu.without("D4,Q4,Q16", "Q16"));
    assertEquals("D4", RightClickMenu.without("D4,Q4", "Q4"));
    assertEquals("Q16", RightClickMenu.without("Q16", "Q1"));
  }
}
