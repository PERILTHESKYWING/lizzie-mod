package featurecat.lizzie.study;

import static featurecat.lizzie.study.FakeEngine.answer;
import static featurecat.lizzie.study.FakeEngine.move;
import static featurecat.lizzie.study.FakeEngine.only;
import static featurecat.lizzie.study.FakeEngine.played;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Set;
import org.json.JSONObject;
import org.junit.jupiter.api.Test;

class WorthTest {
  /** Ten points in the lower right corner and four in the upper left one. */
  private static final Set<Integer> CORNER = points(15, 16, 3, 3);

  private static final Set<Integer> SMALL = points(2, 2, 2, 2);

  private static Set<Integer> points(int x, int y, int width, int height) {
    Set<Integer> points = new java.util.HashSet<>();
    for (int j = 0; j < height; j++) {
      for (int i = 0; i < width; i++) points.add((y + j) * 19 + x + i);
    }
    return points;
  }

  /** Whoever is in {@code mine} owns those points, seen from the side to move. */
  private static double owner(int point, Set<Integer> mine, Set<Integer> theirs) {
    return mine.contains(point) ? 1 : theirs.contains(point) ? -1 : 0;
  }

  /**
   * The corner at Q3 is worth 9 points a side and the opponent has to answer there; the small area
   * at C17 is gote for both.
   */
  private static JSONObject engine(JSONObject query) {
    String played = played(query, 1);
    Set<Integer> none = Set.of();
    return switch (played) {
      case "" -> answer(i -> 0, move("Q3", 100, 6), move("Q2", 50, 5), move("C17", 20, 2));
      case "pass" ->
          only(query).isEmpty()
              ? answer(i -> 0, move("Q3", 100, 3))
              : only(query).startsWith("M") || only(query).startsWith("N")
                  ? answer(i -> 0, move("R3", 30, 3))
                  : answer(i -> 0, move("C18", 30, 1));
      // after our move the opponent answers in the corner: anything else costs 8 points
      case "Q3" -> answer(i -> owner(i, none, CORNER), move("R4", 60, -6), move("C17", 20, -14));
      case "pass R3" -> answer(i -> owner(i, none, CORNER), move("C17", 60, -5));
      case "C17" -> answer(i -> owner(i, none, SMALL), move("Q3", 60, -2));
      case "pass C18" -> answer(i -> owner(i, none, SMALL), move("Q3", 60, 5));
      default -> throw new AssertionError(played);
    };
  }

  private static StudyQuery position() {
    return StudyQueryTest.game().upTo(0).play("K10");
  }

  @Test
  void anAreaIsWorthWhatChangesHandsWithoutTheStones() throws Exception {
    try (StudyEngine engine = new StudyEngine(() -> new FakeEngine(WorthTest::engine))) {
      List<Worth.Spot> spots = new Worth(engine).spots(position(), new StudyEngine.Job()).get();
      assertEquals(List.of("Q3", "C17"), spots.stream().map(Worth.Spot::move).toList());
      Worth.Spot corner = spots.get(0);
      assertEquals(Worth.Turn.SENTE, corner.turn());
      assertEquals(9 * 2 - 1, corner.points(), 1e-9, "one move more is played there, by White");
      assertEquals(6, corner.lead(), 1e-9);
      assertEquals(9, corner.area().points().size());
      Worth.Spot small = spots.get(1);
      assertEquals(Worth.Turn.GOTE, small.turn());
      assertEquals(4 * 2 - 2, small.points(), 1e-9);
    }
  }

  @Test
  void movesOfOneAreaAreAskedAboutOnce() {
    StudyAnswer mine = StudyAnswer.parse(engine(position().json()));
    List<String> moves = Worth.candidates(position(), mine, mine);
    assertEquals(List.of("Q3", "C17"), moves);
  }

  @Test
  void anAreaEndsWhereNothingChanges() {
    double[] values = new double[361];
    for (int p : CORNER) values[p] = 0.5;
    values[0] = 0.9;
    int corner = 17 * 19 + 16;
    Region region = Region.around(values, 19, corner, 0.2);
    assertEquals(9, region.points().size());
    assertEquals(4.5, region.sum(), 1e-9);
    assertFalse(region.contains(0));
    List<Region> all = Region.all(values, 19, 0.2, 0.5);
    assertEquals(2, all.size());
    assertEquals(4.5, all.get(0).sum(), 1e-9);
    assertTrue(Region.all(values, 19, 0.2, 5).isEmpty());
    assertEquals(0, region.overlap(all.get(1)));
    assertEquals(1, region.overlap(all.get(0)));
  }

  @Test
  void aPointThatOnlyTouchesWithACornerIsNotShown() {
    double[] values = new double[361];
    for (int p : new int[] {40, 41, 60, 61, 78}) values[p] = 0.5; // 78 is diagonal to 60 only
    assertEquals(List.of(40, 41, 60, 61), Region.around(values, 19, 60, 0.2).points());
    List<Region> all = Region.all(values, 19, 0.2, 0.5);
    assertEquals(1, all.size(), "and is no area of its own");
    assertEquals(2.5, all.get(0).sum(), 1e-9);
    values = new double[361];
    values[100] = 0.9;
    assertEquals(List.of(100), Region.around(values, 19, 100, 0.2).points());
  }
}
