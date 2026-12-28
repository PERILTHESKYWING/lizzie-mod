package featurecat.lizzie.rules;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

class MarkupTest {
  private final Map<String, String> properties = new LinkedHashMap<>();

  private void click(int kind, int x, int y) {
    Markup.click(properties, new int[] {x, y}, kind);
  }

  @Test
  void aMarkOnAStoneOfTheStartingPositionLeavesTheStoneInTheRecord() {
    properties.put("AB", "dd,pp");
    click(2, 3, 3);
    assertEquals(Map.of("AB", "dd,pp", "CR", "dd"), properties);
    click(2, 3, 3);
    assertEquals(Map.of("AB", "dd,pp"), properties);
  }

  @Test
  void takingTheLastMarkAwayLeavesNoEmptyProperty() {
    for (int kind = 1; kind <= 7; kind++) {
      click(kind, 9, 9);
      click(6, 9, 9);
      assertEquals(Map.of(), properties);
    }
    properties.put("TR", ""); // as older versions left it
    click(5, 0, 1);
    assertEquals("ab", properties.get("TR"));
  }

  @Test
  void lettersAndNumbersCountOnFromTheHighest() {
    click(1, 0, 0);
    click(1, 1, 0);
    click(7, 2, 0);
    click(7, 3, 0);
    click(1, 4, 0);
    assertEquals("aa:A,ba:B,ca:1,da:2,ea:C", properties.get("LB"));
    properties.put("LB", "aa:Z");
    click(1, 1, 0);
    assertEquals("aa:Z,ba:a", properties.get("LB"));
    properties.put("LB", "aa:\u9ed1,bb:x, y:z");
    click(1, 1, 1);
    click(1, 2, 2);
    assertEquals("aa:\u9ed1,cc:A", properties.get("LB"));
  }

  @Test
  void oneClickTakesEveryMarkOfThePointAway() {
    properties.put("CR", "aa,bb");
    properties.put("LB", "aa:1");
    click(3, 0, 0);
    assertEquals(Map.of("CR", "bb"), properties);
  }
}
