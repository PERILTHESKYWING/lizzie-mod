package featurecat.lizzie.rules;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SgfMarksTest {
  private final int width = Board.boardWidth;
  private final int height = Board.boardHeight;
  private final Map<String, String> properties = new LinkedHashMap<>();

  @BeforeEach
  void ordinaryBoard() {
    Board.boardWidth = Board.boardHeight = 19;
  }

  @AfterEach
  void restoreBoard() {
    Board.boardWidth = width;
    Board.boardHeight = height;
  }

  @Test
  void aSetupStoneCanBeMarkedAndStaysASetupStone() {
    properties.put("AB", "dd,pp");
    int[] point = {3, 3};

    SgfMarks.toggle(properties, point, 5);
    assertEquals(Map.of("AB", "dd,pp", "TR", "dd"), properties);

    SgfMarks.toggle(properties, point, 5);
    assertEquals(Map.of("AB", "dd,pp"), properties, "no empty list is left");
  }

  @Test
  void lettersAndNumbersGoOnFromTheLastOne() {
    properties.put("LB", "aa:Z,bb:4,cc:要点");
    SgfMarks.toggle(properties, new int[] {3, 3}, 1);
    SgfMarks.toggle(properties, new int[] {4, 4}, 7);

    assertEquals("aa:Z,bb:4,cc:要点,dd:a,ee:5", properties.get("LB"));
  }

  @Test
  void aLabelsTextIsReadWholeAndKeptWhenAnotherMarkGoes() {
    properties.put("LB", "aa:1,2,bb:c\\:d\\]");
    assertArrayEquals(new String[] {"bb", "c:d]"}, SgfMarks.parts("bb:c\\:d\\]"));

    SgfMarks.toggle(properties, new int[] {1, 1}, 1);

    assertEquals("aa:1,2", properties.get("LB"));
  }
}
