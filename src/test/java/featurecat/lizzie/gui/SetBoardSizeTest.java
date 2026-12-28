package featurecat.lizzie.gui;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

class SetBoardSizeTest {
  @Test
  void takesBoardsAGameRecordCanHold() {
    assertTrue(SetBoardSize.allowed(2, 2));
    assertTrue(SetBoardSize.allowed(19, 7));
    assertTrue(SetBoardSize.allowed(52, 52));
    assertFalse(SetBoardSize.allowed(1, 19));
    assertFalse(SetBoardSize.allowed(19, 1919));
    assertFalse(SetBoardSize.allowed(999999999, 999999999));
  }
}
