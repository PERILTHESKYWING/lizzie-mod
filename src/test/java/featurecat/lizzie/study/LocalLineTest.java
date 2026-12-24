package featurecat.lizzie.study;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.List;
import org.junit.jupiter.api.Test;

class LocalLineTest {
  private static List<String> of(String line, int most) {
    return LocalLine.of(List.of(line.split(" ")), 19, 19, most);
  }

  @Test
  void theAnswerMayBeFarAwayButTheRestStaysWithThem() {
    assertEquals(List.of("Q4", "O13", "P12", "R5"), of("Q4 O13 P12 R5 C16 D16", 8));
    assertEquals(List.of("Q4", "O13"), of("Q4 O13 C3 D3", 8));
  }

  @Test
  void itEndsWithAPassAndIsNeverLongerThanAsked() {
    assertEquals(List.of("Q4", "R4"), of("Q4 R4 pass R5", 8));
    assertEquals(List.of("Q4", "R4", "R5"), of("Q4 R4 R5 R6 R7", 3));
    assertEquals(List.of(), LocalLine.of(List.of(), 19, 19, 8));
  }
}
