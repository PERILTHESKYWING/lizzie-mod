package featurecat.lizzie.progress;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import featurecat.lizzie.rating.GameStory;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

class AveragesTest {
  /** Black's win rate goes to {@code peak} in the middle and ends at {@code last}. */
  private static GameStory story(double peak, double last, double blackLoss, double whiteLoss) {
    double[] w = new double[201];
    double[] l = new double[200];
    for (int i = 0; i <= 200; i++) w[i] = i < 80 ? 0.5 : i < 120 ? peak : last;
    for (int i = 0; i < 200; i++) l[i] = i % 2 == 0 ? blackLoss : whiteLoss;
    return GameStory.of(w, l);
  }

  @Test
  void wonPositionsAreCountedByWhatBecameOfThem() {
    List<Averages.Side> sides = new ArrayList<>();
    for (int i = 0; i < 6; i++) sides.add(new Averages.Side(true, 1, story(0.95, 0.99, 1, 1)));
    for (int i = 0; i < 2; i++) sides.add(new Averages.Side(true, -1, story(0.95, 0.3, 1, 1)));
    sides.add(new Averages.Side(true, -1, story(0.6, 0.2, 1, 1))); // never won
    sides.add(new Averages.Side(true, 0, story(0.95, 0.99, 1, 1))); // nobody knows how it ended
    sides.add(new Averages.Side(true, 1, null));

    Averages.Bar held = Averages.sides(Averages.Split.LEAD, sides).get(0);
    Averages.Bar saved = Averages.sides(Averages.Split.LEAD, sides).get(1);

    assertEquals(8, held.games());
    assertEquals(0.75, held.value(), 1e-9);
    assertEquals(0, saved.games());
    assertFalse(saved.enough());
  }

  @Test
  void aLostPositionThatWasWonIsSavedForWhiteToo() {
    List<Averages.Side> sides = List.of(new Averages.Side(false, 1, story(0.95, 0.2, 1, 1)));
    assertEquals(1, Averages.sides(Averages.Split.LEAD, sides).get(1).value(), 1e-9);
  }

  @Test
  void eachSideLosesItsOwnPoints() {
    GameStory story = story(0.5, 0.5, 1.0, 3.0);
    for (Averages.Bar b :
        Averages.sides(Averages.Split.STAGE, List.of(new Averages.Side(true, 1, story)))) {
      assertEquals(1.0, b.value(), 0.06, b.group().name());
    }
    for (Averages.Bar b :
        Averages.sides(Averages.Split.STAGE, List.of(new Averages.Side(false, 1, story)))) {
      assertEquals(3.0, b.value(), 0.06, b.group().name());
    }
  }

  @Test
  void aDifferenceIsMeasuredInItsOwnDoubt() {
    Averages.Bar a = new Averages.Bar(Averages.Group.BLACK, 4.0, 0.3, 20);
    Averages.Bar b = new Averages.Bar(Averages.Group.WHITE, 3.0, 0.4, 20);
    assertEquals(2.0, a.apart(b), 1e-9);
    assertEquals(-2.0, b.apart(a), 1e-9);
    assertTrue(a.enough());
  }
}
